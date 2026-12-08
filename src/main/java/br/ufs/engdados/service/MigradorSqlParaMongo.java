package br.ufs.engdados.service;

import br.ufs.engdados.config.ConexaoMongo;
import br.ufs.engdados.config.ConexaoPostgres;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.UpdateOptions;
import com.mongodb.MongoWriteException;
import com.mongodb.ErrorCategory;
import org.bson.Document;
import org.bson.conversions.Bson;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import java.sql.Array;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class MigradorSqlParaMongo {

    record Lote(List<String> chaves, List<Document> documentos) {}
    record Resultado(int inseridos, int iguais, int conflitos) {}
    static final class Carga {
        final Map<String, Lote> lotes = new LinkedHashMap<>();

        Document buscar(String colecao, String campo, Object valor) {
            return lotes.get(colecao).documentos().stream()
                    .filter(doc -> Objects.equals(doc.get(campo), valor)).findFirst().orElse(null);
        }
    }

    public void migrarTudo() throws SQLException {
        try (Connection pgConn = ConexaoPostgres.getConnection();
             MongoClient mongoClient = ConexaoMongo.criarClient()) {
            MongoDatabase db = ConexaoMongo.getDatabase(mongoClient);
            Carga carga = preparar(pgConn);
            aplicar(db, carga);
        }
    }

    int aplicar(MongoDatabase db, Carga carga) {
        verificarDestino(db, carga);
        int conflitos = 0;
        for (var entry : carga.lotes.entrySet()) {
            Resultado resultado = gravar(db, entry.getKey(), entry.getValue());
            conflitos += resultado.conflitos();
            System.out.printf("%s: %d inseridos, %d iguais, %d conflitos%n",
                    entry.getKey(), resultado.inseridos(), resultado.iguais(), resultado.conflitos());
        }
        System.out.println("Carga verificada. Conflitos preservados: " + conflitos);
        return conflitos;
    }

    private void verificarDestino(MongoDatabase db, Carga carga) {
        for (var entry : carga.lotes.entrySet()) {
            String nome = entry.getKey();
            Document info = db.listCollections().filter(Filters.eq("name", nome)).first();
            if (info == null || !"universidade-parte2-v2".equals(info.getEmbedded(
                    List.of("options", "validator", "$jsonSchema", "title"), String.class))) {
                throw new IllegalStateException("Validador esperado ausente em " + nome);
            }
            boolean pk = false;
            for (Document indice : db.getCollection(nome).listIndexes()) {
                Document campos = indice.get("key", Document.class);
                if (indice.getBoolean("unique", false) && !indice.containsKey("partialFilterExpression")
                        && new ArrayList<>(campos.keySet()).equals(entry.getValue().chaves())) pk = true;
            }
            if (!pk) throw new IllegalStateException("Índice único da chave ausente em " + nome);
        }
    }

    Carga preparar(Connection pgConn) throws SQLException {
        pgConn.setReadOnly(true);
        pgConn.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
        pgConn.setAutoCommit(false);
        Carga carga = new Carga();
        migrarUsuarios(pgConn, carga);
        migrarDepartamentosBase(pgConn, carga);
        migrarProfessores(pgConn, carga);
        for (var departamento : carga.lotes.get("departamentos").documentos()) {
            String chefe = departamento.getString("chefe");
            if (chefe != null) validarFk(carga, "professores", "mat_professor", chefe,
                    "departamento.chefe");
        }
        migrarCursos(pgConn, carga);
        migrarEstudantes(pgConn, carga);
        migrarVinculos(pgConn, carga);
        migrarProjetos(pgConn, carga);
        migrarPlanos(pgConn, carga);
        migrarDisciplinas(pgConn, carga);
        migrarSemestres(pgConn, carga);
        migrarSalas(pgConn, carga);
        migrarHorarios(pgConn, carga);
        migrarTurmas(pgConn, carga);
        migrarLeciona(pgConn, carga);
        migrarAlocacoes(pgConn, carga);
        migrarCursa(pgConn, carga);
        pgConn.commit();
        return carga;
    }

    static Resultado gravar(MongoDatabase db, String nome, Lote lote) {
        MongoCollection<Document> col = db.getCollection(nome);
        int inseridos = 0;
        int iguais = 0;
        int conflitos = 0;
        for (Document doc : lote.documentos()) {
            Bson filtro = Filters.and(lote.chaves().stream()
                    .map(campo -> Filters.eq(campo, doc.get(campo))).toList());
            try {
                if (col.updateOne(filtro, new Document("$setOnInsert", doc),
                        new UpdateOptions().upsert(true)).getUpsertedId() != null) {
                    inseridos++;
                    continue;
                }
            } catch (MongoWriteException e) {
                if (e.getError().getCategory() != ErrorCategory.DUPLICATE_KEY) {
                    throw new IllegalStateException("Falha de escrita na coleção " + nome
                            + " (código " + e.getCode() + "). A carga pode ser retomada.");
                }
            }
            Document atual = col.find(filtro).first();
            if (atual == null) {
                throw new IllegalStateException("Conflito de chave alternativa em " + nome
                        + " (linha " + (inseridos + iguais + conflitos + 1) + "). Carga interrompida.");
            }
            if (mesmoConteudo(atual, doc)) {
                iguais++;
            } else {
                conflitos++;
                // Use a posição na origem para localizar a linha sem expor CPF ou valores.
                System.out.printf("Conflito em %s (linha %d da consulta ordenada)%n",
                        nome, inseridos + iguais + conflitos);
            }
        }
        return new Resultado(inseridos, iguais, conflitos);
    }

    static boolean mesmoConteudo(Document atual, Document origem) {
        if (atual == null) return false;
        Document copia = new Document(atual);
        copia.remove("_id");
        return copia.equals(origem);
    }

    private void salvarDocumentos(Carga carga, String colecao, String campo, List<Document> documentos) {
        salvarDocumentos(carga, colecao, List.of(campo), documentos);
    }

    private void salvarDocumentos(Carga carga, String colecao, List<String> campos, List<Document> documentos) {
        carga.lotes.put(colecao, new Lote(campos, documentos));
    }

    private void migrarUsuarios(Connection pgConn, Carga carga) throws SQLException {
        String sql = "SELECT cpf, nome, data_nascimento, email, telefone, login, senha "
                + "FROM universidade.usuario ORDER BY cpf";
        List<Document> docs = new ArrayList<>();

        try (PreparedStatement ps = pgConn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                docs.add(new Document("cpf", rs.getLong("cpf"))
                        .append("nome", rs.getString("nome"))
                        .append("data_nascimento", lerData(rs, "data_nascimento"))
                        .append("email", lerArrayTexto(rs, "email"))
                        .append("telefone", lerArrayTexto(rs, "telefone"))
                        .append("login", rs.getString("login"))
                        .append("senha", rs.getString("senha")));
            }
        }
        salvarDocumentos(carga, "usuarios", "cpf", docs);
    }

    private void migrarDepartamentosBase(Connection pgConn, Carga carga) throws SQLException {
        String sql = "SELECT cod_depto, nome, chefe, orcamento, comissal "
                + "FROM universidade.departamento ORDER BY cod_depto";
        List<Document> docs = new ArrayList<>();

        try (PreparedStatement ps = pgConn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String codDepto = rs.getString("cod_depto");
                String chefe = rs.getString("chefe");
                docs.add(new Document("cod_depto", codDepto)
                        .append("nome", rs.getString("nome"))
                        .append("chefe", chefe)
                        .append("orcamento", lerDouble(rs, "orcamento"))
                        .append("comissal", lerDouble(rs, "comissal")));
            }
        }
        salvarDocumentos(carga, "departamentos", "cod_depto", docs);
    }

    private void migrarProfessores(Connection pgConn, Carga carga) throws SQLException {
        String sql = "SELECT mat_professor, cpf, departamento, formacao, data_admissao, "
                + "tipo_jornada_trabalho, salario FROM universidade.professor ORDER BY mat_professor";
        List<Document> docs = new ArrayList<>();

        try (PreparedStatement ps = pgConn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String matProf = rs.getString("mat_professor");
                Long cpf = lerLong(rs, "cpf");
                String depto = rs.getString("departamento");

                if (cpf != null) {
                    validarFk(carga, "usuarios", "cpf", cpf, "professor(" + matProf + ").cpf");
                }
                if (depto != null) {
                    validarFk(carga, "departamentos", "cod_depto", depto,
                            "professor(" + matProf + ").departamento");
                }

                docs.add(new Document("mat_professor", matProf)
                        .append("cpf", cpf)
                        .append("departamento", depto)
                        .append("formacao", rs.getString("formacao"))
                        .append("data_admissao", lerData(rs, "data_admissao"))
                        .append("tipo_jornada_trabalho", rs.getString("tipo_jornada_trabalho"))
                        .append("salario", lerDouble(rs, "salario")));
            }
        }
        salvarDocumentos(carga, "professores", "mat_professor", docs);
    }

    private void migrarCursos(Connection pgConn, Carga carga) throws SQLException {
        String sql = "SELECT idcurso, nome, grau, turno, campus, nivel FROM universidade.curso ORDER BY idcurso";
        List<Document> docs = new ArrayList<>();

        try (PreparedStatement ps = pgConn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                docs.add(new Document("idcurso", rs.getInt("idcurso"))
                        .append("nome", rs.getString("nome"))
                        .append("grau", rs.getString("grau"))
                        .append("turno", rs.getString("turno"))
                        .append("campus", rs.getString("campus"))
                        .append("nivel", rs.getString("nivel")));
            }
        }
        salvarDocumentos(carga, "cursos", "idcurso", docs);
    }

    private void migrarEstudantes(Connection pgConn, Carga carga) throws SQLException {
        String sql = "SELECT mat_estudante, cpf, mc, ano_ingresso FROM universidade.estudante ORDER BY mat_estudante";
        List<Document> docs = new ArrayList<>();

        try (PreparedStatement ps = pgConn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String matEst = rs.getString("mat_estudante");
                Long cpf = lerLong(rs, "cpf");
                if (cpf != null) {
                    validarFk(carga, "usuarios", "cpf", cpf, "estudante(" + matEst + ").cpf");
                }
                docs.add(new Document("mat_estudante", matEst)
                        .append("cpf", cpf)
                        .append("mc", lerDouble(rs, "mc"))
                        .append("ano_ingresso", lerInteger(rs, "ano_ingresso")));
            }
        }
        salvarDocumentos(carga, "estudantes", "mat_estudante", docs);
    }

    private void migrarVinculos(Connection pgConn, Carga carga) throws SQLException {
        String sql = "SELECT idvinculo, mat_estudante, curso, data_entrada, status, data_saida "
                + "FROM universidade.vinculo ORDER BY idvinculo";
        List<Document> docs = new ArrayList<>();

        try (PreparedStatement ps = pgConn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                int idVinculo = rs.getInt("idvinculo");
                String matEst = rs.getString("mat_estudante");
                Integer curso = lerInteger(rs, "curso");

                if (matEst != null) {
                    validarFk(carga, "estudantes", "mat_estudante", matEst,
                            "vinculo(" + idVinculo + ").mat_estudante");
                }
                if (curso != null) {
                    validarFk(carga, "cursos", "idcurso", curso,
                            "vinculo(" + idVinculo + ").curso");
                }

                docs.add(new Document("idvinculo", idVinculo)
                        .append("mat_estudante", matEst)
                        .append("curso", curso)
                        .append("data_entrada", lerData(rs, "data_entrada"))
                        .append("status", rs.getString("status"))
                        .append("data_saida", lerData(rs, "data_saida")));
            }
        }
        salvarDocumentos(carga, "vinculos", "idvinculo", docs);
    }

    private void migrarProjetos(Connection pgConn, Carga carga) throws SQLException {
        String sql = "SELECT id_projeto, descricao FROM universidade.projeto ORDER BY id_projeto";
        List<Document> docs = new ArrayList<>();

        try (PreparedStatement ps = pgConn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                docs.add(new Document("id_projeto", rs.getInt("id_projeto"))
                        .append("descricao", rs.getString("descricao"))
                        .append("planos", new ArrayList<Document>()));
            }
        }
        salvarDocumentos(carga, "projetos", "id_projeto", docs);
    }

    private void migrarPlanos(Connection pgConn, Carga carga) throws SQLException {
        String sql = "SELECT id_projeto, mat_professor, mat_estudante, ano "
                + "FROM universidade.plano ORDER BY mat_estudante, ano";
        List<Document> docs = new ArrayList<>();

        try (PreparedStatement ps = pgConn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Integer idProjeto = lerInteger(rs, "id_projeto");
                String matProf = rs.getString("mat_professor");
                String matEst = rs.getString("mat_estudante");
                int ano = rs.getInt("ano");

                if (idProjeto != null) {
                    validarFk(carga, "projetos", "id_projeto", idProjeto,
                            "plano(" + matEst + "," + ano + ").id_projeto");
                }
                if (matProf != null) {
                    validarFk(carga, "professores", "mat_professor", matProf,
                            "plano(" + matEst + "," + ano + ").mat_professor");
                }
                if (matEst != null) {
                    validarFk(carga, "estudantes", "mat_estudante", matEst,
                            "plano(" + matEst + "," + ano + ").mat_estudante");
                }

                docs.add(new Document("id_projeto", idProjeto)
                        .append("mat_professor", matProf)
                        .append("mat_estudante", matEst)
                        .append("ano", ano));
            }
        }

        salvarDocumentos(carga, "planos", List.of("mat_estudante", "ano"), docs);

        for (Document doc : docs) {
            Integer idProjeto = doc.getInteger("id_projeto");
            if (idProjeto != null) {
                Document subdoc = new Document("mat_professor", doc.getString("mat_professor"))
                        .append("mat_estudante", doc.getString("mat_estudante"))
                        .append("ano", doc.getInteger("ano"));
                carga.buscar("projetos", "id_projeto", idProjeto).getList("planos", Document.class).add(subdoc);
            }
        }
    }

    private void migrarDisciplinas(Connection pgConn, Carga carga) throws SQLException {
        String sql = "SELECT cod_disc, nome, pre_req, creditos, depto_responsavel "
                + "FROM universidade.disciplina ORDER BY cod_disc";
        List<Document> docs = new ArrayList<>();
        List<Document> preReqs = new ArrayList<>();

        try (PreparedStatement ps = pgConn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String codDisc = rs.getString("cod_disc");
                String preReq = rs.getString("pre_req");
                String depto = rs.getString("depto_responsavel");

                if (depto != null) {
                    validarFk(carga, "departamentos", "cod_depto", depto,
                            "disciplina(" + codDisc + ").depto_responsavel");
                }
                if (preReq != null) {
                    preReqs.add(new Document("cod_disc", codDisc).append("pre_req", preReq));
                }

                docs.add(new Document("cod_disc", codDisc)
                        .append("nome", rs.getString("nome"))
                        .append("pre_req", preReq)
                        .append("creditos", lerInteger(rs, "creditos"))
                        .append("depto_responsavel", depto));
            }
        }

        salvarDocumentos(carga, "disciplinas", "cod_disc", docs);
        for (Document item : preReqs) {
            validarFk(carga, "disciplinas", "cod_disc", item.getString("pre_req"),
                    "disciplina(" + item.getString("cod_disc") + ").pre_req");
        }
    }

    private void migrarSemestres(Connection pgConn, Carga carga) throws SQLException {
        String sql = "SELECT ano, semestre, data_inicio, data_fom FROM universidade.semestre ORDER BY ano, semestre";
        List<Document> docs = new ArrayList<>();

        try (PreparedStatement ps = pgConn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                docs.add(new Document("ano", rs.getInt("ano"))
                        .append("semestre", rs.getInt("semestre"))
                        .append("data_inicio", lerData(rs, "data_inicio"))
                        .append("data_fom", lerData(rs, "data_fom")));
            }
        }
        salvarDocumentos(carga, "semestres", List.of("ano", "semestre"), docs);
    }

    private void migrarSalas(Connection pgConn, Carga carga) throws SQLException {
        String sql = "SELECT id_sala, descricao FROM universidade.sala ORDER BY id_sala";
        List<Document> docs = new ArrayList<>();

        try (PreparedStatement ps = pgConn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                docs.add(new Document("id_sala", rs.getInt("id_sala"))
                        .append("descricao", rs.getString("descricao")));
            }
        }
        salvarDocumentos(carga, "salas", "id_sala", docs);
    }

    private void migrarHorarios(Connection pgConn, Carga carga) throws SQLException {
        String sql = "SELECT id_horario, dia, slot FROM universidade.horario ORDER BY id_horario";
        List<Document> docs = new ArrayList<>();

        try (PreparedStatement ps = pgConn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                docs.add(new Document("id_horario", rs.getInt("id_horario"))
                        .append("dia", rs.getString("dia"))
                        .append("slot", rs.getInt("slot")));
            }
        }
        salvarDocumentos(carga, "horarios", "id_horario", docs);
    }

    private void migrarTurmas(Connection pgConn, Carga carga) throws SQLException {
        String sql = "SELECT id_turma, cod_disc, numero, ano, semestre FROM universidade.turma ORDER BY id_turma";
        List<Document> docs = new ArrayList<>();

        try (PreparedStatement ps = pgConn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                int idTurma = rs.getInt("id_turma");
                String codDisc = rs.getString("cod_disc");
                Integer ano = lerInteger(rs, "ano");
                Integer semestre = lerInteger(rs, "semestre");

                validarFk(carga, "disciplinas", "cod_disc", codDisc, "turma(" + idTurma + ").cod_disc");
                Document semDoc = null;
                if (ano != null && semestre != null) {
                    semDoc = carga.lotes.get("semestres").documentos().stream()
                            .filter(sem -> ano.equals(sem.getInteger("ano")) &&
                                    semestre.equals(sem.getInteger("semestre")))
                            .findFirst().orElseThrow(() -> new IllegalStateException("Turma com semestre ausente"));
                }

                Document semestreInfo = new Document("data_inicio", semDoc != null ? semDoc.getString("data_inicio") : null)
                        .append("data_fom", semDoc != null ? semDoc.getString("data_fom") : null);

                docs.add(new Document("id_turma", idTurma)
                        .append("cod_disc", codDisc)
                        .append("numero", lerInteger(rs, "numero"))
                        .append("ano", ano)
                        .append("semestre", semestre)
                        .append("semestre_info", semestreInfo)
                        .append("professores_lecionam", new ArrayList<String>())
                        .append("alocacoes", new ArrayList<Document>()));
            }
        }
        salvarDocumentos(carga, "turmas", "id_turma", docs);
    }

    private void migrarLeciona(Connection pgConn, Carga carga) throws SQLException {
        String sql = "SELECT id_turma, mat_professor FROM universidade.leciona ORDER BY id_turma, mat_professor";
        List<Document> docs = new ArrayList<>();

        try (PreparedStatement ps = pgConn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                int idTurma = rs.getInt("id_turma");
                String matProf = rs.getString("mat_professor");

                validarFk(carga, "turmas", "id_turma", idTurma,
                        "leciona(" + idTurma + "," + matProf + ").id_turma");
                validarFk(carga, "professores", "mat_professor", matProf,
                        "leciona(" + idTurma + "," + matProf + ").mat_professor");

                docs.add(new Document("id_turma", idTurma).append("mat_professor", matProf));
            }
        }

        salvarDocumentos(carga, "leciona", List.of("id_turma", "mat_professor"), docs);

        for (Document doc : docs) {
            carga.buscar("turmas", "id_turma", doc.getInteger("id_turma"))
                    .getList("professores_lecionam", String.class).add(doc.getString("mat_professor"));
        }
    }

    private void migrarAlocacoes(Connection pgConn, Carga carga) throws SQLException {
        String sql = "SELECT id_turma, id_horario, id_sala FROM universidade.alocacao ORDER BY id_turma, id_horario";
        List<Document> docs = new ArrayList<>();

        try (PreparedStatement ps = pgConn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                int idTurma = rs.getInt("id_turma");
                int idHorario = rs.getInt("id_horario");
                Integer idSala = lerInteger(rs, "id_sala");

                docs.add(new Document("id_turma", idTurma)
                        .append("id_horario", idHorario)
                        .append("id_sala", idSala));
            }
        }

        salvarDocumentos(carga, "alocacoes", List.of("id_turma", "id_horario"), docs);

        for (Document doc : docs) {
            int idTurma = doc.getInteger("id_turma");
            int idHorario = doc.getInteger("id_horario");
            Integer idSala = doc.getInteger("id_sala");

            Document horDoc = carga.buscar("horarios", "id_horario", idHorario);
            Document salaDoc = idSala != null ? carga.buscar("salas", "id_sala", idSala) : null;

            Document subdoc = new Document("id_horario", idHorario)
                    .append("dia", horDoc != null ? horDoc.getString("dia") : null)
                    .append("slot", horDoc != null ? horDoc.get("slot") : null)
                    .append("id_sala", idSala)
                    .append("descricao_sala", salaDoc != null ? salaDoc.getString("descricao") : null);

            Document turma = carga.buscar("turmas", "id_turma", idTurma);
            if (turma != null) turma.getList("alocacoes", Document.class).add(subdoc);
        }
    }

    private void migrarCursa(Connection pgConn, Carga carga) throws SQLException {
        String sql = "SELECT mat_estudante, id_turma, nota FROM universidade.cursa ORDER BY mat_estudante, id_turma";
        List<Document> docs = new ArrayList<>();

        try (PreparedStatement ps = pgConn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String matEst = rs.getString("mat_estudante");
                int idTurma = rs.getInt("id_turma");

                validarFk(carga, "estudantes", "mat_estudante", matEst,
                        "cursa(" + matEst + "," + idTurma + ").mat_estudante");
                validarFk(carga, "turmas", "id_turma", idTurma,
                        "cursa(" + matEst + "," + idTurma + ").id_turma");

                docs.add(new Document("mat_estudante", matEst)
                        .append("id_turma", idTurma)
                        .append("nota", lerDouble(rs, "nota")));
            }
        }
        salvarDocumentos(carga, "cursa", List.of("mat_estudante", "id_turma"), docs);
    }

    private void validarFk(Carga carga, String colecao, String campo, Object valor, String contexto) {
        if (carga.buscar(colecao, campo, valor) == null) {
            throw new IllegalStateException("Referência ausente na origem: " + contexto);
        }
    }

    private Long lerLong(ResultSet rs, String coluna) throws SQLException {
        long val = rs.getLong(coluna);
        return rs.wasNull() ? null : val;
    }

    private Integer lerInteger(ResultSet rs, String coluna) throws SQLException {
        int val = rs.getInt(coluna);
        return rs.wasNull() ? null : val;
    }

    private Double lerDouble(ResultSet rs, String coluna) throws SQLException {
        double val = rs.getDouble(coluna);
        return rs.wasNull() ? null : val;
    }

    private String lerData(ResultSet rs, String coluna) throws SQLException {
        Date dt = rs.getDate(coluna);
        return dt != null ? dt.toLocalDate().toString() : null;
    }

    private List<String> lerArrayTexto(ResultSet rs, String coluna) throws SQLException {
        Array array = rs.getArray(coluna);
        if (array == null) {
            return null;
        }
        return new ArrayList<>(Arrays.asList((String[]) array.getArray()));
    }
}
