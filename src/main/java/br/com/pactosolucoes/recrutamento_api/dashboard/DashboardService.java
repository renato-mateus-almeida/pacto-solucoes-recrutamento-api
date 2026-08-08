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
        UserEntity candidate = userRepository.findByEmail(candidateEmail)
                .orElseThrow(() -> new BusinessException("User not found", HttpStatus.NOT_FOUND));

        List<ApplicationEntity> applications = applicationRepository
                .findByCandidateIdOrderByAppliedAtDesc(candidate.getId());

        Map<ApplicationStatus, Long> countsByStatus = applications.stream()
                .collect(Collectors.groupingBy(ApplicationEntity::getStatus, Collectors.counting()));

        List<DashboardResponse.ApplicationItem> items = applications.stream()
                .map(this::toItem)
                .toList();

        return new DashboardResponse(
                applications.size(),
                countsByStatus.getOrDefault(ApplicationStatus.PENDING, 0L),
                countsByStatus.getOrDefault(ApplicationStatus.IN_REVIEW, 0L),
                countsByStatus.getOrDefault(ApplicationStatus.APPROVED, 0L),
                countsByStatus.getOrDefault(ApplicationStatus.REJECTED, 0L),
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
