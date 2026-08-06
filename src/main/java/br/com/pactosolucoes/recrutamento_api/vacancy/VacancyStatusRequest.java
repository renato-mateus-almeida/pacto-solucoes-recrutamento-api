package br.com.pactosolucoes.recrutamento_api.vacancy;

import jakarta.validation.constraints.NotNull;

public record VacancyStatusRequest(
        @NotNull VacancyStatus status) {
}
