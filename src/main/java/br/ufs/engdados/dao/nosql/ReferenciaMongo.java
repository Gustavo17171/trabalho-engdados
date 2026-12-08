package br.ufs.engdados.dao.nosql;

import com.mongodb.client.ClientSession;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Updates;
import org.bson.Document;
import org.bson.conversions.Bson;

final class ReferenciaMongo {
    private static final String MARCADOR = "_ufs_fk_lock";

    private ReferenciaMongo() {}

    static void exigir(ClientSession sessao, MongoCollection<Document> colecao, Bson filtro, String campo) {
        // A escrita dentro da transação faz uma exclusão concorrente do pai conflitar.
        // O marcador é retirado antes do commit e não faz parte do esquema publicado.
        if (colecao.updateOne(sessao, filtro, Updates.set(MARCADOR, true)).getMatchedCount() == 0) {
            throw new IllegalArgumentException("Referência inexistente em " + campo + ".");
        }
        colecao.updateOne(sessao, filtro, Updates.unset(MARCADOR));
    }
}
