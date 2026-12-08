package br.ufs.engdados.service;

import br.ufs.engdados.config.ConexaoPostgres;
import br.ufs.engdados.dao.nosql.CursoMongoDAO;
import br.ufs.engdados.dao.nosql.EstudanteMongoDAO;
import br.ufs.engdados.dao.nosql.UsuarioMongoDAO;
import br.ufs.engdados.dao.nosql.VinculoMongoDAO;
import com.mongodb.MongoWriteException;
import com.mongodb.client.MongoClients;
import com.mongodb.client.model.Filters;
import java.util.List;
import org.bson.Document;

public class TesteParte2Mongo {
    public static void main(String[] args) throws Exception {
        if (args.length != 2 || !args[0].matches("ufs_demo_[a-z0-9_]{1,32}")
                || !args[1].matches("ufs_demo_[a-z0-9_]{1,32}") || args[0].equals(args[1])) {
            throw new IllegalArgumentException("Informe dois bancos locais ufs_demo_ distintos e recém-criados.");
        }
        try (var client = MongoClients.create(DemonstracaoMongo.URI_LOCAL)) {
            var db = client.getDatabase(args[0]);
            var alvo = client.getDatabase(args[1]);
            exige(db.listCollectionNames().into(new java.util.ArrayList<>()).size() == 16, "esquema CRUD");
            exige(alvo.listCollectionNames().into(new java.util.ArrayList<>()).size() == 16, "esquema carga");
            var u = new UsuarioMongoDAO(client, db);
            var e = new EstudanteMongoDAO(client, db);
            var c = new CursoMongoDAO(client, db);
            var v = new VinculoMongoDAO(client, db);
            long cpf = 123L;

            u.inserir(new Document("cpf", cpf).append("nome", "Fictício").append("senha", "valor-ficticio"));
            exige(!u.buscarPorCpf(cpf).containsKey("senha") && !u.listarTodos().getFirst().containsKey("senha"), "projeção senha");
            exige(u.atualizar(cpf, new Document("nome", "Alterado")), "update usuário");
            exige("Alterado".equals(u.buscarPorCpf(cpf).getString("nome")), "read usuário atualizado");
            erroMongo(11000, () -> u.inserir(new Document("cpf", cpf).append("nome", "Repetido")));
            erroMongo(121, () -> db.getCollection("usuarios").insertOne(new Document("cpf", 124L)));
            erroMongo(121, () -> db.getCollection("usuarios").insertOne(new Document("cpf", 124L).append("nome", null)));
            erroMongo(121, () -> db.getCollection("usuarios").insertOne(new Document("cpf", "124").append("nome", "Tipo inválido")));

            c.inserir(curso(1));
            c.inserir(curso(2));
            exige(c.listarTodos().size() == 2, "UNIQUE com NULL em curso");
            c.atualizar(1, new Document("campus", "Campus").append("nivel", "Graduação"));
            exige("Campus".equals(c.buscarPorId(1).getString("campus")), "update curso");
            erroMongo(11000, () -> c.atualizar(2, new Document("campus", "Campus").append("nivel", "Graduação")));
            erroMongo(121, () -> c.atualizar(2, new Document("turno", "Inválido")));

            rejeita(IllegalArgumentException.class, () -> e.inserir(new Document("mat_estudante", "FALTA").append("cpf", 999L)));
            e.inserir(new Document("mat_estudante", "E01").append("cpf", cpf).append("mc", 9.0));
            exige(e.atualizar("E01", new Document("mc", 8.0)), "update estudante");
            exige(e.buscarPorMatricula("E01").getDouble("mc") == 8.0, "read estudante");
            erroMongo(121, () -> e.atualizar("E01", new Document("mc", 8.25)));
            v.inserir(new Document("idvinculo", 1).append("mat_estudante", "E01").append("curso", 1));
            exige(v.atualizar(1, new Document("status", "Graduado")), "update vínculo");
            exige("Graduado".equals(v.buscarPorId(1).getString("status")), "read vínculo");
            rejeita(IllegalArgumentException.class, () -> v.atualizar(1, new Document("curso", 999)));
            rejeita(IllegalArgumentException.class, () -> v.inserir(new Document("idvinculo", 2).append("mat_estudante", "X")));
            v.inserir(new Document("idvinculo", 2).append("curso", null).append("mat_estudante", null));

            var planos = db.getCollection("planos");
            var projetos = db.getCollection("projetos");
            var plano = new Document("mat_estudante", "E01").append("ano", 2026);
            planos.insertOne(new Document(plano));
            rejeita(IllegalStateException.class, () -> e.deletar("E01"));
            planos.deleteOne(Filters.eq("mat_estudante", "E01"));
            projetos.insertOne(new Document("id_projeto", 1).append("planos", List.of(plano)));
            rejeita(IllegalStateException.class, () -> e.deletar("E01"));
            projetos.deleteOne(Filters.eq("id_projeto", 1));

            exige(u.deletar(cpf) && u.buscarPorCpf(cpf) == null
                    && e.buscarPorMatricula("E01").get("cpf") == null, "delete usuário com SET NULL");
            exige(c.deletar(1) && c.buscarPorId(1) == null
                    && v.buscarPorId(1).get("curso") == null, "delete curso com SET NULL");
            var cursa = db.getCollection("cursa");
            cursa.insertOne(new Document("mat_estudante", "E01").append("id_turma", 1));
            exige(e.deletar("E01") && e.buscarPorMatricula("E01") == null
                    && v.buscarPorId(1).get("mat_estudante") == null
                    && cursa.countDocuments() == 0, "delete estudante com SET NULL e CASCADE");
            exige(v.deletar(1) && v.buscarPorId(1) == null, "delete vínculo");
            try (var tarefas = java.util.concurrent.Executors.newFixedThreadPool(2)) {
                for (int rodada = 0; rodada < 8; rodada++) {
                    int id = 100 + rodada;
                    var pronto = new java.util.concurrent.CountDownLatch(1);
                    c.inserir(curso(id));
                    var inserir = tarefas.submit(() -> {
                        pronto.await();
                        try {
                            v.inserir(new Document("idvinculo", id).append("curso", id));
                        } catch (IllegalArgumentException esperado) {
                            // A exclusão venceu a corrida.
                        }
                        return null;
                    });
                    var apagar = tarefas.submit(() -> {
                        pronto.await();
                        return c.deletar(id);
                    });
                    pronto.countDown();
                    inserir.get();
                    exige(apagar.get(), "exclusão concorrente");
                    var vinculo = v.buscarPorId(id);
                    exige(vinculo == null || vinculo.get("curso") == null, "referência concorrente sem órfão");
                }
            }
            System.out.println("CRUD e restrições: todas as verificações passaram.");

            var migrador = new MigradorSqlParaMongo();
            try (var pg = ConexaoPostgres.getConnection()) {
                var carga = migrador.preparar(pg);
                exige(carga.lotes.size() == 16, "16 lotes");
                var lote = carga.lotes.get("usuarios");
                var original = lote.documentos().getFirst();
                // Simula a retomada após a gravação da primeira linha.
                exige(MigradorSqlParaMongo.gravar(alvo, "usuarios",
                        new MigradorSqlParaMongo.Lote(lote.chaves(), List.of(original))).inseridos() == 1, "carga parcial");
                exige(migrador.aplicar(alvo, carga) == 0, "retomada");
                exige(migrador.aplicar(alvo, carga) == 0, "reexecução sem conflito");
                var usuarios = new UsuarioMongoDAO(client, alvo);
                long chave = original.getLong("cpf");
                exige(usuarios.atualizar(chave, new Document("nome", "Editado via CRUD")), "update pós-carga");
                exige(migrador.aplicar(alvo, carga) == 1, "relato de exatamente um conflito");
                exige("Editado via CRUD".equals(usuarios.buscarPorCpf(chave).getString("nome")), "preservação do CRUD");
                long total = 0;
                for (var entry : carga.lotes.entrySet()) {
                    long quantidade = alvo.getCollection(entry.getKey()).countDocuments();
                    exige(quantidade == entry.getValue().documentos().size(), "contagem em " + entry.getKey());
                    total += quantidade;
                }
                exige(total == 238, "238 documentos originais");
                var testeConflito = new MigradorSqlParaMongo.Lote(List.of("cpf"), List.of(
                        new Document("cpf", 999L).append("nome", "Colisão").append("login", original.getString("login"))));
                rejeita(IllegalStateException.class, () -> MigradorSqlParaMongo.gravar(alvo, "usuarios", testeConflito));
                exige(usuarios.buscarPorCpf(999L) == null, "chave alternativa conflitante não foi inserida");
            }
            System.out.println("Migração: retomada, reexecução, conflito e preservação verificadas.");
        }
    }

    private static Document curso(int id) {
        return new Document("idcurso", id).append("nome", "Curso").append("turno", "Noturno");
    }

    private static void rejeita(Class<? extends RuntimeException> tipo, Runnable operacao) {
        try {
            operacao.run();
        } catch (RuntimeException erro) {
            if (tipo.isInstance(erro)) return;
            throw erro;
        }
        throw new AssertionError("Operação inválida foi aceita");
    }

    private static void erroMongo(int codigo, Runnable operacao) {
        try {
            operacao.run();
        } catch (MongoWriteException erro) {
            exige(erro.getCode() == codigo, "código MongoDB esperado: " + codigo);
            return;
        }
        throw new AssertionError("Operação inválida foi aceita");
    }

    private static void exige(boolean condicao, String contexto) {
        if (!condicao) throw new AssertionError(contexto);
    }
}
