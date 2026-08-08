package br.com.pactosolucoes.recrutamento_api.evaluation;

import java.time.LocalDateTime;

public record EvaluationResponse(
        Long id,
        int score,
        String feedback,
        EvaluatorSummary evaluator,
        LocalDateTime createdAt) {

    public record EvaluatorSummary(Long id, String name) {}
}
