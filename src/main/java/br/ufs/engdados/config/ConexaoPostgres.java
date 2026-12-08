package br.ufs.engdados.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

public class ConexaoPostgres {

    private static final String ARQUIVO_CONFIG = "config.properties";

    public static Connection getConnection() throws SQLException {
        Properties props = carregarConfiguracoes();
        String url = props.getProperty("pg.url");
        String user = props.getProperty("pg.user");
        String password = props.getProperty("pg.password");

        if (url == null || url.isBlank() || user == null || password == null) {
            throw new IllegalStateException(
                "Chaves pg.url, pg.user ou pg.password ausentes em " + ARQUIVO_CONFIG
            );
        }

        return DriverManager.getConnection(url.trim(), user.trim(), password);
    }

    static Properties carregarConfiguracoes() {
        Path caminho = Path.of(ARQUIVO_CONFIG);
        if (!Files.exists(caminho)) {
            throw new IllegalStateException(
                "Arquivo " + ARQUIVO_CONFIG + " nao encontrado na raiz do projeto. "
                + "Copie config.properties.example para config.properties e preencha as credenciais."
            );
        }

        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(caminho)) {
            props.load(in);
        } catch (IOException e) {
            throw new IllegalStateException("Erro ao ler " + ARQUIVO_CONFIG, e);
        }
        return props;
    }
}
