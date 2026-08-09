package br.com.pactosolucoes.recrutamento_api.application;

import br.com.pactosolucoes.recrutamento_api.TestcontainersConfiguration;
import br.com.pactosolucoes.recrutamento_api.auth.LoginRequest;
import br.com.pactosolucoes.recrutamento_api.auth.RegisterRequest;
import br.com.pactosolucoes.recrutamento_api.auth.TokenResponse;
import br.com.pactosolucoes.recrutamento_api.evaluation.EvaluationRepository;
import br.com.pactosolucoes.recrutamento_api.notification.NotificationRepository;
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
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.DefaultResponseErrorHandler;
import org.springframework.web.client.RestTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ApplicationIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private VacancyRepository vacancyRepository;

    @Autowired
    private EvaluationRepository evaluationRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    private RestTemplate restTemplate;
    private ObjectMapper objectMapper;
    private String adminToken;

    @BeforeEach
    void setUp() {
        restTemplate = createErrorTolerantRestTemplate();
        objectMapper = new ObjectMapper();

        evaluationRepository.deleteAll();
        notificationRepository.deleteAll();
        applicationRepository.deleteAll();
        vacancyRepository.deleteAll();

        adminToken = loginAsAdmin();
    }

    // -------------------------------------------------------------------------
    // Block A — POST /applications
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("should create application with valid data returning 201")
    void shouldCreateApplication_withValidData() throws Exception {
        // Arrange
        Long vacancyId = createVacancy("Backend Developer", VacancyStatus.OPEN);
        String userToken = loginAsUser();
        ApplicationRequest request = new ApplicationRequest(vacancyId);

        // Act
        ResponseEntity<String> response = applyToVacancy(request, userToken);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        JsonNode body = parseJson(response);
        assertThat(body.get("id").asLong()).isPositive();
        assertThat(body.get("status").asText()).isEqualTo("PENDING");
        assertThat(body.get("vacancy").get("id").asLong()).isEqualTo(vacancyId);
        assertThat(body.get("vacancy").get("title").asText()).isEqualTo("Backend Developer");
        assertThat(body.get("candidate").get("name").asText()).isEqualTo("Regular User");
        assertThat(body.get("appliedAt").asText()).isNotBlank();
    }

    @Test
    @DisplayName("should reject duplicate application returning 409")
    void shouldRejectDuplicateApplication() {
        // Arrange
        Long vacancyId = createVacancy("Java Dev", VacancyStatus.OPEN);
        String userToken = loginAsUser();
        ApplicationRequest request = new ApplicationRequest(vacancyId);

        // Act: first application (should pass)
        applyToVacancy(request, userToken);

        // Act: second application (should fail)
        ResponseEntity<String> response = applyToVacancy(request, userToken);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).contains("Already applied");
    }

    @Test
    @DisplayName("should reject application when vacancy is not open returning 422")
    void shouldRejectApplication_whenVacancyNotOpen() {
        // Arrange
        Long vacancyId = createVacancy("Closed Position", VacancyStatus.CLOSED);
        String userToken = loginAsUser();
        ApplicationRequest request = new ApplicationRequest(vacancyId);

        // Act
        ResponseEntity<String> response = applyToVacancy(request, userToken);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(response.getBody()).contains("Vacancy is not open");
    }

    @Test
    @DisplayName("should reject application when vacancy not found returning 404")
    void shouldRejectApplication_whenVacancyNotFound() {
        // Arrange
        String userToken = loginAsUser();
        ApplicationRequest request = new ApplicationRequest(99999L);

        // Act
        ResponseEntity<String> response = applyToVacancy(request, userToken);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("should reject application when user is admin returning 403")
    void shouldRejectApplication_whenAdmin() {
        // Arrange
        Long vacancyId = createVacancy("Admin Test", VacancyStatus.OPEN);
        ApplicationRequest request = new ApplicationRequest(vacancyId);

        // Act
        ResponseEntity<String> response = applyToVacancy(request, adminToken);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("should reject application without authentication returning 401")
    void shouldRejectApplication_withoutAuthentication() {
        // Arrange
        Long vacancyId = createVacancy("No Auth Test", VacancyStatus.OPEN);
        ApplicationRequest request = new ApplicationRequest(vacancyId);

        // Act
        ResponseEntity<String> response = applyToVacancyUnauthenticated(request);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("should reject application with null vacancyId returning 400")
    void shouldRejectApplication_withNullVacancyId() {
        // Arrange
        String userToken = loginAsUser();
        ApplicationRequest request = new ApplicationRequest(null);

        // Act
        ResponseEntity<String> response = applyToVacancy(request, userToken);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    // -------------------------------------------------------------------------
    // Block B — GET /applications/me
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("should list my applications when user has applications")
    void shouldListMyApplications_withApplications() throws Exception {
        // Arrange
        Long v1 = createVacancy("Vacancy A", VacancyStatus.OPEN);
        Long v2 = createVacancy("Vacancy B", VacancyStatus.OPEN);
        String userToken = loginAsUser();

        applyToVacancy(new ApplicationRequest(v1), userToken);
        applyToVacancy(new ApplicationRequest(v2), userToken);

        // Act
        ResponseEntity<String> response = listMyApplications(userToken);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = parseJson(response);
        assertThat(body.size()).isEqualTo(2);
        assertThat(body.get(0).get("vacancy").get("title").asText()).isEqualTo("Vacancy B");
        assertThat(body.get(1).get("vacancy").get("title").asText()).isEqualTo("Vacancy A");
    }

    @Test
    @DisplayName("should list my applications empty when user has no applications")
    void shouldListMyApplications_withoutApplications() throws Exception {
        // Arrange
        String userToken = loginAsUser();

        // Act
        ResponseEntity<String> response = listMyApplications(userToken);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = parseJson(response);
        assertThat(body.size()).isEqualTo(0);
    }

    @Test
    @DisplayName("should reject list my applications when user is admin returning 403")
    void shouldRejectListMyApplications_whenAdmin() {
        // Arrange: admin tries to access /me

        // Act
        ResponseEntity<String> response = listMyApplications(adminToken);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    // -------------------------------------------------------------------------
    // Block C — PATCH /applications/{id}/status
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("should update status from PENDING to IN_REVIEW as admin")
    void shouldUpdateStatus_fromPendingToInReview() throws Exception {
        // Arrange
        Long applicationId = createApplication();
        ApplicationStatusRequest request = new ApplicationStatusRequest(ApplicationStatus.IN_REVIEW);

        // Act
        ResponseEntity<String> response = updateApplicationStatus(applicationId, request, adminToken);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = parseJson(response);
        assertThat(body.get("status").asText()).isEqualTo("IN_REVIEW");
    }

    @Test
    @DisplayName("should update status from IN_REVIEW to APPROVED as admin")
    void shouldUpdateStatus_fromInReviewToApproved() throws Exception {
        // Arrange
        Long applicationId = createApplication();
        updateApplicationStatus(applicationId, ApplicationStatus.IN_REVIEW);

        ApplicationStatusRequest request = new ApplicationStatusRequest(ApplicationStatus.APPROVED);

        // Act
        ResponseEntity<String> response = updateApplicationStatus(applicationId, request, adminToken);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = parseJson(response);
        assertThat(body.get("status").asText()).isEqualTo("APPROVED");
    }

    @Test
    @DisplayName("should update status from IN_REVIEW to REJECTED as admin")
    void shouldUpdateStatus_fromInReviewToRejected() throws Exception {
        // Arrange
        Long applicationId = createApplication();
        updateApplicationStatus(applicationId, ApplicationStatus.IN_REVIEW);

        ApplicationStatusRequest request = new ApplicationStatusRequest(ApplicationStatus.REJECTED);

        // Act
        ResponseEntity<String> response = updateApplicationStatus(applicationId, request, adminToken);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = parseJson(response);
        assertThat(body.get("status").asText()).isEqualTo("REJECTED");
    }

    @Test
    @DisplayName("should reject invalid transition from PENDING to APPROVED returning 422")
    void shouldRejectInvalidTransition_fromPendingToApproved() {
        // Arrange
        Long applicationId = createApplication();
        ApplicationStatusRequest request = new ApplicationStatusRequest(ApplicationStatus.APPROVED);

        // Act
        ResponseEntity<String> response = updateApplicationStatus(applicationId, request, adminToken);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(response.getBody()).contains("Invalid status transition");
    }

    @Test
    @DisplayName("should reject invalid transition when status is terminal returning 422")
    void shouldRejectInvalidTransition_whenTerminalStatus() {
        // Arrange
        Long applicationId = createApplication();
        updateApplicationStatus(applicationId, ApplicationStatus.IN_REVIEW);
        updateApplicationStatus(applicationId, ApplicationStatus.APPROVED);

        ApplicationStatusRequest request = new ApplicationStatusRequest(ApplicationStatus.IN_REVIEW);

        // Act
        ResponseEntity<String> response = updateApplicationStatus(applicationId, request, adminToken);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(response.getBody()).contains("Invalid status transition");
    }

    @Test
    @DisplayName("should reject status update without admin role returning 403")
    void shouldRejectStatusUpdate_withoutAdminRole() {
        // Arrange
        Long applicationId = createApplication();
        String userToken = loginAsUser();
        ApplicationStatusRequest request = new ApplicationStatusRequest(ApplicationStatus.IN_REVIEW);

        // Act
        ResponseEntity<String> response = updateApplicationStatus(applicationId, request, userToken);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("should return 404 when application not found")
    void shouldRejectStatusUpdate_whenApplicationNotFound() {
        // Arrange
        ApplicationStatusRequest request = new ApplicationStatusRequest(ApplicationStatus.IN_REVIEW);

        // Act
        ResponseEntity<String> response = updateApplicationStatus(99999L, request, adminToken);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    // -------------------------------------------------------------------------
    // Block D — Status change notifications
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("should notify candidate when status changes from PENDING to IN_REVIEW")
    void shouldNotifyCandidate_whenStatusChangesToInReview() throws Exception {
        String userToken = loginAsUser();
        Long applicationId = createApplicationAsUser(userToken);

        updateApplicationStatus(applicationId, ApplicationStatus.IN_REVIEW);

        waitForAsync();
        assertThat(notificationRepository.count()).isGreaterThanOrEqualTo(1);

        String message = notificationRepository.findAll().stream()
                .map(n -> n.getMessage())
                .filter(m -> m.contains("entrou em revisao"))
                .findFirst()
                .orElse(null);
        assertThat(message).isNotNull();
    }

    @Test
    @DisplayName("should notify candidate when status changes from IN_REVIEW to APPROVED")
    void shouldNotifyCandidate_whenStatusChangesToApproved() throws Exception {
        String userToken = loginAsUser();
        Long applicationId = createApplicationAsUser(userToken);

        updateApplicationStatus(applicationId, ApplicationStatus.IN_REVIEW);
        updateApplicationStatus(applicationId, ApplicationStatus.APPROVED);

        waitForAsync();
        String message = notificationRepository.findAll().stream()
                .map(n -> n.getMessage())
                .filter(m -> m.contains("foi aprovada"))
                .findFirst()
                .orElse(null);
        assertThat(message).isNotNull();
    }

    @Test
    @DisplayName("should notify candidate when status changes from IN_REVIEW to REJECTED")
    void shouldNotifyCandidate_whenStatusChangesToRejected() throws Exception {
        String userToken = loginAsUser();
        Long applicationId = createApplicationAsUser(userToken);

        updateApplicationStatus(applicationId, ApplicationStatus.IN_REVIEW);
        updateApplicationStatus(applicationId, ApplicationStatus.REJECTED);

        waitForAsync();
        String message = notificationRepository.findAll().stream()
                .map(n -> n.getMessage())
                .filter(m -> m.contains("foi reprovada"))
                .findFirst()
                .orElse(null);
        assertThat(message).isNotNull();
    }

    @Test
    @DisplayName("should not notify admin when candidate status changes")
    @Transactional
    void shouldNotNotifyAdmin_whenStatusChanges() {
        Long applicationId = createApplication();

        updateApplicationStatus(applicationId, ApplicationStatus.IN_REVIEW);

        waitForAsync();
        boolean hasAdminNotification = notificationRepository.findAll().stream()
                .anyMatch(n -> n.getMessage().contains("entrou em revisao")
                        && n.getRecipient().getEmail().equals("admin@pactosolucoes.com"));
        assertThat(hasAdminNotification).isFalse();
    }

    // -------------------------------------------------------------------------
    // Domain helpers
    // -------------------------------------------------------------------------

    private ResponseEntity<String> applyToVacancy(ApplicationRequest request, String token) {
        return post("/api/v1/applications", request, token);
    }

    private ResponseEntity<String> applyToVacancyUnauthenticated(ApplicationRequest request) {
        return restTemplate.exchange(
                url("/api/v1/applications"),
                HttpMethod.POST,
                new HttpEntity<>(request, jsonHeaders()),
                String.class);
    }

    private ResponseEntity<String> listMyApplications(String token) {
        return get("/api/v1/applications/me", token);
    }

    private ResponseEntity<String> updateApplicationStatus(Long applicationId,
                                                            ApplicationStatusRequest request,
                                                            String token) {
        return patch("/api/v1/applications/" + applicationId + "/status", request, token);
    }

    private void updateApplicationStatus(Long applicationId, ApplicationStatus status) {
        ApplicationStatusRequest request = new ApplicationStatusRequest(status);
        patch("/api/v1/applications/" + applicationId + "/status", request, adminToken);
    }

    private Long createVacancy(String title, VacancyStatus status) {
        VacancyRequest request = new VacancyRequest(title, "Description", List.of(), status);
        ResponseEntity<String> response = post("/api/v1/vacancies", request, adminToken);
        try {
            return objectMapper.readTree(response.getBody()).get("id").asLong();
        } catch (Exception e) {
            throw new RuntimeException("Failed to parse vacancy ID", e);
        }
    }

    private Long createApplication() {
        Long vacancyId = createVacancy("Test Vacancy", VacancyStatus.OPEN);
        String userToken = loginAsUser();
        ResponseEntity<String> response = applyToVacancy(new ApplicationRequest(vacancyId), userToken);
        try {
            return objectMapper.readTree(response.getBody()).get("id").asLong();
        } catch (Exception e) {
            throw new RuntimeException("Failed to parse application ID", e);
        }
    }

    private Long createApplicationAsUser(String userToken) {
        Long vacancyId = createVacancy("Test Vacancy", VacancyStatus.OPEN);
        ResponseEntity<String> response = applyToVacancy(new ApplicationRequest(vacancyId), userToken);
        try {
            return objectMapper.readTree(response.getBody()).get("id").asLong();
        } catch (Exception e) {
            throw new RuntimeException("Failed to parse application ID", e);
        }
    }

    private void waitForAsync() {
        try {
            Thread.sleep(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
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

    private ResponseEntity<String> post(String path, Object body, String token) {
        HttpHeaders headers = jsonHeaders();
        headers.setBearerAuth(token);
        return restTemplate.exchange(url(path), HttpMethod.POST, new HttpEntity<>(body, headers), String.class);
    }

    private ResponseEntity<String> get(String path, String token) {
        HttpHeaders headers = jsonHeaders();
        headers.setBearerAuth(token);
        return restTemplate.exchange(url(path), HttpMethod.GET, new HttpEntity<>(headers), String.class);
    }

    private ResponseEntity<String> patch(String path, Object body, String token) {
        HttpHeaders headers = jsonHeaders();
        headers.setBearerAuth(token);
        return restTemplate.exchange(url(path), HttpMethod.PATCH, new HttpEntity<>(body, headers), String.class);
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
