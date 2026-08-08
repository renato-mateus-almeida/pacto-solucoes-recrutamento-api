package br.com.pactosolucoes.recrutamento_api.notification;

import java.time.LocalDateTime;

public record NotificationResponse(
        Long id,
        String message,
        boolean read,
        LocalDateTime createdAt
) {}
