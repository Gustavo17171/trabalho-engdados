package br.ufs.engdados.service;

import br.ufs.engdados.dao.nosql.CursoMongoDAO;
import br.ufs.engdados.dao.nosql.EstudanteMongoDAO;
import br.ufs.engdados.dao.nosql.UsuarioMongoDAO;
import br.ufs.engdados.dao.nosql.VinculoMongoDAO;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.MongoClient;
import org.bson.Document;

public class DemonstracaoMongo {
    static final String URI_LOCAL = "mongodb://127.0.0.1:27982/?replicaSet=ufs_parte2";

    public static void executarLocal(String nome, Runnable pausa) {
        if (nome == null || !nome.matches("ufs_demo_[a-z0-9_]{1,32}")) {
            throw new IllegalArgumentException("Informe um nome ufs_demo_... em UFS_MONGO_DEMO_DB.");
        }
        try (var client = MongoClients.create(URI_LOCAL)) {
            var db = client.getDatabase(nome);
            if (db.listCollections().into(new java.util.ArrayList<>()).size() != 16) {
                throw new IllegalStateException("Inicialize as 16 coleções locais antes da demonstração.");
            }
            executar(client, db, pausa);
        }
    }

    private static void executar(MongoClient client, MongoDatabase db, Runnable pausa) {
        long cpf = 99_999_990_001L;
        int cursoId = 9901;
        int vinculoId = 9901;
        String matricula = "D9901";
        var usuarios = new UsuarioMongoDAO(client, db);
        var cursos = new CursoMongoDAO(client, db);
        var estudantes = new EstudanteMongoDAO(client, db);
        var vinculos = new VinculoMongoDAO(client, db);

        if (usuarios.buscarPorCpf(cpf) != null || cursos.buscarPorId(cursoId) != null
                || estudantes.buscarPorMatricula(matricula) != null || vinculos.buscarPorId(vinculoId) != null) {
            throw new IllegalStateException("As chaves de demonstração precisam estar livres.");
        }
        System.out.println("Antes do CREATE: as quatro chaves descartáveis estão ausentes.");
        pausa.run();

        usuarios.inserir(new Document("cpf", cpf).append("nome", "Usuário Demo"));
        mostrar("01 CREATE usuário", usuarios.buscarPorCpf(cpf));
        pausa.run();
        cursos.inserir(new Document("idcurso", cursoId).append("nome", "Curso Demo").append("turno", "Noturno"));
        mostrar("02 CREATE curso", cursos.buscarPorId(cursoId));
        pausa.run();
        estudantes.inserir(new Document("mat_estudante", matricula).append("cpf", cpf).append("mc", 8.0));
        mostrar("03 CREATE estudante", estudantes.buscarPorMatricula(matricula));
        pausa.run();
        vinculos.inserir(new Document("idvinculo", vinculoId).append("mat_estudante", matricula)
                .append("curso", cursoId).append("status", "Ativo"));
        mostrar("04 CREATE vínculo", vinculos.buscarPorId(vinculoId));
        pausa.run();

        mostrar("05 READ usuário", usuarios.buscarPorCpf(cpf));
        pausa.run();
        mostrar("06 READ curso", cursos.buscarPorId(cursoId));
        pausa.run();
        mostrar("07 READ estudante", estudantes.buscarPorMatricula(matricula));
        pausa.run();
        mostrar("08 READ vínculo", vinculos.buscarPorId(vinculoId));
        pausa.run();

        usuarios.atualizar(cpf, new Document("nome", "Usuário Demo Atualizado"));
        mostrar("09 UPDATE usuário", usuarios.buscarPorCpf(cpf));
        pausa.run();
        cursos.atualizar(cursoId, new Document("campus", "Itabaiana"));
        mostrar("10 UPDATE curso", cursos.buscarPorId(cursoId));
        pausa.run();
        estudantes.atualizar(matricula, new Document("mc", 9.0));
        mostrar("11 UPDATE estudante", estudantes.buscarPorMatricula(matricula));
        pausa.run();
        vinculos.atualizar(vinculoId, new Document("status", "Graduado"));
        mostrar("12 UPDATE vínculo", vinculos.buscarPorId(vinculoId));
        pausa.run();

        vinculos.deletar(vinculoId);
        mostrar("13 DELETE vínculo", vinculos.buscarPorId(vinculoId));
        pausa.run();
        estudantes.deletar(matricula);
        mostrar("14 DELETE estudante", estudantes.buscarPorMatricula(matricula));
        pausa.run();
        cursos.deletar(cursoId);
        mostrar("15 DELETE curso", cursos.buscarPorId(cursoId));
        pausa.run();
        usuarios.deletar(cpf);
        mostrar("16 DELETE usuário", usuarios.buscarPorCpf(cpf));
    }

    private static void mostrar(String operacao, Document resultado) {
        System.out.printf("%s → %s%n", operacao, resultado == null ? "ausente" : resultado.toJson());
    }
}
