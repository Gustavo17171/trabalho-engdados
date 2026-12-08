package br.ufs.engdados.dao.nosql;

import org.bson.Document;

public class TesteCamposMongo {
    public static void main(String[] args) {
        CamposMongo.validarCpf(new Document("cpf", 9_999_999_999_999L));
        CamposMongo.validarCpf(new Document("cpf", null));
        rejeita(() -> CamposMongo.validarCpf(new Document("cpf", 12)));
        rejeita(() -> CamposMongo.validarCpf(new Document("cpf", "12")));
        rejeita(() -> CamposMongo.validarCpf(new Document("cpf", 10_000_000_000_000L)));
        CamposMongo.validarDatas(new Document("data", "2024-02-29"), "data");
        CamposMongo.validarDatas(new Document("data", null), "data");
        rejeita(() -> CamposMongo.validarDatas(new Document("data", "2023-02-29"), "data"));
        rejeita(() -> CamposMongo.validarDatas(new Document("data", "2024-2-29"), "data"));
        System.out.println("CamposMongo: 9 verificações passaram.");
    }

    private static void rejeita(Runnable operacao) {
        try {
            operacao.run();
        } catch (IllegalArgumentException esperado) {
            return;
        }
        throw new AssertionError("Valor inválido aceito");
    }
}
