package br.ufs.engdados.dao.nosql;

import com.mongodb.client.ClientSession;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.Updates;
import com.mongodb.client.result.DeleteResult;
import com.mongodb.client.result.UpdateResult;
import org.bson.Document;

import java.util.ArrayList;
import java.util.List;

public class VinculoMongoDAO {

    private final MongoClient client;
    private final MongoCollection<Document> vinculos;
    private final MongoCollection<Document> estudantes;
    private final MongoCollection<Document> cursos;

    public VinculoMongoDAO(MongoClient client, MongoDatabase db) {
        this.client = client;
        this.vinculos = db.getCollection("vinculos");
        this.estudantes = db.getCollection("estudantes");
        this.cursos = db.getCollection("cursos");
    }

    public void inserir(Document vinculo) {
        if (vinculo == null || vinculo.get("idvinculo") == null) {
            throw new IllegalArgumentException("Vinculo deve conter idvinculo.");
        }

        Document doc = new Document(vinculo);
        normalizarCurso(doc);

        CamposMongo.validarDatas(doc, "data_entrada", "data_saida");
        try (var sessao = client.startSession()) {
            sessao.withTransaction(() -> {
                validarReferencias(sessao, doc);
                vinculos.insertOne(sessao, doc);
                return null;
            });
        }
    }

    public Document buscarPorId(int idVinculo) {
        return vinculos.find(Filters.eq("idvinculo", idVinculo)).first();
    }

    public List<Document> listarTodos() {
        List<Document> lista = new ArrayList<>();
        vinculos.find().sort(Sorts.ascending("idvinculo")).into(lista);
        return lista;
    }

    public boolean atualizar(int idVinculo, Document novosCampos) {
        if (novosCampos == null || novosCampos.isEmpty()) {
            return buscarPorId(idVinculo) != null;
        }
        Document copia = new Document(novosCampos);
        copia.remove("_id");
        copia.remove("idvinculo");
        normalizarCurso(copia);

        CamposMongo.validarDatas(copia, "data_entrada", "data_saida");

        if (copia.isEmpty()) {
            return buscarPorId(idVinculo) != null;
        }

        try (var sessao = client.startSession()) {
            return sessao.withTransaction(() -> {
                validarReferencias(sessao, copia);
                UpdateResult res = vinculos.updateOne(sessao, Filters.eq("idvinculo", idVinculo),
                        Updates.combine(copia.entrySet().stream()
                                .map(e -> Updates.set(e.getKey(), e.getValue())).toList()));
                return res.getMatchedCount() > 0;
            });
        }
    }

    private void normalizarCurso(Document documento) {
        if (documento.containsKey("cod_curso")) {
            Object alias = documento.remove("cod_curso");
            if (!documento.containsKey("curso")) documento.put("curso", alias);
        }
    }

    private void validarReferencias(ClientSession sessao, Document documento) {
        Object curso = documento.get("curso");
        if (curso != null) {
            if (!(curso instanceof Integer)) throw new IllegalArgumentException("ID de curso inválido.");
            ReferenciaMongo.exigir(sessao, cursos, Filters.eq("idcurso", curso), "curso");
        }
        Object matricula = documento.get("mat_estudante");
        if (matricula != null) {
            if (!(matricula instanceof String)) throw new IllegalArgumentException("Matrícula inválida.");
            ReferenciaMongo.exigir(sessao, estudantes, Filters.eq("mat_estudante", matricula), "mat_estudante");
        }
    }

    public boolean deletar(int idVinculo) {
        DeleteResult res = vinculos.deleteOne(Filters.eq("idvinculo", idVinculo));
        return res.getDeletedCount() > 0;
    }
}
