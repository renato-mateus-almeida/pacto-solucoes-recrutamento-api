package br.com.pactosolucoes.recrutamento_api.notification;

import br.com.pactosolucoes.recrutamento_api.application.ApplicationCreatedEvent;
import br.com.pactosolucoes.recrutamento_api.application.ApplicationEntity;
import br.com.pactosolucoes.recrutamento_api.application.ApplicationStatus;
import br.com.pactosolucoes.recrutamento_api.application.ApplicationStatusChangedEvent;
import br.com.pactosolucoes.recrutamento_api.user.UserEntity;
import java.util.Map;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class NotificationListener {

    private static final Map<ApplicationStatus, String> STATUS_MESSAGES = Map.of(
            ApplicationStatus.IN_REVIEW, "Sua candidatura para a vaga: %s entrou em revisao",
            ApplicationStatus.APPROVED, "Sua candidatura para a vaga: %s foi aprovada",
            ApplicationStatus.REJECTED, "Sua candidatura para a vaga: %s foi reprovada"
    );

    private final NotificationRepository notificationRepository;
    private final SseService sseService;

    public NotificationListener(NotificationRepository notificationRepository,
                                SseService sseService) {
        this.notificationRepository = notificationRepository;
        this.sseService = sseService;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onApplicationCreated(ApplicationCreatedEvent event) {
        ApplicationEntity application = event.application();
        UserEntity candidate = application.getCandidate();
        UserEntity admin = application.getVacancy().getCreatedBy();

        String vacancyTitle = application.getVacancy().getTitle();
        String candidateName = candidate.getName();

        NotificationEntity candidateNotification = new NotificationEntity(
                candidate,
                "Voce se candidatou a vaga: " + vacancyTitle
        );

        NotificationEntity adminNotification = new NotificationEntity(
                admin,
                candidateName + " se candidatou a vaga: " + vacancyTitle
        );

        notificationRepository.save(candidateNotification);
        notificationRepository.save(adminNotification);

        NotificationResponse candidateResponse = toResponse(candidateNotification);
        NotificationResponse adminResponse = toResponse(adminNotification);

        sseService.send(candidate.getId(), candidateResponse);
        sseService.send(admin.getId(), adminResponse);
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onApplicationStatusChanged(ApplicationStatusChangedEvent event) {
        ApplicationEntity application = event.application();
        UserEntity candidate = application.getCandidate();
        ApplicationStatus newStatus = application.getStatus();

        String vacancyTitle = application.getVacancy().getTitle();
        String messageTemplate = STATUS_MESSAGES.get(newStatus);

        if (messageTemplate == null) {
            return;
        }

        String message = String.format(messageTemplate, vacancyTitle);

        NotificationEntity notification = new NotificationEntity(candidate, message);
        notificationRepository.save(notification);

        sseService.send(candidate.getId(), toResponse(notification));
    }

    private NotificationResponse toResponse(NotificationEntity entity) {
        return new NotificationResponse(
                entity.getId(),
                entity.getMessage(),
                entity.isRead(),
                entity.getCreatedAt()
        );
    }
}
