package br.com.pactosolucoes.recrutamento_api.vacancy;

import br.com.pactosolucoes.recrutamento_api.shared.exception.BusinessException;
import br.com.pactosolucoes.recrutamento_api.user.UserEntity;
import br.com.pactosolucoes.recrutamento_api.user.UserRepository;
import java.util.Collections;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class VacancyService {

    private final VacancyRepository vacancyRepository;
    private final UserRepository userRepository;

    public VacancyService(VacancyRepository vacancyRepository, UserRepository userRepository) {
        this.vacancyRepository = vacancyRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public VacancyResponse create(VacancyRequest request, String creatorEmail) {
        UserEntity creator = userRepository.findByEmail(creatorEmail)
                .orElseThrow(() -> new BusinessException("User not found", HttpStatus.NOT_FOUND));

        VacancyEntity vacancy = new VacancyEntity(
                request.title(), request.description(), request.status(), creator);

        if (request.requirements() != null) {
            request.requirements().stream()
                    .map(RequirementEntity::new)
                    .forEach(vacancy::addRequirement);
        }

        vacancyRepository.save(vacancy);
        return toResponse(vacancy);
    }

    @Transactional(readOnly = true)
    public List<VacancyResponse> list(VacancyStatus status, String requirement) {
        List<VacancyEntity> vacancies;

        if (status != null && requirement != null) {
            vacancies = vacancyRepository.findByStatusAndRequirementContaining(status, requirement);
        } else if (status != null) {
            vacancies = vacancyRepository.findByStatus(status);
        } else if (requirement != null) {
            vacancies = vacancyRepository.findByRequirementContaining(requirement);
        } else {
            vacancies = vacancyRepository.findAll();
        }

        return vacancies.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public VacancyResponse getById(Long id) {
        VacancyEntity vacancy = vacancyRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Vacancy not found", HttpStatus.NOT_FOUND));
        return toResponse(vacancy);
    }

    @Transactional
    public VacancyResponse update(Long id, VacancyRequest request) {
        VacancyEntity vacancy = vacancyRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Vacancy not found", HttpStatus.NOT_FOUND));

        vacancy.update(request.title(), request.description(), request.status());

        vacancy.clearRequirements();
        if (request.requirements() != null) {
            request.requirements().stream()
                    .map(RequirementEntity::new)
                    .forEach(vacancy::addRequirement);
        }

        vacancyRepository.save(vacancy);
        return toResponse(vacancy);
    }

    @Transactional
    public VacancyResponse updateStatus(Long id, VacancyStatusRequest request) {
        VacancyEntity vacancy = vacancyRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Vacancy not found", HttpStatus.NOT_FOUND));
        vacancy.updateStatus(request.status());
        vacancyRepository.save(vacancy);
        return toResponse(vacancy);
    }

    @Transactional
    public void delete(Long id) {
        if (!vacancyRepository.existsById(id)) {
            throw new BusinessException("Vacancy not found", HttpStatus.NOT_FOUND);
        }
        vacancyRepository.deleteById(id);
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
