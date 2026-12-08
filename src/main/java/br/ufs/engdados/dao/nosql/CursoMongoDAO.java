package br.ufs.engdados.dao.nosql;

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

public class CursoMongoDAO {

    private final MongoClient client;
    private final MongoCollection<Document> cursos;
    private final MongoCollection<Document> vinculos;

    public CursoMongoDAO(MongoClient client, MongoDatabase db) {
        this.client = client;
        this.cursos = db.getCollection("cursos");
        this.vinculos = db.getCollection("vinculos");
    }

    public void inserir(Document curso) {
        if (curso == null || curso.get("idcurso") == null || curso.getString("nome") == null
                || curso.getString("turno") == null) {
            throw new IllegalArgumentException("Curso deve conter idcurso, nome e turno.");
        }
        cursos.insertOne(new Document(curso));
    }

    public Document buscarPorId(int idCurso) {
        return cursos.find(Filters.eq("idcurso", idCurso)).first();
    }

    public List<Document> listarTodos() {
        List<Document> lista = new ArrayList<>();
        cursos.find().sort(Sorts.ascending("idcurso")).into(lista);
        return lista;
    }

    public boolean atualizar(int idCurso, Document novosCampos) {
        if (novosCampos == null || novosCampos.isEmpty()) {
            return buscarPorId(idCurso) != null;
        }
        Document copia = new Document(novosCampos);
        copia.remove("_id");
        copia.remove("idcurso");
        if (copia.isEmpty()) {
            return buscarPorId(idCurso) != null;
        }
        UpdateResult res = cursos.updateOne(Filters.eq("idcurso", idCurso), Updates.combine(
                copia.entrySet().stream()
                        .map(e -> Updates.set(e.getKey(), e.getValue()))
                        .toList()
        ));
        return res.getMatchedCount() > 0;
    }

    public boolean deletar(int idCurso) {
        try (var sessao = client.startSession()) {
            return sessao.withTransaction(() -> {
                if (cursos.deleteOne(sessao, Filters.eq("idcurso", idCurso)).getDeletedCount() == 0) return false;
                vinculos.updateMany(sessao, Filters.eq("curso", idCurso), Updates.set("curso", null));
                return true;
            });
        }
    }
}
