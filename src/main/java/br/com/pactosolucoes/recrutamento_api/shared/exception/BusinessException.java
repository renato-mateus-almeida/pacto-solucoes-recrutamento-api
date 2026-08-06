package br.com.pactosolucoes.recrutamento_api.shared.exception;

import org.springframework.http.HttpStatus;

/**
 * Excecao de regra de negocio.
 * Lancada pelos services e capturada pelo GlobalExceptionHandler.
 */
public class BusinessException extends RuntimeException {

    private final HttpStatus status;

    public BusinessException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
