package br.com.pactosolucoes.recrutamento_api.dashboard;

import br.com.pactosolucoes.recrutamento_api.TestcontainersConfiguration;
import br.com.pactosolucoes.recrutamento_api.application.ApplicationRepository;
import br.com.pactosolucoes.recrutamento_api.application.ApplicationRequest;
import br.com.pactosolucoes.recrutamento_api.application.ApplicationStatus;
import br.com.pactosolucoes.recrutamento_api.application.ApplicationStatusRequest;
import br.com.pactosolucoes.recrutamento_api.auth.LoginRequest;
import br.com.pactosolucoes.recrutamento_api.auth.RegisterRequest;
import br.com.pactosolucoes.recrutamento_api.auth.TokenResponse;
import br.com.pactosolucoes.recrutamento_api.evaluation.EvaluationRepository;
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
import org.springframework.web.client.DefaultResponseErrorHandler;
import org.springframework.web.client.RestTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Testes de integracao para o endpoint de dashboard.
 * Apenas usuarios com role USER podem acessar o painel.
 * O endpoint retorna 200 OK com contagens agregadas por status
 * e a lista de candidaturas do usuario.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class DashboardIntegrationTest {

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
    // Dashboard vazio
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("should return empty dashboard when user has no applications")
    void shouldReturnEmptyDashboard_whenUserHasNoApplications() throws Exception {
        // Arrange
        String userToken = loginAsUser();

        // Act
        ResponseEntity<String> response = getDashboard(userToken);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = parseJson(response);
        assertThat(body.get("totalApplications").asInt()).isEqualTo(0);
        assertThat(body.get("pending").asInt()).isEqualTo(0);
        assertThat(body.get("inReview").asInt()).isEqualTo(0);
        assertThat(body.get("approved").asInt()).isEqualTo(0);
        assertThat(body.get("rejected").asInt()).isEqualTo(0);
        assertThat(body.get("applications").size()).isEqualTo(0);
    }

    // -------------------------------------------------------------------------
    // Dashboard com multiplos status
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("should return dashboard with correct counts when user has applications in different statuses")
    void shouldReturnDashboardWithCounts_whenUserHasMultipleStatuses() throws Exception {
        // Arrange: criar 4 vagas e candidatar o mesmo usuario
        String userToken = loginAsUser();

        Long v1 = createVacancy("Vaga A", VacancyStatus.OPEN);
        Long v2 = createVacancy("Vaga B", VacancyStatus.OPEN);
        Long v3 = createVacancy("Vaga C", VacancyStatus.OPEN);
        Long v4 = createVacancy("Vaga D", VacancyStatus.OPEN);

        Long app1 = applyToVacancy(userToken, v1);                 // PENDING
        applyToVacancy(userToken, v2);                             // PENDING
        Long app3 = applyToVacancy(userToken, v3);                 // PENDING -> IN_REVIEW
        Long app4 = applyToVacancy(userToken, v4);                 // PENDING -> IN_REVIEW -> APPROVED

        // Transicoes de status via admin
        updateApplicationStatus(app3, ApplicationStatus.IN_REVIEW);
        updateApplicationStatus(app4, ApplicationStatus.IN_REVIEW);
        updateApplicationStatus(app4, ApplicationStatus.APPROVED);

        // Act
        ResponseEntity<String> response = getDashboard(userToken);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = parseJson(response);

        // Contagens agregadas
        assertThat(body.get("totalApplications").asInt()).isEqualTo(4);
        assertThat(body.get("pending").asInt()).isEqualTo(2);
        assertThat(body.get("inReview").asInt()).isEqualTo(1);
        assertThat(body.get("approved").asInt()).isEqualTo(1);
        assertThat(body.get("rejected").asInt()).isEqualTo(0);

        // Lista de applications
        JsonNode applications = body.get("applications");
        assertThat(applications.size()).isEqualTo(4);

        // Primeiro item (mais recente: APPROVED)
        JsonNode first = applications.get(0);
        assertThat(first.get("id").asLong()).isEqualTo(app4);
        assertThat(first.get("status").asText()).isEqualTo("APPROVED");
        assertThat(first.get("vacancy").get("id").asLong()).isEqualTo(v4);
        assertThat(first.get("vacancy").get("title").asText()).isEqualTo("Vaga D");
        assertThat(first.get("appliedAt").asText()).isNotBlank();

        // Ultimo item (mais antigo: PENDING da Vaga A)
        JsonNode last = applications.get(3);
        assertThat(last.get("id").asLong()).isEqualTo(app1);
        assertThat(last.get("vacancy").get("title").asText()).isEqualTo("Vaga A");
    }

    // -------------------------------------------------------------------------
    // Acesso negado para ADMIN
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("should return 403 when admin tries to access dashboard")
    void shouldReturn403_whenAdminAccesses() {
        // Arrange: admin token ja esta disponivel

        // Act
        ResponseEntity<String> response = getDashboard(adminToken);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    // -------------------------------------------------------------------------
    // Acesso negado sem autenticacao
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("should return 401 when unauthenticated user tries to access dashboard")
    void shouldReturn401_whenUnauthenticated() {
        // Arrange

        // Act
        ResponseEntity<String> response = getDashboardUnauthenticated();

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    // -------------------------------------------------------------------------
    // Domain helpers
    // -------------------------------------------------------------------------

    private ResponseEntity<String> getDashboard(String token) {
        return get("/api/v1/dashboard", token);
    }

    private ResponseEntity<String> getDashboardUnauthenticated() {
        return restTemplate.exchange(
                url("/api/v1/dashboard"),
                HttpMethod.GET,
                new HttpEntity<>(jsonHeaders()),
                String.class);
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

    private Long applyToVacancy(String userToken, Long vacancyId) {
        ApplicationRequest request = new ApplicationRequest(vacancyId);
        ResponseEntity<String> response = post("/api/v1/applications", request, userToken);
        try {
            return objectMapper.readTree(response.getBody()).get("id").asLong();
        } catch (Exception e) {
            throw new RuntimeException("Failed to parse application ID", e);
        }
    }

    private void updateApplicationStatus(Long applicationId, ApplicationStatus status) {
        ApplicationStatusRequest request = new ApplicationStatusRequest(status);
        patch("/api/v1/applications/" + applicationId + "/status", request, adminToken);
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
