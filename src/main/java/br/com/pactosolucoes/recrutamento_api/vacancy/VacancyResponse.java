package br.com.pactosolucoes.recrutamento_api.vacancy;

import java.time.LocalDateTime;
import java.util.List;

public record VacancyResponse(
        Long id,
        String title,
        String description,
        List<RequirementResponse> requirements,
        VacancyStatus status,
        CreatedByResponse createdBy,
        LocalDateTime createdAt) {

    public record RequirementResponse(Long id, String description) {}

    public record CreatedByResponse(Long id, String name) {}
}
