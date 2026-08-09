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
        UserEntity candidate = findCandidateByEmail(candidateEmail);
        validateCandidateIsNotAdmin(candidate);

        VacancyEntity vacancy = findVacancyById(vacancyId);
        validateVacancyIsOpen(vacancy);
        validateNoDuplicateApplication(candidate.getId(), vacancyId);

        ApplicationEntity application = saveNewApplication(candidate, vacancy);
        publishApplicationCreatedEvent(application);
        return toResponse(application);
    }

    @Transactional(readOnly = true)
    public java.util.List<ApplicationResponse> listMyApplications(String candidateEmail) {
        UserEntity candidate = findCandidateByEmail(candidateEmail);
        return findApplicationsByCandidate(candidate.getId());
    }

    @Transactional
    public ApplicationResponse updateStatus(Long applicationId, ApplicationStatus newStatus) {
        ApplicationEntity application = findApplicationById(applicationId);
        validateTransition(application.getStatus(), newStatus);
        application.updateStatus(newStatus);
        applicationRepository.save(application);
        publishStatusChangedEvent(application);
        return toResponse(application);
    }

    @Transactional
    public void rejectPendingAndInReviewByVacancy(Long vacancyId) {
        List<ApplicationEntity> applications = findPendingAndInReviewApplications(vacancyId);
        rejectApplications(applications);
        publishStatusChangedEvents(applications);
    }

    @Transactional(readOnly = true)
    public List<ApplicationResponse> listByVacancy(Long vacancyId) {
        findVacancyById(vacancyId);
        return findApplicationsByVacancy(vacancyId);
    }

    private UserEntity findCandidateByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessException("User not found", HttpStatus.NOT_FOUND));
    }

    private void validateCandidateIsNotAdmin(UserEntity candidate) {
        if (candidate.getRole() == UserRole.ADMIN) {
            throw new BusinessException("ADMIN cannot apply to vacancies", HttpStatus.FORBIDDEN);
        }
    }

    private VacancyEntity findVacancyById(Long id) {
        return vacancyRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Vacancy not found", HttpStatus.NOT_FOUND));
    }

    private void validateVacancyIsOpen(VacancyEntity vacancy) {
        if (vacancy.getStatus() != VacancyStatus.OPEN) {
            throw new BusinessException("Vacancy is not open", HttpStatus.UNPROCESSABLE_CONTENT);
        }
    }

    private void validateNoDuplicateApplication(Long candidateId, Long vacancyId) {
        if (applicationRepository.existsByCandidateIdAndVacancyId(candidateId, vacancyId)) {
            throw new BusinessException("Already applied to this vacancy", HttpStatus.CONFLICT);
        }
    }

    private ApplicationEntity saveNewApplication(UserEntity candidate, VacancyEntity vacancy) {
        ApplicationEntity application = new ApplicationEntity(candidate, vacancy, ApplicationStatus.PENDING);
        return applicationRepository.save(application);
    }

    private void publishApplicationCreatedEvent(ApplicationEntity application) {
        eventPublisher.publishEvent(new ApplicationCreatedEvent(application));
    }

    private ApplicationEntity findApplicationById(Long id) {
        return applicationRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Application not found", HttpStatus.NOT_FOUND));
    }

    private void publishStatusChangedEvent(ApplicationEntity application) {
        eventPublisher.publishEvent(new ApplicationStatusChangedEvent(application));
    }

    private void publishStatusChangedEvents(List<ApplicationEntity> applications) {
        applications.forEach(this::publishStatusChangedEvent);
    }

    private List<ApplicationEntity> findPendingAndInReviewApplications(Long vacancyId) {
        List<ApplicationStatus> statuses = List.of(ApplicationStatus.PENDING, ApplicationStatus.IN_REVIEW);
        return applicationRepository.findByVacancyIdAndStatusIn(vacancyId, statuses);
    }

    private void rejectApplications(List<ApplicationEntity> applications) {
        applications.forEach(app -> app.updateStatus(ApplicationStatus.REJECTED));
        applicationRepository.saveAll(applications);
    }

    private List<ApplicationResponse> findApplicationsByCandidate(Long candidateId) {
        return applicationRepository.findByCandidateIdOrderByAppliedAtDesc(candidateId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private List<ApplicationResponse> findApplicationsByVacancy(Long vacancyId) {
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
