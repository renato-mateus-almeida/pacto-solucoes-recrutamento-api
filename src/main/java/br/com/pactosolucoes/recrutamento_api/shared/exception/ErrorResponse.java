package br.com.pactosolucoes.recrutamento_api.shared.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/**
 * Resposta padronizada para erros da API.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(
        String error,
        List<String> fields) {
}
