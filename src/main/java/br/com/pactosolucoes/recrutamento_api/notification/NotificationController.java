package br.com.pactosolucoes.recrutamento_api.notification;

import br.com.pactosolucoes.recrutamento_api.shared.exception.BusinessException;
import br.com.pactosolucoes.recrutamento_api.user.UserEntity;
import br.com.pactosolucoes.recrutamento_api.user.UserRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final SseService sseService;

    public NotificationController(NotificationRepository notificationRepository,
                                  UserRepository userRepository,
                                  SseService sseService) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.sseService = sseService;
    }

    @GetMapping
    public List<NotificationResponse> listAll(Authentication auth) {
        return findNotificationsByRecipient(getCurrentUser(auth).getId());
    }

    @GetMapping("/stream")
    public SseEmitter stream(Authentication auth) {
        UserEntity user = getCurrentUser(auth);
        return sseService.subscribe(user.getId());
    }

    @GetMapping("/unread-count")
    public UnreadCountResponse unreadCount(Authentication auth) {
        UserEntity user = getCurrentUser(auth);
        long count = notificationRepository.countByRecipientIdAndReadFalse(user.getId());
        return new UnreadCountResponse(count);
    }

    @PatchMapping("/{id}/read")
    public NotificationResponse markAsRead(@PathVariable Long id, Authentication auth) {
        UserEntity user = getCurrentUser(auth);
        NotificationEntity notification = findNotificationById(id);
        validateNotificationOwnership(notification, user.getId());
        notification.markAsRead();
        notificationRepository.save(notification);
        return toResponse(notification);
    }

    private UserEntity getCurrentUser(Authentication auth) {
        Jwt jwt = (Jwt) auth.getPrincipal();
        String email = jwt.getSubject();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessException("User not found", HttpStatus.NOT_FOUND));
    }

    private List<NotificationResponse> findNotificationsByRecipient(Long recipientId) {
        return notificationRepository.findByRecipientIdOrderByCreatedAtDesc(recipientId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private NotificationEntity findNotificationById(Long id) {
        return notificationRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Notification not found", HttpStatus.NOT_FOUND));
    }

    private void validateNotificationOwnership(NotificationEntity notification, Long userId) {
        if (!notification.getRecipient().getId().equals(userId)) {
            throw new BusinessException("Forbidden", HttpStatus.FORBIDDEN);
        }
    }

    private NotificationResponse toResponse(NotificationEntity entity) {
        return new NotificationResponse(
                entity.getId(),
                entity.getMessage(),
                entity.isRead(),
                entity.getCreatedAt()
        );
    }

    public record UnreadCountResponse(long count) {}
}
