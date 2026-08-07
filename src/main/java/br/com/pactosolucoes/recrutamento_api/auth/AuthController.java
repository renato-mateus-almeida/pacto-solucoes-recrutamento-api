package br.com.pactosolucoes.recrutamento_api.auth;

import br.com.pactosolucoes.recrutamento_api.user.UserRole;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<RegisterResponse> register(@Valid @RequestBody RegisterRequest request) {
        RegisterResponse response = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
        TokenResponse response = authService.login(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/login/candidate")
    public ResponseEntity<TokenResponse> loginAsCandidate(@Valid @RequestBody LoginRequest request) {
        TokenResponse response = authService.login(request, UserRole.USER);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/login/evaluator")
    public ResponseEntity<TokenResponse> loginAsEvaluator(@Valid @RequestBody LoginRequest request) {
        TokenResponse response = authService.login(request, UserRole.ADMIN);
        return ResponseEntity.ok(response);
    }
}
