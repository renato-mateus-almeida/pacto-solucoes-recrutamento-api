package br.com.pactosolucoes.recrutamento_api.application;

import br.com.pactosolucoes.recrutamento_api.shared.exception.BusinessException;
import br.com.pactosolucoes.recrutamento_api.user.UserEntity;
import br.com.pactosolucoes.recrutamento_api.user.UserRepository;
import br.com.pactosolucoes.recrutamento_api.user.UserRole;
import br.com.pactosolucoes.recrutamento_api.vacancy.VacancyEntity;
import br.com.pactosolucoes.recrutamento_api.vacancy.VacancyRepository;
import br.com.pactosolucoes.recrutamento_api.vacancy.VacancyStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ApplicationService {

    private final ApplicationRepository applicationRepository;
    private final UserRepository userRepository;
    private final VacancyRepository vacancyRepository;
    private final ApplicationEventPublisher eventPublisher;

    public ApplicationService(ApplicationRepository applicationRepository,
                              UserRepository userRepository,
                              VacancyRepository vacancyRepository,
                              ApplicationEventPublisher eventPublisher) {
        this.applicationRepository = applicationRepository;
        this.userRepository = userRepository;
        this.vacancyRepository = vacancyRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public ApplicationResponse apply(Long vacancyId, String candidateEmail) {
        UserEntity candidate = userRepository.findByEmail(candidateEmail)
                .orElseThrow(() -> new BusinessException("User not found", HttpStatus.NOT_FOUND));

        if (candidate.getRole() == UserRole.ADMIN) {
            throw new BusinessException("ADMIN cannot apply to vacancies", HttpStatus.FORBIDDEN);
        }

        VacancyEntity vacancy = vacancyRepository.findById(vacancyId)
                .orElseThrow(() -> new BusinessException("Vacancy not found", HttpStatus.NOT_FOUND));

        if (vacancy.getStatus() != VacancyStatus.OPEN) {
            throw new BusinessException("Vacancy is not open", HttpStatus.UNPROCESSABLE_CONTENT);
        }

        if (applicationRepository.existsByCandidateIdAndVacancyId(candidate.getId(), vacancyId)) {
            throw new BusinessException("Already applied to this vacancy", HttpStatus.CONFLICT);
        }

        ApplicationEntity application = new ApplicationEntity(candidate, vacancy, ApplicationStatus.PENDING);
        applicationRepository.save(application);

        eventPublisher.publishEvent(new ApplicationCreatedEvent(application));

        return toResponse(application);
    }

    @Transactional(readOnly = true)
    public java.util.List<ApplicationResponse> listMyApplications(String candidateEmail) {
        UserEntity candidate = userRepository.findByEmail(candidateEmail)
                .orElseThrow(() -> new BusinessException("User not found", HttpStatus.NOT_FOUND));

        return applicationRepository.findByCandidateIdOrderByAppliedAtDesc(candidate.getId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public ApplicationResponse updateStatus(Long applicationId, ApplicationStatus newStatus) {
        ApplicationEntity application = applicationRepository.findById(applicationId)
                .orElseThrow(() -> new BusinessException("Application not found", HttpStatus.NOT_FOUND));

        validateTransition(application.getStatus(), newStatus);

        application.updateStatus(newStatus);
        applicationRepository.save(application);

        eventPublisher.publishEvent(new ApplicationStatusChangedEvent(application));

        return toResponse(application);
    }

    @Transactional
    public void rejectPendingAndInReviewByVacancy(Long vacancyId) {
        List<ApplicationStatus> statusesToReject = List.of(ApplicationStatus.PENDING, ApplicationStatus.IN_REVIEW);
        List<ApplicationEntity> applications = applicationRepository
                .findByVacancyIdAndStatusIn(vacancyId, statusesToReject);

        applications.forEach(app -> app.updateStatus(ApplicationStatus.REJECTED));
        applicationRepository.saveAll(applications);

        applications.forEach(app -> eventPublisher.publishEvent(new ApplicationStatusChangedEvent(app)));
    }

    @Transactional(readOnly = true)
    public List<ApplicationResponse> listByVacancy(Long vacancyId) {
        if (!vacancyRepository.existsById(vacancyId)) {
            throw new BusinessException("Vacancy not found", HttpStatus.NOT_FOUND);
        }

        return applicationRepository.findByVacancyIdOrderByAppliedAtDesc(vacancyId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private void validateTransition(ApplicationStatus current, ApplicationStatus target) {
        boolean valid = switch (current) {
            case PENDING -> target == ApplicationStatus.IN_REVIEW;
            case IN_REVIEW -> target == ApplicationStatus.APPROVED || target == ApplicationStatus.REJECTED;
            case APPROVED, REJECTED -> false;
        };

        if (!valid) {
            throw new BusinessException("Invalid status transition", HttpStatus.UNPROCESSABLE_CONTENT);
        }
    }

    private ApplicationResponse toResponse(ApplicationEntity entity) {
        return new ApplicationResponse(
                entity.getId(),
                new ApplicationResponse.VacancySummary(entity.getVacancy().getId(), entity.getVacancy().getTitle()),
                new ApplicationResponse.CandidateSummary(entity.getCandidate().getId(), entity.getCandidate().getName()),
                entity.getStatus(),
                entity.getAppliedAt());
    }
}
