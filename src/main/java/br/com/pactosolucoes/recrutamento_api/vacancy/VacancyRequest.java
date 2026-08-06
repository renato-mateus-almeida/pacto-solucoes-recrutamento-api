package br.com.pactosolucoes.recrutamento_api.vacancy;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record VacancyRequest(
        @NotBlank String title,
        String description,
        List<String> requirements,
        @NotNull VacancyStatus status) {
}
