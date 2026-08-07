package br.com.pactosolucoes.recrutamento_api.vacancy;

import br.com.pactosolucoes.recrutamento_api.application.ApplicationResponse;
import br.com.pactosolucoes.recrutamento_api.application.ApplicationService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping("/api/v1/vacancies")
public class VacancyController {

    private final VacancyService vacancyService;
    private final ApplicationService applicationService;

    public VacancyController(VacancyService vacancyService, ApplicationService applicationService) {
        this.vacancyService = vacancyService;
        this.applicationService = applicationService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<VacancyResponse> create(@Valid @RequestBody VacancyRequest request, Principal principal) {
        VacancyResponse response = vacancyService.create(request, principal.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<VacancyResponse>> list(
            @RequestParam(required = false) VacancyStatus status,
            @RequestParam(required = false) String requirement) {
        List<VacancyResponse> vacancies = vacancyService.list(status, requirement);
        return ResponseEntity.ok(vacancies);
    }

    @GetMapping("/{id}/applications")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<ApplicationResponse>> listApplications(@PathVariable Long id) {
        List<ApplicationResponse> applications = applicationService.listByVacancy(id);
        return ResponseEntity.ok(applications);
    }

    @GetMapping("/{id}")
    public ResponseEntity<VacancyResponse> getById(@PathVariable Long id) {
        VacancyResponse response = vacancyService.getById(id);
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<VacancyResponse> update(
            @PathVariable Long id, @Valid @RequestBody VacancyRequest request) {
        VacancyResponse response = vacancyService.update(id, request);
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<VacancyResponse> updateStatus(
            @PathVariable Long id, @Valid @RequestBody VacancyStatusRequest request) {
        VacancyResponse response = vacancyService.updateStatus(id, request);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        vacancyService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
