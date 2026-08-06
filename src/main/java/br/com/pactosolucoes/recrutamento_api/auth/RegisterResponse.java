package br.com.pactosolucoes.recrutamento_api.auth;

import br.com.pactosolucoes.recrutamento_api.user.UserEntity;
import br.com.pactosolucoes.recrutamento_api.user.UserRole;

public record RegisterResponse(
        Long id,
        String email,
        String name,
        UserRole role) {

    public static RegisterResponse from(UserEntity user) {
        return new RegisterResponse(user.getId(), user.getEmail(), user.getName(), user.getRole());
    }
}
