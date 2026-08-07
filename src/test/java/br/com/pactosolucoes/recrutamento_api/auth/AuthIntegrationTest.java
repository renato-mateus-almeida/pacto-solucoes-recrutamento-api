package br.com.pactosolucoes.recrutamento_api.auth;

import br.com.pactosolucoes.recrutamento_api.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.*;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.DefaultResponseErrorHandler;
import org.springframework.web.client.RestTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class AuthIntegrationTest {

    @LocalServerPort
    private int port;

    private RestTemplate restTemplate;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        restTemplate = createErrorTolerantRestTemplate();
        objectMapper = new ObjectMapper();
    }

    // -------------------------------------------------------------------------
    // Tests
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("should register user with valid data returning 201 and USER role")
    void shouldRegisterUser_withValidData() throws Exception {

        ResponseEntity<String> response = registerUser(new RegisterRequest("Renato Mateus", "renato@teste.com", "senha123"));
        assertStatus(response, HttpStatus.CREATED);

        var body = parseJson(response);
        assertThat(body.get("id").asLong()).isPositive();
        assertThat(body.get("email").asText()).isEqualTo("renato@teste.com");
        assertThat(body.get("name").asText()).isEqualTo("Renato Mateus");
        assertThat(body.get("role").asText()).isEqualTo("USER");
    }

    @Test
    @DisplayName("should reject registration with duplicate email returning 409")
    void shouldRejectRegistration_withDuplicateEmail() {

        registerUser(new RegisterRequest("Test User", "dup@teste.com", "senha123"));
        ResponseEntity<String> response = registerUser(new RegisterRequest("Test User", "dup@teste.com", "senha123"));

        assertStatus(response, HttpStatus.CONFLICT);
        assertThat(response.getBody()).contains("Email already registered");
    }

    @Test
    @DisplayName("should reject registration with blank fields returning 400")
    void shouldRejectRegistration_withBlankFields() {
        ResponseEntity<String> response = registerUser(new RegisterRequest("", "invalid", ""));

        assertStatus(response, HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("Validation failed");
    }

    @Test
    @DisplayName("should authenticate with correct credentials returning 200 and JWT token")
    void shouldAuthenticate_withCorrectCredentials() throws Exception {
        registerUser(new RegisterRequest("Test User", "login@teste.com", "senha123"));

        ResponseEntity<String> response = loginUser(new LoginRequest("login@teste.com", "senha123"));

        assertStatus(response, HttpStatus.OK);
        var body = parseJson(response);
        assertThat(body.get("token").asText()).isNotBlank();
        assertThat(body.get("name").asText()).isEqualTo("Test User");
        assertThat(body.get("role").asText()).isEqualTo("USER");
    }

    @Test
    @DisplayName("should reject login with wrong password returning 401")
    void shouldRejectLogin_withWrongPassword() {

        ResponseEntity<String> registerResponse = registerUser(new RegisterRequest("Test User", "wrong@teste.com", "senha123"));
        assertStatus(registerResponse, HttpStatus.CREATED);

        ResponseEntity<String> loginResponse = loginUser(new LoginRequest("wrong@teste.com", "wrong_password"));

        assertStatus(loginResponse, HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("should login as candidate with USER role returning 200 and token")
    void shouldLoginAsCandidate_withUserRole() throws Exception {

        registerUser(new RegisterRequest("Candidate User", "candidate@teste.com", "senha123"));

        ResponseEntity<String> response = loginCandidate(new LoginRequest("candidate@teste.com", "senha123"));

        assertStatus(response, HttpStatus.OK);
        var body = parseJson(response);
        assertThat(body.get("token").asText()).isNotBlank();
        assertThat(body.get("name").asText()).isEqualTo("Candidate User");
        assertThat(body.get("role").asText()).isEqualTo("USER");
    }

    @Test
    @DisplayName("should reject candidate login when user is ADMIN returning 401 identical to invalid credentials")
    void shouldRejectCandidateLogin_whenUserIsAdmin() {

        ResponseEntity<String> response = loginCandidate(new LoginRequest("admin@pactosolucoes.com", "admin123"));

        assertStatus(response, HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody()).contains("Invalid credentials");
    }

    @Test
    @DisplayName("should login as evaluator with ADMIN role returning 200 and token")
    void shouldLoginAsEvaluator_withAdminRole() throws Exception {

        ResponseEntity<String> response = loginEvaluator(new LoginRequest("admin@pactosolucoes.com", "admin123"));

        assertStatus(response, HttpStatus.OK);
        var body = parseJson(response);
        assertThat(body.get("token").asText()).isNotBlank();
        assertThat(body.get("role").asText()).isEqualTo("ADMIN");
    }

    @Test
    @DisplayName("should reject evaluator login when user is USER returning 401 identical to invalid credentials")
    void shouldRejectEvaluatorLogin_whenUserIsUser() {

        registerUser(new RegisterRequest("Regular User", "regular@teste.com", "senha123"));

        ResponseEntity<String> response = loginEvaluator(new LoginRequest("regular@teste.com", "senha123"));

        assertStatus(response, HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody()).contains("Invalid credentials");
    }

    @Test
    @DisplayName("should return identical 401 response for candidate login with non-existent email")
    void shouldReturnIdentical401_forCandidateLoginWithNonExistentEmail() {

        ResponseEntity<String> response = loginCandidate(new LoginRequest("noone@teste.com", "anypassword"));

        assertStatus(response, HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody()).contains("Invalid credentials");
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private ResponseEntity<String> post(String path, Object body) {
        return restTemplate.exchange(
                url(path), HttpMethod.POST, new HttpEntity<>(body, jsonHeaders()), String.class);
    }

    private ResponseEntity<String> registerUser(RegisterRequest userRequest) {
        return post("/api/v1/auth/register", userRequest);
    }

    private ResponseEntity<String> loginUser(LoginRequest loginRequest) {
        return post("/api/v1/auth/login", loginRequest);
    }

    private ResponseEntity<String> loginCandidate(LoginRequest loginRequest) {
        return post("/api/v1/auth/login/candidate", loginRequest);
    }

    private ResponseEntity<String> loginEvaluator(LoginRequest loginRequest) {
        return post("/api/v1/auth/login/evaluator", loginRequest);
    }

    private void assertStatus(ResponseEntity<String> response, HttpStatus expected) {
        assertThat(response.getStatusCode()).isEqualTo(expected);
    }

    private JsonNode parseJson(ResponseEntity<String> response) throws Exception {
        return objectMapper.readTree(response.getBody());
    }

    private static RestTemplate createErrorTolerantRestTemplate() {
        RestTemplate restTemplate = new RestTemplate(new JdkClientHttpRequestFactory());
        restTemplate.setErrorHandler(new DefaultResponseErrorHandler() {
            @Override
            public boolean hasError(ClientHttpResponse response) {
                return false;
            }
        });
        return restTemplate;
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }

    private HttpHeaders jsonHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }
}
