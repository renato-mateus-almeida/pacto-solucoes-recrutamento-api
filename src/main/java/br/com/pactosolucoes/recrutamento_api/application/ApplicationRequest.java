package br.com.pactosolucoes.recrutamento_api.application;

import jakarta.validation.constraints.NotNull;

public record ApplicationRequest(@NotNull Long vacancyId) {
}
