package br.com.pactosolucoes.recrutamento_api.evaluation;

import br.com.pactosolucoes.recrutamento_api.application.ApplicationEntity;
import br.com.pactosolucoes.recrutamento_api.application.ApplicationRepository;
import br.com.pactosolucoes.recrutamento_api.application.ApplicationStatus;
import br.com.pactosolucoes.recrutamento_api.shared.exception.BusinessException;
import br.com.pactosolucoes.recrutamento_api.user.UserEntity;
import br.com.pactosolucoes.recrutamento_api.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EvaluationService {

    private final EvaluationRepository evaluationRepository;
    private final ApplicationRepository applicationRepository;
    private final UserRepository userRepository;

    public EvaluationService(EvaluationRepository evaluationRepository,
                             ApplicationRepository applicationRepository,
                             UserRepository userRepository) {
        this.evaluationRepository = evaluationRepository;
        this.applicationRepository = applicationRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public EvaluationResponse create(Long applicationId, EvaluationRequest request, String evaluatorEmail) {
        ApplicationEntity application = findApplicationInReview(applicationId);
        validateNoDuplicateEvaluation(applicationId);
        UserEntity evaluator = findEvaluatorByEmail(evaluatorEmail);
        EvaluationEntity evaluation = saveEvaluation(application, evaluator, request.feedback());
        return toResponse(evaluation);
    }

    @Transactional(readOnly = true)
    public EvaluationResponse getByApplicationId(Long applicationId) {
        return toResponse(findEvaluationByApplicationId(applicationId));
    }

    public String getFeedbackByApplicationId(Long applicationId) {
        return evaluationRepository.findByApplicationId(applicationId)
                .map(EvaluationEntity::getFeedback)
                .orElse(null);
    }

    private ApplicationEntity findApplicationInReview(Long id) {
        ApplicationEntity application = applicationRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Application not found", HttpStatus.NOT_FOUND));

        if (application.getStatus() != ApplicationStatus.IN_REVIEW) {
            throw new BusinessException("Application is not in review", HttpStatus.UNPROCESSABLE_CONTENT);
        }

        return application;
    }

    private void validateNoDuplicateEvaluation(Long applicationId) {
        if (evaluationRepository.existsByApplicationId(applicationId)) {
            throw new BusinessException("Application already evaluated", HttpStatus.CONFLICT);
        }
    }

    private UserEntity findEvaluatorByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessException("User not found", HttpStatus.NOT_FOUND));
    }

    private EvaluationEntity saveEvaluation(ApplicationEntity application, UserEntity evaluator, String feedback) {
        EvaluationEntity evaluation = new EvaluationEntity(application, evaluator, feedback);
        return evaluationRepository.save(evaluation);
    }

    private EvaluationEntity findEvaluationByApplicationId(Long applicationId) {
        return evaluationRepository.findByApplicationId(applicationId)
                .orElseThrow(() -> new BusinessException("Evaluation not found", HttpStatus.NOT_FOUND));
    }

    private EvaluationResponse toResponse(EvaluationEntity entity) {
        return new EvaluationResponse(
                entity.getId(),
                entity.getFeedback(),
                new EvaluationResponse.EvaluatorSummary(
                        entity.getEvaluator().getId(),
                        entity.getEvaluator().getName()),
                entity.getCreatedAt());
    }
}
