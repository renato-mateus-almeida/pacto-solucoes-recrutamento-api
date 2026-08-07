package br.com.pactosolucoes.recrutamento_api.dashboard;

import br.com.pactosolucoes.recrutamento_api.application.ApplicationStatus;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;
import java.util.List;

public record DashboardResponse(
        long totalApplications,
        long pending,
        @JsonProperty("inReview") long inReview,
        long approved,
        long rejected,
        List<ApplicationItem> applications) {

    public record ApplicationItem(
            Long id,
            VacancySummary vacancy,
            ApplicationStatus status,
            LocalDateTime appliedAt,
            String feedback) {

        public record VacancySummary(Long id, String title) {}
    }
}
