package br.com.pactosolucoes.recrutamento_api.evaluation;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record EvaluationRequest(
        @NotNull @Min(1) @Max(5) Integer score,
        String feedback) {
}
