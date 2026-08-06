package br.com.pactosolucoes.recrutamento_api.auth;

public record TokenResponse(
        String token,
        String name,
        String role) {
}
