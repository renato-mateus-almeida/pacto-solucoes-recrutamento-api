package br.com.pactosolucoes.recrutamento_api.dashboard;

import br.com.pactosolucoes.recrutamento_api.application.ApplicationEntity;
import br.com.pactosolucoes.recrutamento_api.application.ApplicationRepository;
import br.com.pactosolucoes.recrutamento_api.application.ApplicationStatus;
import br.com.pactosolucoes.recrutamento_api.evaluation.EvaluationService;
import br.com.pactosolucoes.recrutamento_api.shared.exception.BusinessException;
import br.com.pactosolucoes.recrutamento_api.user.UserEntity;
import br.com.pactosolucoes.recrutamento_api.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class DashboardService {

    private final ApplicationRepository applicationRepository;
    private final UserRepository userRepository;
    private final EvaluationService evaluationService;

    public DashboardService(ApplicationRepository applicationRepository,
                            UserRepository userRepository,
                            EvaluationService evaluationService) {
        this.applicationRepository = applicationRepository;
        this.userRepository = userRepository;
        this.evaluationService = evaluationService;
    }

    @Transactional(readOnly = true)
    public DashboardResponse getDashboard(String candidateEmail) {
        UserEntity candidate = findCandidateByEmail(candidateEmail);
        List<ApplicationEntity> applications = findApplicationsByCandidate(candidate.getId());
        Map<ApplicationStatus, Long> countsByStatus = countByStatus(applications);
        List<DashboardResponse.ApplicationItem> items = buildItems(applications);
        return buildResponse(applications.size(), countsByStatus, items);
    }

    private UserEntity findCandidateByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessException("User not found", HttpStatus.NOT_FOUND));
    }

    private List<ApplicationEntity> findApplicationsByCandidate(Long candidateId) {
        return applicationRepository.findByCandidateIdOrderByAppliedAtDesc(candidateId);
    }

    private Map<ApplicationStatus, Long> countByStatus(List<ApplicationEntity> applications) {
        return applications.stream()
                .collect(Collectors.groupingBy(ApplicationEntity::getStatus, Collectors.counting()));
    }

    private List<DashboardResponse.ApplicationItem> buildItems(List<ApplicationEntity> applications) {
        return applications.stream()
                .map(this::toItem)
                .toList();
    }

    private DashboardResponse buildResponse(long total, Map<ApplicationStatus, Long> counts,
                                            List<DashboardResponse.ApplicationItem> items) {
        return new DashboardResponse(
                total,
                counts.getOrDefault(ApplicationStatus.PENDING, 0L),
                counts.getOrDefault(ApplicationStatus.IN_REVIEW, 0L),
                counts.getOrDefault(ApplicationStatus.APPROVED, 0L),
                counts.getOrDefault(ApplicationStatus.REJECTED, 0L),
                items
        );
    }

    private DashboardResponse.ApplicationItem toItem(ApplicationEntity entity) {
        return new DashboardResponse.ApplicationItem(
                entity.getId(),
                new DashboardResponse.ApplicationItem.VacancySummary(
                        entity.getVacancy().getId(),
                        entity.getVacancy().getTitle()),
                entity.getStatus(),
                entity.getAppliedAt(),
                evaluationService.getFeedbackByApplicationId(entity.getId())
        );
    }
}
