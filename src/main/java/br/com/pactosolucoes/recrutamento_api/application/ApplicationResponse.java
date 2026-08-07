package br.com.pactosolucoes.recrutamento_api.application;

import java.time.LocalDateTime;

public record ApplicationResponse(
        Long id,
        VacancySummary vacancy,
        CandidateSummary candidate,
        ApplicationStatus status,
        LocalDateTime appliedAt) {

    public record VacancySummary(Long id, String title) {}

    public record CandidateSummary(Long id, String name) {}
}
