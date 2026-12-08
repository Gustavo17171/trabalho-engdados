package br.ufs.engdados.dao.nosql;

import com.mongodb.client.ClientSession;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.Updates;
import com.mongodb.client.result.UpdateResult;
import org.bson.Document;

import java.util.ArrayList;
import java.util.List;

public class EstudanteMongoDAO {

    private final MongoClient client;
    private final MongoCollection<Document> estudantes;
    private final MongoCollection<Document> usuarios;
    private final MongoCollection<Document> vinculos;
    private final MongoCollection<Document> cursa;
    private final MongoCollection<Document> planos;
    private final MongoCollection<Document> projetos;

    public EstudanteMongoDAO(MongoClient client, MongoDatabase db) {
        this.client = client;
        this.estudantes = db.getCollection("estudantes");
        this.usuarios = db.getCollection("usuarios");
        this.vinculos = db.getCollection("vinculos");
        this.cursa = db.getCollection("cursa");
        this.planos = db.getCollection("planos");
        this.projetos = db.getCollection("projetos");
    }

    public void inserir(Document estudante) {
        if (estudante == null || estudante.getString("mat_estudante") == null) {
            throw new IllegalArgumentException("Estudante deve conter mat_estudante.");
        }

        CamposMongo.validarCpf(estudante);
        try (var sessao = client.startSession()) {
            sessao.withTransaction(() -> {
                validarReferencia(sessao, estudante);
                estudantes.insertOne(sessao, new Document(estudante));
                return null;
            });
        }
    }

    public Document buscarPorMatricula(String matEstudante) {
        return estudantes.find(Filters.eq("mat_estudante", matEstudante)).first();
    }

    public List<Document> listarTodos() {
        List<Document> lista = new ArrayList<>();
        estudantes.find().sort(Sorts.ascending("mat_estudante")).into(lista);
        return lista;
    }

    public boolean atualizar(String matEstudante, Document novosCampos) {
        if (novosCampos == null || novosCampos.isEmpty()) {
            return buscarPorMatricula(matEstudante) != null;
        }
        Document copia = new Document(novosCampos);
        copia.remove("_id");
        copia.remove("mat_estudante");

        CamposMongo.validarCpf(copia);
        if (copia.isEmpty()) {
            return buscarPorMatricula(matEstudante) != null;
        }

        try (var sessao = client.startSession()) {
            return sessao.withTransaction(() -> {
                validarReferencia(sessao, copia);
                UpdateResult res = estudantes.updateOne(sessao, Filters.eq("mat_estudante", matEstudante),
                        Updates.combine(copia.entrySet().stream()
                                .map(e -> Updates.set(e.getKey(), e.getValue())).toList()));
                return res.getMatchedCount() > 0;
            });
        }
    }

    private void validarReferencia(ClientSession sessao, Document estudante) {
        Long cpf = estudante.getLong("cpf");
        if (cpf != null) ReferenciaMongo.exigir(sessao, usuarios, Filters.eq("cpf", cpf), "cpf");
    }

    public boolean deletar(String matEstudante) {
        var filtro = Filters.eq("mat_estudante", matEstudante);
        try (var sessao = client.startSession()) {
            return sessao.withTransaction(() -> {
                if (planos.find(sessao, filtro).first() != null
                        || projetos.find(sessao, Filters.eq("planos.mat_estudante", matEstudante)).first() != null) {
                    // A matrícula integra a PK do plano e não pode receber SET NULL.
                    throw new IllegalStateException("Não é possível excluir estudante referenciado por plano.");
                }
                if (estudantes.deleteOne(sessao, filtro).getDeletedCount() == 0) return false;
                vinculos.updateMany(sessao, filtro, Updates.set("mat_estudante", null));
                cursa.deleteMany(sessao, filtro);
                return true;
            });
        }
    }
}
