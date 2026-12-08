package br.ufs.engdados.dao.nosql;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import org.bson.Document;

final class CamposMongo {
    private CamposMongo() {}

    static void validarCpf(Document doc) {
        Object cpf = doc.get("cpf");
        if (cpf != null && (!(cpf instanceof Long valor)
                || valor < -9_999_999_999_999L || valor > 9_999_999_999_999L)) {
            throw new IllegalArgumentException("CPF deve ser um inteiro BSON long de até 13 dígitos.");
        }
    }

    static void validarDatas(Document doc, String... campos) {
        for (String campo : campos) {
            Object valor = doc.get(campo);
            if (valor == null) continue;
            if (valor instanceof String texto && texto.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
                try {
                    if (LocalDate.parse(texto).getYear() > 0) continue;
                } catch (DateTimeParseException ignored) {
                    // O nome do campo basta para corrigir o valor.
                }
            }
            throw new IllegalArgumentException("Data inválida em " + campo + " (use AAAA-MM-DD).");
        }
    }
}
