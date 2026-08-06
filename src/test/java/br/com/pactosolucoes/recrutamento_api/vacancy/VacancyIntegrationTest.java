package br.com.pactosolucoes.recrutamento_api.vacancy;

import br.com.pactosolucoes.recrutamento_api.TestcontainersConfiguration;
import br.com.pactosolucoes.recrutamento_api.auth.LoginRequest;
import br.com.pactosolucoes.recrutamento_api.auth.RegisterRequest;
import br.com.pactosolucoes.recrutamento_api.auth.TokenResponse;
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
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.web.client.DefaultResponseErrorHandler;
import org.springframework.web.client.RestTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class VacancyIntegrationTest {

    @LocalServerPort
    private int port;

    private RestTemplate restTemplate;
    private ObjectMapper objectMapper;
    private String adminToken;

    @BeforeEach
    void setUp() {
        restTemplate = createErrorTolerantRestTemplate();
        objectMapper = new ObjectMapper();
        adminToken = loginAsAdmin();
    }

    @Test
    @DisplayName("should create vacancy with valid data returning 201")
    void shouldCreateVacancy_withValidData() throws Exception {
        var request = new VacancyRequest("Backend Developer",
                "Work with Java and Spring Boot",
                List.of("Java 8+", "Spring Boot", "PostgreSQL"),
                VacancyStatus.OPEN);

        ResponseEntity<String> response = post("/api/v1/vacancies", request, adminToken);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        var body = parseJson(response);
        assertThat(body.get("id").asLong()).isPositive();
        assertThat(body.get("title").asText()).isEqualTo("Backend Developer");
        assertThat(body.get("status").asText()).isEqualTo("OPEN");
        assertThat(body.get("requirements").size()).isEqualTo(3);
        assertThat(body.get("requirements").get(0).get("description").asText()).isEqualTo("Java 8+");
    }

    @Test
    @DisplayName("should reject create vacancy without ADMIN role returning 403")
    void shouldRejectCreateVacancy_withoutAdminRole() {
        String userToken = loginAsUser();
        var request = new VacancyRequest("Title", "Desc", List.of(), VacancyStatus.OPEN);

        ResponseEntity<String> response = post("/api/v1/vacancies", request, userToken);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("should list vacancies with status filter")
    void shouldListVacancies_withStatusFilter() throws Exception {
        createVacancy("Open Java", VacancyStatus.OPEN, List.of("Java"));
        createVacancy("Closed Python", VacancyStatus.CLOSED, List.of("Python"));

        ResponseEntity<String> response = get("/api/v1/vacancies?status=OPEN", adminToken);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        var body = parseJson(response);
        assertThat(body.size()).isEqualTo(1);
        assertThat(body.get(0).get("title").asText()).isEqualTo("Open Java");
    }

    @Test
    @DisplayName("should list vacancies with requirement filter using partial match")
    void shouldListVacancies_withRequirementFilter() throws Exception {
        createVacancy("Java Dev", VacancyStatus.OPEN, List.of("Java 17"));
        createVacancy("Python Dev", VacancyStatus.OPEN, List.of("Python 3"));

        ResponseEntity<String> response = get("/api/v1/vacancies?requirement=Java", adminToken);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        var body = parseJson(response);
        assertThat(body.size()).isEqualTo(1);
        assertThat(body.get(0).get("title").asText()).isEqualTo("Java Dev");
    }

    @Test
    @DisplayName("should get vacancy by id with requirements")
    void shouldGetVacancyById_withRequirements() throws Exception {
        Long id = createVacancy("Detailed", VacancyStatus.OPEN, List.of("Skill A", "Skill B"));

        ResponseEntity<String> response = get("/api/v1/vacancies/" + id, adminToken);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        var body = parseJson(response);
        assertThat(body.get("id").asLong()).isEqualTo(id);
        assertThat(body.get("requirements").size()).isEqualTo(2);
    }

    @Test
    @DisplayName("should update vacancy as admin")
    void shouldUpdateVacancy_asAdmin() throws Exception {
        Long id = createVacancy("Old Title", VacancyStatus.DRAFT, List.of("Old"));

        var update = new VacancyRequest("New Title", "Updated desc", List.of("New Skill"), VacancyStatus.OPEN);
        ResponseEntity<String> response = put("/api/v1/vacancies/" + id, update, adminToken);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        var body = parseJson(response);
        assertThat(body.get("title").asText()).isEqualTo("New Title");
        assertThat(body.get("status").asText()).isEqualTo("OPEN");
        assertThat(body.get("requirements").get(0).get("description").asText()).isEqualTo("New Skill");
    }

    @Test
    @DisplayName("should delete vacancy as admin returning 204")
    void shouldDeleteVacancy_asAdmin() {
        Long id = createVacancy("To Delete", VacancyStatus.OPEN, List.of());

        ResponseEntity<String> response = delete("/api/v1/vacancies/" + id, adminToken);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    @DisplayName("should return 404 when vacancy not found")
    void shouldReturn404_whenVacancyNotFound() {
        ResponseEntity<String> response = get("/api/v1/vacancies/99999", adminToken);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("should update vacancy status via PATCH as admin")
    void shouldUpdateVacancyStatus_asAdmin() throws Exception {
        // Arrange
        Long id = createVacancy("Backend Developer", VacancyStatus.DRAFT, List.of("Java 17"));
        var statusUpdate = new VacancyStatusRequest(VacancyStatus.CLOSED);

        // Act
        ResponseEntity<String> response = patch(
                "/api/v1/vacancies/" + id + "/status", statusUpdate, adminToken);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        var body = parseJson(response);
        assertThat(body.get("status").asText()).isEqualTo("CLOSED");
        assertThat(body.get("title").asText()).isEqualTo("Backend Developer");
        assertThat(body.get("requirements").size()).isEqualTo(1);
    }

    @Test
    @DisplayName("should reject status update without ADMIN role returning 403")
    void shouldRejectStatusUpdate_withoutAdminRole() {
        // Arrange
        Long id = createVacancy("Some Vacancy", VacancyStatus.OPEN, List.of());
        String userToken = loginAsUser();
        var statusUpdate = new VacancyStatusRequest(VacancyStatus.CLOSED);

        // Act
        ResponseEntity<String> response = patch(
                "/api/v1/vacancies/" + id + "/status", statusUpdate, userToken);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private Long createVacancy(String title, VacancyStatus status, List<String> requirements) {
        var request = new VacancyRequest(title, "Description for " + title, requirements, status);
        ResponseEntity<String> response = post("/api/v1/vacancies", request, adminToken);
        return parseJsonSilent(response).get("id").asLong();
    }

    private String loginAsUser() {
        var registerRequest = new RegisterRequest("Regular User", "user@test.com", "password123");
        restTemplate.postForEntity(url("/api/v1/auth/register"),
                new HttpEntity<>(registerRequest, jsonHeaders()), String.class);
        var loginRequest = new LoginRequest("user@test.com", "password123");
        ResponseEntity<TokenResponse> response = restTemplate.postForEntity(
                url("/api/v1/auth/login"),
                new HttpEntity<>(loginRequest, jsonHeaders()),
                TokenResponse.class);
        return response.getBody().token();
    }

    private ResponseEntity<String> post(String path, Object body, String token) {
        return exchange(HttpMethod.POST, path, body, token);
    }

    private ResponseEntity<String> get(String path, String token) {
        return exchange(HttpMethod.GET, path, null, token);
    }

    private ResponseEntity<String> put(String path, Object body, String token) {
        return exchange(HttpMethod.PUT, path, body, token);
    }

    private ResponseEntity<String> delete(String path, String token) {
        return exchange(HttpMethod.DELETE, path, null, token);
    }

    private ResponseEntity<String> patch(String path, Object body, String token) {
        return exchange(HttpMethod.PATCH, path, body, token);
    }

    private ResponseEntity<String> exchange(HttpMethod method, String path, Object body, String token) {
        HttpHeaders headers = jsonHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return restTemplate.exchange(url(path), method, new HttpEntity<>(body, headers), String.class);
    }

    private String loginAsAdmin() {
        var loginRequest = new LoginRequest("admin@pactosolucoes.com", "admin123");
        ResponseEntity<TokenResponse> response = restTemplate.postForEntity(
                url("/api/v1/auth/login"),
                new HttpEntity<>(loginRequest, jsonHeaders()),
                TokenResponse.class);
        return response.getBody().token();
    }

    private JsonNode parseJson(ResponseEntity<String> response) throws Exception {
        return objectMapper.readTree(response.getBody());
    }

    private JsonNode parseJsonSilent(ResponseEntity<String> response) {
        try {
            return objectMapper.readTree(response.getBody());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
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
