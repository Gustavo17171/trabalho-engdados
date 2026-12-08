import br.ufs.engdados.config.ConexaoMongo;
import br.ufs.engdados.config.ConexaoPostgres;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import org.bson.Document;

class AuditarBancos {
    public static void main(String[] args) {
        Map<String, Integer> esperado = Map.ofEntries(
            Map.entry("usuario", 28), Map.entry("departamento", 6), Map.entry("professor", 15),
            Map.entry("curso", 5), Map.entry("estudante", 13), Map.entry("vinculo", 13),
            Map.entry("projeto", 5), Map.entry("plano", 6), Map.entry("disciplina", 19),
            Map.entry("semestre", 2), Map.entry("sala", 0), Map.entry("horario", 0),
            Map.entry("turma", 27), Map.entry("leciona", 22), Map.entry("alocacao", 0),
            Map.entry("cursa", 77));
        boolean falhou = false;
        try (var pg = ConexaoPostgres.getConnection(); var st = pg.createStatement()) {
            pg.setReadOnly(true);
            pg.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            pg.setAutoCommit(false);
            try (var rs = st.executeQuery("SELECT table_name FROM information_schema.tables "
                    + "WHERE table_schema='universidade' ORDER BY table_name")) {
                while (rs.next()) System.out.println("Tabela SQL: " + rs.getString(1));
            }
            long total = 0;
            for (var item : new java.util.TreeMap<>(esperado).entrySet()) {
                try (var rs = st.executeQuery("SELECT count(*) FROM universidade." + item.getKey())) {
                    rs.next();
                    long atual = rs.getLong(1);
                    total += atual;
                    System.out.printf("SQL %s: %d (script: %d)%n", item.getKey(), atual, item.getValue());
                }
            }
            System.out.println("Total SQL: " + total);
            compararDadosOriginais(pg, esperado);
            try (var rs = st.executeQuery("""
                    SELECT c.relname, con.conname, pg_get_constraintdef(con.oid)
                    FROM pg_constraint con JOIN pg_class c ON c.oid = con.conrelid
                    JOIN pg_namespace n ON n.oid = c.relnamespace
                    WHERE n.nspname = 'universidade'
                    ORDER BY c.relname, con.conname
                    """)) {
                while (rs.next()) {
                    System.out.printf("Restrição SQL %s/%s: %s%n", rs.getString(1), rs.getString(2), rs.getString(3));
                }
            }
            try (var rs = st.executeQuery("SELECT tablename, indexname, indexdef FROM pg_indexes "
                    + "WHERE schemaname = 'universidade' ORDER BY tablename, indexname")) {
                while (rs.next()) {
                    System.out.printf("Índice SQL %s/%s: %s%n", rs.getString(1), rs.getString(2), rs.getString(3));
                }
            }
        } catch (Exception e) {
            System.out.println("PostgreSQL: " + e.getClass().getSimpleName()
                    + (e instanceof java.sql.SQLException sql ? " SQLSTATE=" + sql.getSQLState() : ""));
            falhou = true;
        }
        try (var client = ConexaoMongo.criarClient()) {
            var db = ConexaoMongo.getDatabase(client);
            db.runCommand(new Document("ping", 1));
            for (var info : db.listCollections()) {
                var name = info.getString("name");
                var collection = db.getCollection(name);
                System.out.printf("Mongo %s: %d; opções: %s%n",
                    name, collection.countDocuments(), info.get("options"));
                for (var index : collection.listIndexes()) {
                    System.out.printf("  %s %s unique=%s partial=%s%n", index.getString("name"),
                        index.get("key"), index.get("unique"), index.get("partialFilterExpression"));
                }
            }
        } catch (Exception e) {
            System.out.println("MongoDB: " + e.getClass().getSimpleName()
                    + (e instanceof com.mongodb.MongoException mongo ? " código=" + mongo.getCode() : ""));
            falhou = true;
        }
        if (falhou) System.exit(1);
    }

    // Interpretador apenas da carga de literais deste arquivo; nenhum DDL/DML é executado.
    private static void compararDadosOriginais(Connection pg, Map<String, Integer> esperado) throws Exception {
        String script = Files.readString(Path.of("sql/01_schema_universidade.sql"));
        var insert = Pattern.compile("(?im)^\\s*INSERT INTO universidade\\.([a-z_]+)\\s+VALUES\\s*\\(([^;]*)\\);");
        var literal = Pattern.compile("'(?:''|[^'])*'|NULL|[+-]?\\d+(?:\\.\\d+)?", Pattern.CASE_INSENSITIVE);
        var chefia = Pattern.compile("(?im)^UPDATE universidade\\.departamento SET chefe = ('[A-Z0-9]+') WHERE cod_depto = ('[A-Z0-9]+');");
        Map<String, String> chefes = new java.util.HashMap<>();
        chefia.matcher(script).results().forEach(m -> chefes.put(m.group(2), m.group(1)));
        Map<String, List<List<String>>> linhas = new java.util.HashMap<>();
        for (var m : insert.matcher(script).results().toList()) {
            String tabela = m.group(1).toLowerCase(java.util.Locale.ROOT);
            var valores = new ArrayList<String>();
            var tokens = literal.matcher(m.group(2));
            int posicao = 0;
            while (tokens.find()) {
                String intervalo = m.group(2).substring(posicao, tokens.start()).trim();
                if (!(valores.isEmpty() ? intervalo.isEmpty() : intervalo.equals(","))) {
                    throw new IllegalStateException("Formato de literal não reconhecido.");
                }
                valores.add(tokens.group());
                posicao = tokens.end();
            }
            if (!m.group(2).substring(posicao).isBlank()) throw new IllegalStateException("Final de VALUES inválido.");
            if ("departamento".equals(tabela) && chefes.containsKey(valores.getFirst())) {
                valores.set(2, chefes.get(valores.getFirst()));
            }
            linhas.computeIfAbsent(tabela, chave -> new ArrayList<>()).add(valores);
        }

        try (var st = pg.createStatement();
             var tipos = pg.prepareStatement("""
                     SELECT format_type(a.atttypid, a.atttypmod)
                     FROM pg_attribute a
                     WHERE a.attrelid = ?::regclass AND a.attnum > 0 AND NOT a.attisdropped
                     ORDER BY a.attnum
                     """)) {
            for (String tabela : new java.util.TreeSet<>(esperado.keySet())) {
                var rows = linhas.getOrDefault(tabela, List.of());
                if (rows.size() != esperado.get(tabela)) throw new IllegalStateException("Contagem do script divergente.");
                tipos.setString(1, "universidade." + tabela);
                var casts = new ArrayList<String>();
                try (var rs = tipos.executeQuery()) {
                    while (rs.next()) casts.add(rs.getString(1));
                }
                var tuplas = new ArrayList<String>();
                for (var row : rows) {
                    if (row.size() != casts.size()) throw new IllegalStateException("Colunas divergentes.");
                    var campos = new ArrayList<String>();
                    for (int i = 0; i < row.size(); i++) campos.add(row.get(i) + "::" + casts.get(i));
                    tuplas.add("(" + String.join(",", campos) + ")");
                }
                String remoto = "SELECT * FROM universidade." + tabela;
                String local = tuplas.isEmpty() ? remoto + " WHERE false" : "VALUES " + String.join(",", tuplas);
                String sql = "WITH esperado AS (" + local + "), atual AS (" + remoto + ") "
                        + "SELECT (SELECT count(*) FROM (TABLE esperado EXCEPT ALL TABLE atual) f), "
                        + "(SELECT count(*) FROM (TABLE atual EXCEPT ALL TABLE esperado) e)";
                try (var rs = st.executeQuery(sql)) {
                    rs.next();
                    System.out.printf("Dados SQL %s: %d faltantes/diferentes, %d extras/diferentes%n",
                            tabela, rs.getLong(1), rs.getLong(2));
                }
            }
        }
    }
}
