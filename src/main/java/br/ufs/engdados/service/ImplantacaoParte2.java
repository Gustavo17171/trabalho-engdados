package br.ufs.engdados.service;

import br.ufs.engdados.config.ConexaoMongo;
import br.ufs.engdados.config.ConexaoPostgres;
import com.mongodb.MongoException;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.CreateCollectionOptions;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.ValidationAction;
import com.mongodb.client.model.ValidationLevel;
import com.mongodb.client.model.ValidationOptions;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.bson.Document;

public class ImplantacaoParte2 {
    static final String DESTINO = "universidade_nosql_v2";
    private static final String ANTERIOR = "universidade_nosql";

    public static void main(String[] args) {
        try {
            executar(args);
        } catch (MongoException e) {
            System.err.printf("MongoDB: %s (código %d)%n", e.getClass().getSimpleName(), e.getCode());
            System.exit(1);
        } catch (Exception e) {
            System.err.println(e instanceof IllegalStateException ? e.getMessage() : e.getClass().getSimpleName());
            System.exit(1);
        }
    }

    private static void executar(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalStateException("Uso: ImplantacaoParte2 criar|migrar|reconciliar esquema.json");
        Document manifesto = Document.parse(Files.readString(Path.of(args[1])));
        try (var cliente = ConexaoMongo.criarClient()) {
            var db = cliente.getDatabase(DESTINO);
            if ("criar".equals(args[0])) {
                aplicarEsquema(db, manifesto);
                return;
            }
            if (!DESTINO.equals(ConexaoMongo.getDatabase(cliente).getName())) {
                throw new IllegalStateException("Configure o banco " + DESTINO + " antes de continuar.");
            }
            verificarEsquema(db, manifesto);
            var migrador = new MigradorSqlParaMongo();
            try (var pg = ConexaoPostgres.getConnection()) {
                var carga = migrador.preparar(pg);
                switch (args[0]) {
                    case "migrar" -> {
                        if (migrador.aplicar(db, carga) != 0) throw new IllegalStateException("Carga com conflitos.");
                        reconciliar(db, carga);
                    }
                    case "reconciliar" -> {
                        reconciliar(db, carga);
                        var anterior = cliente.getDatabase(ANTERIOR);
                        long total = 0;
                        var nomes = anterior.listCollectionNames().into(new ArrayList<>());
                        for (String nome : nomes) total += anterior.getCollection(nome).countDocuments();
                        System.out.printf("Banco anterior: %d coleções, %d documentos%n", nomes.size(), total);
                    }
                    default -> throw new IllegalStateException("Operação desconhecida.");
                }
            }
        }
    }

    private static void aplicarEsquema(MongoDatabase db, Document manifesto) {
        Map<String, Document> existentes = colecoes(db);
        if (!manifesto.keySet().containsAll(existentes.keySet())) {
            throw new IllegalStateException("Destino contém coleções fora do esquema.");
        }
        for (var entry : existentes.entrySet()) {
            if (!opcoes(manifesto, entry.getKey()).equals(entry.getValue().get("options"))) {
                throw new IllegalStateException("Validador incompatível em " + entry.getKey());
            }
        }
        for (String nome : manifesto.keySet()) {
            Document spec = manifesto.get(nome, Document.class);
            Document opcoes = opcoes(manifesto, nome);
            if (!existentes.containsKey(nome)) {
                db.createCollection(nome, new CreateCollectionOptions().validationOptions(new ValidationOptions()
                        .validator(opcoes.get("validator", Document.class))
                        .validationLevel(ValidationLevel.STRICT).validationAction(ValidationAction.ERROR)));
            }
            for (Document indice : spec.getList("indices", Document.class)) {
                var options = new IndexOptions().name(indice.getString("name")).unique(true);
                if (indice.containsKey("partialFilterExpression")) {
                    options.partialFilterExpression(indice.get("partialFilterExpression", Document.class));
                }
                db.getCollection(nome).createIndex(indice.get("key", Document.class), options);
            }
        }
        verificarEsquema(db, manifesto);
    }

    private static Map<String, Document> colecoes(MongoDatabase db) {
        Map<String, Document> colecoes = new HashMap<>();
        for (Document info : db.listCollections()) colecoes.put(info.getString("name"), info);
        return colecoes;
    }

    private static Document opcoes(Document manifesto, String nome) {
        return manifesto.get(nome, Document.class).get("options", Document.class);
    }

    private static void verificarEsquema(MongoDatabase db, Document manifesto) {
        var existentes = colecoes(db);
        if (existentes.size() != 16 || !existentes.keySet().equals(manifesto.keySet())) {
            throw new IllegalStateException("As 16 coleções esperadas não foram encontradas.");
        }
        int total = 0;
        for (String nome : manifesto.keySet()) {
            if (!opcoes(manifesto, nome).equals(existentes.get(nome).get("options"))) {
                throw new IllegalStateException("Opções de validação divergentes em " + nome);
            }
            var esperados = manifesto.get(nome, Document.class).getList("indices", Document.class);
            var indices = new HashMap<String, Document>();
            for (Document indice : db.getCollection(nome).listIndexes()) indices.put(indice.getString("name"), indice);
            var id = indices.remove("_id_");
            if (id == null || !new Document("_id", 1).equals(id.get("key")) || indices.size() != esperados.size()) {
                throw new IllegalStateException("Conjunto de índices divergente em " + nome);
            }
            for (Document esperado : esperados) {
                Document real = indices.get(esperado.getString("name"));
                if (real == null || !esperado.get("key").equals(real.get("key"))
                        || !real.getBoolean("unique", false)
                        || !java.util.Objects.equals(esperado.get("partialFilterExpression"), real.get("partialFilterExpression"))
                        || !new ArrayList<>(esperado.get("key", Document.class).keySet())
                                .equals(new ArrayList<>(real.get("key", Document.class).keySet()))) {
                    throw new IllegalStateException("Índice divergente em " + nome + "/" + esperado.getString("name"));
                }
            }
            total += indices.size() + 1;
        }
        System.out.printf("Esquema verificado: %d coleções, %d índices, validadores integrais conferidos%n", existentes.size(), total);
    }

    static void reconciliar(MongoDatabase db, MigradorSqlParaMongo.Carga carga) {
        int originais = 0;
        long extras = 0;
        var colecoes = new HashMap<String, java.util.Collection<Document>>();
        for (var entry : carga.lotes.entrySet()) {
            var lote = entry.getValue();
            var col = db.getCollection(entry.getKey());
            var chaves = new HashSet<List<Object>>();
            var atuais = new HashMap<List<Object>, Document>();
            for (Document atual : col.find()) {
                var chave = lote.chaves().stream().map(atual::get).toList();
                if (atuais.put(chave, atual) != null) throw new IllegalStateException("Chave repetida em " + entry.getKey());
            }
            colecoes.put(entry.getKey(), atuais.values());
            for (Document origem : lote.documentos()) {
                var chave = lote.chaves().stream().map(origem::get).toList();
                if (!chaves.add(chave) || !MigradorSqlParaMongo.mesmoConteudo(atuais.get(chave), origem)) {
                    throw new IllegalStateException("Chave ou conteúdo divergente em " + entry.getKey());
                }
            }
            int adicionais = atuais.size() - chaves.size();
            originais += chaves.size();
            extras += adicionais;
            System.out.printf("Reconciliada %s: %d originais, %d adicionais%n", entry.getKey(), chaves.size(), adicionais);
        }
        if (originais != 238) throw new IllegalStateException("A origem deixou de ter os 238 registros esperados.");
        verificarReferencias(colecoes);
        System.out.printf("Reconciliação: %d originais idênticos, %d adicionais%n", originais, extras);
    }

    private record Referencia(String filha, String pai, List<String> camposFilha, List<String> camposPai) {
        Referencia(String filha, String campoFilha, String pai, String campoPai) {
            this(filha, pai, List.of(campoFilha), List.of(campoPai));
        }
    }

    private static void verificarReferencias(Map<String, java.util.Collection<Document>> colecoes) {
        var referencias = List.of(
                new Referencia("departamentos", "chefe", "professores", "mat_professor"),
                new Referencia("professores", "cpf", "usuarios", "cpf"),
                new Referencia("professores", "departamento", "departamentos", "cod_depto"),
                new Referencia("estudantes", "cpf", "usuarios", "cpf"),
                new Referencia("vinculos", "mat_estudante", "estudantes", "mat_estudante"),
                new Referencia("vinculos", "curso", "cursos", "idcurso"),
                new Referencia("planos", "id_projeto", "projetos", "id_projeto"),
                new Referencia("planos", "mat_professor", "professores", "mat_professor"),
                new Referencia("planos", "mat_estudante", "estudantes", "mat_estudante"),
                new Referencia("disciplinas", "pre_req", "disciplinas", "cod_disc"),
                new Referencia("disciplinas", "depto_responsavel", "departamentos", "cod_depto"),
                new Referencia("turmas", "cod_disc", "disciplinas", "cod_disc"),
                new Referencia("turmas", "semestres", List.of("ano", "semestre"), List.of("ano", "semestre")),
                new Referencia("leciona", "id_turma", "turmas", "id_turma"),
                new Referencia("leciona", "mat_professor", "professores", "mat_professor"),
                new Referencia("cursa", "mat_estudante", "estudantes", "mat_estudante"),
                new Referencia("cursa", "id_turma", "turmas", "id_turma"));
        int verificadas = 0;
        for (var ref : referencias) {
            var chaves = new HashSet<List<Object>>();
            for (Document pai : colecoes.get(ref.pai())) {
                chaves.add(ref.camposPai().stream().map(pai::get).toList());
            }
            for (Document filha : colecoes.get(ref.filha())) {
                var chave = ref.camposFilha().stream().map(filha::get).toList();
                if (chave.contains(null)) continue;
                if (!chaves.contains(chave)) {
                    throw new IllegalStateException("Referência órfã de " + ref.filha() + " para " + ref.pai());
                }
                verificadas++;
            }
        }
        System.out.printf("Integridade: %d referências não nulas conferidas nas %d FKs do SQL%n",
                verificadas, referencias.size());
    }
}
