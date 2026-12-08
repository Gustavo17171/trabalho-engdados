package br.ufs.engdados.config;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;

import java.util.Properties;

public class ConexaoMongo {

    public static MongoClient criarClient() {
        Properties props = ConexaoPostgres.carregarConfiguracoes();
        String uri = props.getProperty("mongo.uri");

        if (uri == null || uri.isBlank()) {
            throw new IllegalStateException("Chave mongo.uri ausente em config.properties");
        }

        return MongoClients.create(uri.trim());
    }

    public static MongoDatabase getDatabase(MongoClient client) {
        Properties props = ConexaoPostgres.carregarConfiguracoes();
        String dbName = props.getProperty("mongo.db");

        if (dbName == null || dbName.isBlank()) {
            throw new IllegalStateException("Chave mongo.db ausente em config.properties");
        }

        return client.getDatabase(dbName.trim());
    }
}
