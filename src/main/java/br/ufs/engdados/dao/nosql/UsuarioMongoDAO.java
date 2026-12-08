package br.ufs.engdados.dao.nosql;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.Projections;
import com.mongodb.client.model.Updates;
import com.mongodb.client.result.UpdateResult;
import org.bson.Document;

import java.util.ArrayList;
import java.util.List;

public class UsuarioMongoDAO {

    private final MongoClient client;
    private final MongoCollection<Document> usuarios;
    private final MongoCollection<Document> estudantes;
    private final MongoCollection<Document> professores;

    public UsuarioMongoDAO(MongoClient client, MongoDatabase db) {
        this.client = client;
        this.usuarios = db.getCollection("usuarios");
        this.estudantes = db.getCollection("estudantes");
        this.professores = db.getCollection("professores");
    }

    public void inserir(Document usuario) {
        if (usuario == null || usuario.get("cpf") == null || usuario.getString("nome") == null) {
            throw new IllegalArgumentException("Usuario deve conter cpf e nome.");
        }
        CamposMongo.validarCpf(usuario);
        CamposMongo.validarDatas(usuario, "data_nascimento");
        usuarios.insertOne(new Document(usuario));
    }

    public Document buscarPorCpf(long cpf) {
        return usuarios.find(Filters.eq("cpf", cpf)).projection(Projections.exclude("senha")).first();
    }

    public List<Document> listarTodos() {
        List<Document> lista = new ArrayList<>();
        usuarios.find().projection(Projections.exclude("senha")).sort(Sorts.ascending("cpf")).into(lista);
        return lista;
    }

    public boolean atualizar(long cpf, Document novosCampos) {
        if (novosCampos == null || novosCampos.isEmpty()) {
            return buscarPorCpf(cpf) != null;
        }
        Document copia = new Document(novosCampos);
        copia.remove("_id");
        copia.remove("cpf");
        CamposMongo.validarDatas(copia, "data_nascimento");
        if (copia.isEmpty()) {
            return buscarPorCpf(cpf) != null;
        }
        UpdateResult res = usuarios.updateOne(Filters.eq("cpf", cpf), Updates.combine(
                copia.entrySet().stream()
                        .map(e -> Updates.set(e.getKey(), e.getValue()))
                        .toList()
        ));
        return res.getMatchedCount() > 0;
    }

    public boolean deletar(long cpf) {
        var filtro = Filters.eq("cpf", cpf);
        try (var sessao = client.startSession()) {
            return sessao.withTransaction(() -> {
                if (usuarios.deleteOne(sessao, filtro).getDeletedCount() == 0) return false;
                estudantes.updateMany(sessao, filtro, Updates.set("cpf", null));
                professores.updateMany(sessao, filtro, Updates.set("cpf", null));
                return true;
            });
        }
    }
}
