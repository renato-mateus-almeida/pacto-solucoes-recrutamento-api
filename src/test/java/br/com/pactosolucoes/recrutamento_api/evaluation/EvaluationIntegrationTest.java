package br.com.pactosolucoes.recrutamento_api.evaluation;

import br.com.pactosolucoes.recrutamento_api.TestcontainersConfiguration;
import br.com.pactosolucoes.recrutamento_api.application.ApplicationRepository;
import br.com.pactosolucoes.recrutamento_api.application.ApplicationRequest;
import br.com.pactosolucoes.recrutamento_api.application.ApplicationStatus;
import br.com.pactosolucoes.recrutamento_api.application.ApplicationStatusRequest;
import br.com.pactosolucoes.recrutamento_api.auth.LoginRequest;
import br.com.pactosolucoes.recrutamento_api.auth.RegisterRequest;
import br.com.pactosolucoes.recrutamento_api.auth.TokenResponse;
import br.com.pactosolucoes.recrutamento_api.vacancy.VacancyRepository;
import br.com.pactosolucoes.recrutamento_api.vacancy.VacancyRequest;
import br.com.pactosolucoes.recrutamento_api.vacancy.VacancyStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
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

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class EvaluationIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private VacancyRepository vacancyRepository;

    @Autowired
    private EvaluationRepository evaluationRepository;

    private RestTemplate restTemplate;
    private ObjectMapper objectMapper;
    private String adminToken;

    @BeforeEach
    void setUp() {
        restTemplate = createErrorTolerantRestTemplate();
        objectMapper = new ObjectMapper();

        evaluationRepository.deleteAll();
        applicationRepository.deleteAll();
        vacancyRepository.deleteAll();

        adminToken = loginAsAdmin();
    }

    // -------------------------------------------------------------------------
    // Tests
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("should create evaluation with valid score for application IN_REVIEW returning 201")
    void shouldCreateEvaluation_withValidScore() throws Exception {

        Long applicationId = seedApplicationInReview();

        EvaluationRequest request = new EvaluationRequest(4, "Boa experiencia com Spring Boot");
        ResponseEntity<String> response = postEvaluation(applicationId, request);

        assertStatus(response, HttpStatus.CREATED);

        JsonNode body = parseJson(response);
        assertThat(body.get("id").asLong()).isPositive();
        assertThat(body.get("score").asInt()).isEqualTo(4);
        assertThat(body.get("feedback").asText()).isEqualTo("Boa experiencia com Spring Boot");
        assertThat(body.get("evaluator").get("name").asText()).isNotBlank();
        assertThat(body.get("createdAt").asText()).isNotBlank();
    }

    @Test
    @DisplayName("should reject evaluation with score less than 1 returning 400")
    void shouldRejectEvaluation_withScoreLessThanOne() {

        Long applicationId = seedApplicationInReview();

        EvaluationRequest request = new EvaluationRequest(0, "Invalid score");
        ResponseEntity<String> response = postEvaluation(applicationId, request);

        assertStatus(response, HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("should reject evaluation with score greater than 5 returning 400")
    void shouldRejectEvaluation_withScoreGreaterThanFive() {

        Long applicationId = seedApplicationInReview();

        EvaluationRequest request = new EvaluationRequest(6, "Invalid score");
        ResponseEntity<String> response = postEvaluation(applicationId, request);

        assertStatus(response, HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("should reject evaluation for non-existent application returning 404")
    void shouldRejectEvaluation_forNonExistentApplication() {

        EvaluationRequest request = new EvaluationRequest(4, "Feedback");
        ResponseEntity<String> response = postEvaluation(99999L, request);

        assertStatus(response, HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("should reject evaluation for application not IN_REVIEW returning 422")
    void shouldRejectEvaluation_forApplicationNotInReview() {

        Long vacancyId = seedVacancy("Test Vacancy", VacancyStatus.OPEN, List.of("Java"));
        Long applicationId = applyToVacancy(vacancyId);

        EvaluationRequest request = new EvaluationRequest(4, "Feedback");
        ResponseEntity<String> response = postEvaluation(applicationId, request);

        assertStatus(response, HttpStatus.UNPROCESSABLE_CONTENT);
    }

    @Test
    @DisplayName("should reject duplicate evaluation for same application returning 409")
    void shouldRejectDuplicateEvaluation() {

        Long applicationId = seedApplicationInReview();
        postEvaluation(applicationId, new EvaluationRequest(4, "First"));

        ResponseEntity<String> response = postEvaluation(applicationId, new EvaluationRequest(5, "Second"));

        assertStatus(response, HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("should retrieve evaluation by application id returning 200")
    void shouldRetrieveEvaluation_byApplicationId() throws Exception {

        Long applicationId = seedApplicationInReview();
        postEvaluation(applicationId, new EvaluationRequest(5, "Excellent candidate"));

        ResponseEntity<String> response = getEvaluation(applicationId);

        assertStatus(response, HttpStatus.OK);

        JsonNode body = parseJson(response);
        assertThat(body.get("id").asLong()).isPositive();
        assertThat(body.get("score").asInt()).isEqualTo(5);
        assertThat(body.get("feedback").asText()).isEqualTo("Excellent candidate");
    }

    @Test
    @DisplayName("should return 404 when retrieving evaluation for application without evaluation")
    void shouldReturn404_whenRetrievingEvaluationForApplicationWithoutEvaluation() {

        Long applicationId = seedApplicationInReview();

        ResponseEntity<String> response = getEvaluation(applicationId);

        assertStatus(response, HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("should reject evaluation without ADMIN role returning 403")
    void shouldRejectEvaluation_withoutAdminRole() {

        Long applicationId = seedApplicationInReview();
        String userToken = loginAsUser();

        EvaluationRequest request = new EvaluationRequest(4, "Feedback");
        ResponseEntity<String> response = postEvaluationWithToken(applicationId, request, userToken);

        assertStatus(response, HttpStatus.FORBIDDEN);
    }

    // -------------------------------------------------------------------------
    // Domain helpers
    // -------------------------------------------------------------------------

    private Long seedVacancy(String title, VacancyStatus status, List<String> requirements) {
        VacancyRequest request = new VacancyRequest(title, "Description for " + title, requirements, status);
        HttpHeaders headers = jsonHeaders();
        headers.setBearerAuth(adminToken);
        ResponseEntity<String> response = restTemplate.exchange(
                url("/api/v1/vacancies"), HttpMethod.POST, new HttpEntity<>(request, headers), String.class);
        try {
            return objectMapper.readTree(response.getBody()).get("id").asLong();
        } catch (Exception e) {
            throw new RuntimeException("Failed to parse vacancy ID", e);
        }
    }

    private Long applyToVacancy(Long vacancyId) {
        String userToken = loginAsUser();
        ApplicationRequest request = new ApplicationRequest(vacancyId);
        HttpHeaders headers = jsonHeaders();
        headers.setBearerAuth(userToken);
        ResponseEntity<String> response = restTemplate.exchange(
                url("/api/v1/applications"), HttpMethod.POST, new HttpEntity<>(request, headers), String.class);
        try {
            return objectMapper.readTree(response.getBody()).get("id").asLong();
        } catch (Exception e) {
            throw new RuntimeException("Failed to parse application ID", e);
        }
    }

    private Long seedApplicationInReview() {
        Long vacancyId = seedVacancy("Backend Developer", VacancyStatus.OPEN, List.of("Java"));
        Long applicationId = applyToVacancy(vacancyId);

        ApplicationStatusRequest statusRequest = new ApplicationStatusRequest(ApplicationStatus.IN_REVIEW);
        HttpHeaders headers = jsonHeaders();
        headers.setBearerAuth(adminToken);
        restTemplate.exchange(
                url("/api/v1/applications/" + applicationId + "/status"),
                HttpMethod.PATCH, new HttpEntity<>(statusRequest, headers), String.class);

        return applicationId;
    }

    private ResponseEntity<String> postEvaluation(Long applicationId, EvaluationRequest request) {
        return postEvaluationWithToken(applicationId, request, adminToken);
    }

    private ResponseEntity<String> postEvaluationWithToken(Long applicationId, EvaluationRequest request, String token) {
        HttpHeaders headers = jsonHeaders();
        headers.setBearerAuth(token);
        return restTemplate.exchange(
                url("/api/v1/applications/" + applicationId + "/evaluation"),
                HttpMethod.POST, new HttpEntity<>(request, headers), String.class);
    }

    private ResponseEntity<String> getEvaluation(Long applicationId) {
        HttpHeaders headers = jsonHeaders();
        headers.setBearerAuth(adminToken);
        return restTemplate.exchange(
                url("/api/v1/applications/" + applicationId + "/evaluation"),
                HttpMethod.GET, new HttpEntity<>(headers), String.class);
    }

    private String loginAsAdmin() {
        LoginRequest loginRequest = new LoginRequest("admin@pactosolucoes.com", "admin123");
        ResponseEntity<TokenResponse> response = restTemplate.postForEntity(
                url("/api/v1/auth/login"),
                new HttpEntity<>(loginRequest, jsonHeaders()),
                TokenResponse.class);
        return response.getBody().token();
    }

    private String loginAsUser() {
        String email = "user-" + System.nanoTime() + "@test.com";
        RegisterRequest registerRequest = new RegisterRequest("Regular User", email, "password123");
        restTemplate.postForEntity(url("/api/v1/auth/register"),
                new HttpEntity<>(registerRequest, jsonHeaders()), String.class);

        LoginRequest loginRequest = new LoginRequest(email, "password123");
        ResponseEntity<TokenResponse> response = restTemplate.postForEntity(
                url("/api/v1/auth/login"),
                new HttpEntity<>(loginRequest, jsonHeaders()),
                TokenResponse.class);
        return response.getBody().token();
    }

    // -------------------------------------------------------------------------
    // Infrastructure helpers
    // -------------------------------------------------------------------------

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
