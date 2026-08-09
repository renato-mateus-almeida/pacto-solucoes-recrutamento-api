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
        notifyCandidateApplicationCreated(application);
        notifyAdminApplicationCreated(application);
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onApplicationStatusChanged(ApplicationStatusChangedEvent event) {
        ApplicationEntity application = event.application();
        String message = buildStatusChangeMessage(application);
        if (message == null) {
            return;
        }
        UserEntity candidate = application.getCandidate();
        NotificationEntity notification = createAndSaveNotification(candidate, message);
        sendNotification(candidate.getId(), notification);
    }

    private void notifyCandidateApplicationCreated(ApplicationEntity application) {
        UserEntity candidate = application.getCandidate();
        String vacancyTitle = application.getVacancy().getTitle();
        NotificationEntity notification = createAndSaveNotification(
                candidate, "Voce se candidatou a vaga: " + vacancyTitle);
        sendNotification(candidate.getId(), notification);
    }

    private void notifyAdminApplicationCreated(ApplicationEntity application) {
        UserEntity admin = application.getVacancy().getCreatedBy();
        String candidateName = application.getCandidate().getName();
        String vacancyTitle = application.getVacancy().getTitle();
        NotificationEntity notification = createAndSaveNotification(
                admin, candidateName + " se candidatou a vaga: " + vacancyTitle);
        sendNotification(admin.getId(), notification);
    }

    private String buildStatusChangeMessage(ApplicationEntity application) {
        ApplicationStatus newStatus = application.getStatus();
        String messageTemplate = STATUS_MESSAGES.get(newStatus);
        if (messageTemplate == null) {
            return null;
        }
        String vacancyTitle = application.getVacancy().getTitle();
        return String.format(messageTemplate, vacancyTitle);
    }

    private NotificationEntity createAndSaveNotification(UserEntity recipient, String message) {
        NotificationEntity notification = new NotificationEntity(recipient, message);
        return notificationRepository.save(notification);
    }

    private void sendNotification(Long userId, NotificationEntity notification) {
        sseService.send(userId, toResponse(notification));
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
