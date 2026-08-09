package br.com.pactosolucoes.recrutamento_api.evaluation;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping("/api/v1/applications")
public class EvaluationController {

    private final EvaluationService evaluationService;

    public EvaluationController(EvaluationService evaluationService) {
        this.evaluationService = evaluationService;
    }

    @PostMapping("/{idApplication}/evaluation")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<EvaluationResponse> create(@PathVariable Long idApplication,
                                                      @Valid @RequestBody EvaluationRequest request,
                                                      Principal principal) {
        EvaluationResponse response = evaluationService.create(idApplication, request, principal.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{idApplication}/evaluation")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<EvaluationResponse> getByApplicationId(@PathVariable Long idApplication) {
        EvaluationResponse response = evaluationService.getByApplicationId(idApplication);
        return ResponseEntity.ok(response);
    }
}
