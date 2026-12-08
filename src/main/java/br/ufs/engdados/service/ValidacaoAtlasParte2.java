package br.ufs.engdados.service;

import br.ufs.engdados.config.ConexaoMongo;
import br.ufs.engdados.config.ConexaoPostgres;
import br.ufs.engdados.dao.nosql.CursoMongoDAO;
import br.ufs.engdados.dao.nosql.EstudanteMongoDAO;
import br.ufs.engdados.dao.nosql.UsuarioMongoDAO;
import br.ufs.engdados.dao.nosql.VinculoMongoDAO;
import com.mongodb.MongoException;
import com.mongodb.MongoWriteException;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bson.Document;

public class ValidacaoAtlasParte2 {
    private record Chaves(long cpf, int curso, String matricula, int vinculo) {}
    private static final Chaves DESCARTAVEL = new Chaves(99_999_990_001L, 9901, "D9901", 9901);
    private static final Chaves PERSISTENTE = new Chaves(99_999_991_001L, 9911, "P9911", 9911);

    public static void main(String[] args) {
        String modo = args.length == 1 ? args[0] : "";
        try (var client = ConexaoMongo.criarClient()) {
            var db = ConexaoMongo.getDatabase(client);
            exige(ImplantacaoParte2.DESTINO.equals(db.getName()), "destino v2");
            exige("crud".equals(modo) || "persistir".equals(modo), "modo crud ou persistir");
            executar(client, db, "crud".equals(modo));
        } catch (MongoException e) {
            System.err.printf("MongoDB: %s (código %d)%n", e.getClass().getSimpleName(), e.getCode());
            System.exit(1);
        } catch (Exception e) {
            System.err.println(e instanceof IllegalStateException ? e.getMessage() : e.getClass().getSimpleName());
            System.exit(1);
        }
    }

    private static void executar(MongoClient client, MongoDatabase db, boolean descartavel) throws Exception {
        Chaves k = descartavel ? DESCARTAVEL : PERSISTENTE;
        var usuarios = new UsuarioMongoDAO(client, db);
        var cursos = new CursoMongoDAO(client, db);
        var estudantes = new EstudanteMongoDAO(client, db);
        var vinculos = new VinculoMongoDAO(client, db);
        exige(usuarios.buscarPorCpf(k.cpf()) == null && cursos.buscarPorId(k.curso()) == null
                && estudantes.buscarPorMatricula(k.matricula()) == null && vinculos.buscarPorId(k.vinculo()) == null,
                "chaves reservadas livres");
        String nome = descartavel ? "Usuário CRUD descartável" : "Usuário CRUD Hop";
        var usuario = new Document("cpf", k.cpf()).append("nome", nome);
        Set<String> criados = new HashSet<>();
        try {
            usuarios.inserir(usuario);
            criados.add("usuario");
            cursos.inserir(new Document("idcurso", k.curso())
                    .append("nome", descartavel ? "Curso CRUD descartável" : "Curso CRUD Hop")
                    .append("turno", "Noturno"));
            criados.add("curso");
            estudantes.inserir(new Document("mat_estudante", k.matricula())
                    .append("cpf", k.cpf()).append("mc", 8.0).append("ano_ingresso", 2026));
            criados.add("estudante");
            vinculos.inserir(new Document("idvinculo", k.vinculo()).append("curso", k.curso())
                    .append("mat_estudante", k.matricula()).append("status", "Ativo"));
            criados.add("vinculo");
            exige(nome.equals(usuarios.buscarPorCpf(k.cpf()).getString("nome"))
                    && "Noturno".equals(cursos.buscarPorId(k.curso()).getString("turno"))
                    && estudantes.buscarPorMatricula(k.matricula()).getLong("cpf") == k.cpf()
                    && vinculos.buscarPorId(k.vinculo()).getInteger("curso") == k.curso(), "quatro buscas após inserir");
            System.out.println("CREATE e READ aprovados para as quatro entidades.");

            String atualizado = nome + " atualizado";
            exige(usuarios.atualizar(k.cpf(), new Document("nome", atualizado)), "update usuário");
            exige(cursos.atualizar(k.curso(), new Document("campus", "Itabaiana")), "update curso");
            exige(estudantes.atualizar(k.matricula(), new Document("mc", 9.0)), "update estudante");
            String status = descartavel ? "Graduado" : "Formando";
            exige(vinculos.atualizar(k.vinculo(), new Document("status", status)), "update vínculo");
            List<Document> antes = lerCadeia(k, usuarios, cursos, estudantes, vinculos);
            exige(atualizado.equals(antes.get(0).getString("nome"))
                    && "Itabaiana".equals(antes.get(1).getString("campus"))
                    && antes.get(2).getDouble("mc") == 9.0
                    && status.equals(antes.get(3).getString("status")), "quatro valores atualizados");
            System.out.println("UPDATE aprovado para as quatro entidades.");

            if (descartavel) {
                erroMongo(11000, () -> usuarios.inserir(usuario));
                erroMongo(121, () -> cursos.atualizar(k.curso(), new Document("turno", "Inválido")));
                erroMongo(121, () -> usuarios.atualizar(k.cpf(), new Document("nome", null)));
                erroMongo(121, () -> estudantes.atualizar(k.matricula(), new Document("mc", 8.5)));
                erroReferencia(() -> vinculos.atualizar(k.vinculo(), new Document("curso", -9901)));

                var planos = db.getCollection("planos");
                var plano = new Document("mat_estudante", k.matricula()).append("ano", 2026);
                planos.insertOne(plano);
                try {
                    boolean bloqueou = false;
                    try {
                        estudantes.deletar(k.matricula());
                    } catch (IllegalStateException esperado) {
                        bloqueou = true;
                    }
                    exige(bloqueou && estudantes.buscarPorMatricula(k.matricula()) != null, "bloqueio por plano");
                } finally {
                    planos.deleteOne(Filters.eq("_id", plano.get("_id")));
                }
                exige(usuarios.deletar(k.cpf()) && usuarios.buscarPorCpf(k.cpf()) == null
                        && estudantes.buscarPorMatricula(k.matricula()).get("cpf") == null, "DELETE usuário e SET NULL");
                criados.remove("usuario");
                exige(cursos.deletar(k.curso()) && cursos.buscarPorId(k.curso()) == null
                        && vinculos.buscarPorId(k.vinculo()).get("curso") == null, "DELETE curso e SET NULL");
                criados.remove("curso");
                exige(estudantes.deletar(k.matricula()) && estudantes.buscarPorMatricula(k.matricula()) == null
                        && vinculos.buscarPorId(k.vinculo()).get("mat_estudante") == null, "DELETE estudante e SET NULL");
                criados.remove("estudante");
                exige(vinculos.deletar(k.vinculo()) && vinculos.buscarPorId(k.vinculo()) == null, "DELETE vínculo");
                criados.remove("vinculo");
                System.out.println("DELETE, restrições negativas e limpeza descartável aprovados.");
            } else {
                var simulado = MigradorSqlParaMongo.gravar(db, "usuarios",
                        new MigradorSqlParaMongo.Lote(List.of("cpf"), List.of(usuario)));
                exige(simulado.conflitos() == 1 && simulado.inseridos() == 0, "conflito com mesma chave preservado");
                exige(antes.equals(lerCadeia(k, usuarios, cursos, estudantes, vinculos)), "cadeia preservada após colisão simulada");
                try (var pg = ConexaoPostgres.getConnection()) {
                    var migrador = new MigradorSqlParaMongo();
                    var carga = migrador.preparar(pg);
                    exige(migrador.aplicar(db, carga) == 0, "reexecução da carga real sem conflitos originais");
                    ImplantacaoParte2.reconciliar(db, carga);
                }
                exige(antes.equals(lerCadeia(k, usuarios, cursos, estudantes, vinculos)),
                        "quatro documentos preservados após reexecução real");
                System.out.printf("Cadeia persistente validada: CPF %d, curso %d, matrícula %s, vínculo %d%n",
                        k.cpf(), k.curso(), k.matricula(), k.vinculo());
            }
        } finally {
            if (descartavel) {
                if (criados.contains("vinculo")) vinculos.deletar(k.vinculo());
                if (criados.contains("estudante")) estudantes.deletar(k.matricula());
                if (criados.contains("curso")) cursos.deletar(k.curso());
                if (criados.contains("usuario")) usuarios.deletar(k.cpf());
            }
        }
    }

    private static List<Document> lerCadeia(Chaves k, UsuarioMongoDAO usuarios, CursoMongoDAO cursos,
                                            EstudanteMongoDAO estudantes, VinculoMongoDAO vinculos) {
        return List.of(usuarios.buscarPorCpf(k.cpf()), cursos.buscarPorId(k.curso()),
                estudantes.buscarPorMatricula(k.matricula()), vinculos.buscarPorId(k.vinculo()));
    }

    private static void exige(boolean ok, String contexto) {
        if (!ok) throw new IllegalStateException("Validação falhou: " + contexto);
    }

    private static void erroMongo(int codigo, Runnable acao) {
        try {
            acao.run();
        } catch (MongoWriteException e) {
            exige(e.getCode() == codigo, "código esperado " + codigo);
            return;
        }
        throw new IllegalStateException("Restrição esperada não rejeitou a escrita.");
    }

    private static void erroReferencia(Runnable acao) {
        try {
            acao.run();
        } catch (IllegalArgumentException esperado) {
            return;
        }
        throw new IllegalStateException("Referência inexistente foi aceita.");
    }
}
