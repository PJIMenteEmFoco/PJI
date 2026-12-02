package br.edu.ifsp.mef.service;

import java.time.LocalDate;
import java.time.ZoneId;

public final class DatasAgendamento {
    private DatasAgendamento() {}
    public static LocalDate hoje() { return LocalDate.now(ZoneId.of("America/Sao_Paulo")); }
    public static void validar(LocalDate data) {
        if (data != null && data.isBefore(hoje())) {
            throw new IllegalArgumentException("A data não pode ser anterior a hoje.");
        }
    }
    public static void validarPeriodo(LocalDate inicio, LocalDate fim) {
        if (inicio == null) throw new IllegalArgumentException("Informe a data do evento.");
        validar(inicio);
        validar(fim);
        if (fim != null && fim.isBefore(inicio)) throw new IllegalArgumentException("A data final não pode ser anterior à inicial.");
    }
}
