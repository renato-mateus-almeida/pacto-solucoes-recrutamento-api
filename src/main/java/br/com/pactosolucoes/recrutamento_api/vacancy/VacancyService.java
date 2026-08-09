package br.com.pactosolucoes.recrutamento_api.vacancy;

import br.com.pactosolucoes.recrutamento_api.application.ApplicationRepository;
import br.com.pactosolucoes.recrutamento_api.application.ApplicationService;
import br.com.pactosolucoes.recrutamento_api.shared.exception.BusinessException;
import br.com.pactosolucoes.recrutamento_api.user.UserEntity;
import br.com.pactosolucoes.recrutamento_api.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class VacancyService {

    private final VacancyRepository vacancyRepository;
    private final UserRepository userRepository;
    private final ApplicationRepository applicationRepository;
    private final ApplicationService applicationService;

    public VacancyService(VacancyRepository vacancyRepository,
                          UserRepository userRepository,
                          ApplicationRepository applicationRepository,
                          ApplicationService applicationService) {
        this.vacancyRepository = vacancyRepository;
        this.userRepository = userRepository;
        this.applicationRepository = applicationRepository;
        this.applicationService = applicationService;
    }

    @Transactional
    public VacancyResponse create(VacancyRequest request, String creatorEmail) {
        UserEntity creator = findCreatorByEmail(creatorEmail);
        VacancyEntity vacancy = saveVacancy(request, creator);
        return toResponse(vacancy);
    }

    @Transactional(readOnly = true)
    public List<VacancyResponse> list(VacancyStatus status, String search) {
        List<VacancyEntity> vacancies = findVacanciesByFilters(status, search);
        if (status == null) {
            sortVacanciesByStatus(vacancies);
        }
        return vacancies.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public VacancyResponse getById(Long id) {
        return toResponse(findVacancyById(id));
    }

    @Transactional
    public VacancyResponse update(Long id, VacancyRequest request) {
        VacancyEntity vacancy = findVacancyById(id);
        updateVacancy(request, vacancy);
        vacancy.clearRequirements();
        addRequirements(vacancy, request.requirements());
        vacancyRepository.save(vacancy);
        return toResponse(vacancy);
    }

    @Transactional
    public VacancyResponse updateStatus(Long id, VacancyStatusRequest request) {
        VacancyEntity vacancy = findVacancyById(id);
        vacancy.updateStatus(request.status());
        vacancyRepository.save(vacancy);

        rejectApplicationsIfClosed(id, request.status());
        return toResponse(vacancy);
    }

    @Transactional
    public void delete(Long id) {
        validateVacancyExists(id);
        validateNoApplications(id);
        vacancyRepository.deleteById(id);
    }

    private UserEntity findCreatorByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessException("User not found", HttpStatus.NOT_FOUND));
    }

    private VacancyEntity saveVacancy(VacancyRequest request, UserEntity creator) {
        VacancyEntity vacancy = new VacancyEntity(
                request.title(), request.description(), request.status(), creator);
        addRequirements(vacancy, request.requirements());
        return vacancyRepository.save(vacancy);
    }

    private void updateVacancy(VacancyRequest request, VacancyEntity vacancy) {
        vacancy.update(request.title(), request.description(), request.status());
    }

    private void addRequirements(VacancyEntity vacancy, List<String> requirements) {
        if (requirements != null) {
            requirements.stream()
                    .map(RequirementEntity::new)
                    .forEach(vacancy::addRequirement);
        }
    }

    private VacancyEntity findVacancyById(Long id) {
        return vacancyRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Vacancy not found", HttpStatus.NOT_FOUND));
    }

    private List<VacancyEntity> findVacanciesByFilters(VacancyStatus status, String search) {
        if (status != null && search != null) {
            return vacancyRepository.searchByStatusAndKeyword(status, search);
        }
        if (status != null) {
            return vacancyRepository.findByStatus(status);
        }
        if (search != null) {
            return vacancyRepository.searchByKeyword(search);
        }
        return vacancyRepository.findAll();
    }

    private void sortVacanciesByStatus(List<VacancyEntity> vacancies) {
        vacancies.sort(java.util.Comparator.comparingInt(v -> switch (v.getStatus()) {
            case OPEN -> 0;
            case DRAFT -> 1;
            case CLOSED -> 2;
        }));
    }

    private void rejectApplicationsIfClosed(Long vacancyId, VacancyStatus newStatus) {
        if (newStatus == VacancyStatus.CLOSED) {
            applicationService.rejectPendingAndInReviewByVacancy(vacancyId);
        }
    }

    private void validateVacancyExists(Long id) {
        if (!vacancyRepository.existsById(id)) {
            throw new BusinessException("Vacancy not found", HttpStatus.NOT_FOUND);
        }
    }

    private void validateNoApplications(Long vacancyId) {
        long count = applicationRepository.countByVacancyId(vacancyId);
        if (count > 0) {
            throw new BusinessException(
                    "Cannot delete vacancy with existing applications. Close the vacancy instead.",
                    HttpStatus.CONFLICT);
        }
    }

    private VacancyResponse toResponse(VacancyEntity entity) {
        List<VacancyResponse.RequirementResponse> reqs = entity.getRequirements().stream()
                .map(r -> new VacancyResponse.RequirementResponse(r.getId(), r.getDescription()))
                .toList();

        UserEntity creator = entity.getCreatedBy();
        VacancyResponse.CreatedByResponse createdBy = new VacancyResponse.CreatedByResponse(
                creator.getId(), creator.getName());

        return new VacancyResponse(
                entity.getId(), entity.getTitle(), entity.getDescription(),
                reqs, entity.getStatus(), createdBy, entity.getCreatedAt());
    }
}
