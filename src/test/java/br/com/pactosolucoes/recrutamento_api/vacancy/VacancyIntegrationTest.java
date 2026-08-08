package br.com.pactosolucoes.recrutamento_api.vacancy;

import br.com.pactosolucoes.recrutamento_api.TestcontainersConfiguration;
import br.com.pactosolucoes.recrutamento_api.application.ApplicationRepository;
import br.com.pactosolucoes.recrutamento_api.application.ApplicationRequest;
import br.com.pactosolucoes.recrutamento_api.application.ApplicationStatus;
import br.com.pactosolucoes.recrutamento_api.application.ApplicationStatusRequest;
import br.com.pactosolucoes.recrutamento_api.auth.LoginRequest;
import br.com.pactosolucoes.recrutamento_api.auth.RegisterRequest;
import br.com.pactosolucoes.recrutamento_api.auth.TokenResponse;
import br.com.pactosolucoes.recrutamento_api.evaluation.EvaluationRepository;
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
class VacancyIntegrationTest {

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
    @DisplayName("should create vacancy with valid data returning 201")
    void shouldCreateVacancy_withValidData() throws Exception {

        VacancyRequest request = new VacancyRequest("Backend Developer",
                "Work with Java and Spring Boot",
                List.of("Java 8+", "Spring Boot", "PostgreSQL"),
                VacancyStatus.OPEN);

        ResponseEntity<String> response = createVacancy(request, adminToken);

        assertStatus(response, HttpStatus.CREATED);

        JsonNode body = parseJson(response);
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
        VacancyRequest request = new VacancyRequest("Title", "Desc", List.of(), VacancyStatus.OPEN);

        ResponseEntity<String> response = createVacancy(request, userToken);

        assertStatus(response, HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("should list vacancies with status filter")
    void shouldListVacancies_withStatusFilter() throws Exception {

        seedVacancy("Open Java", VacancyStatus.OPEN, List.of("Java"));
        seedVacancy("Closed Python", VacancyStatus.CLOSED, List.of("Python"));

        ResponseEntity<String> response = listVacancies("?status=OPEN", adminToken);

        assertStatus(response, HttpStatus.OK);

        JsonNode body = parseJson(response);
        assertThat(body.size()).isEqualTo(1);
        assertThat(body.get(0).get("title").asText()).isEqualTo("Open Java");
    }

    @Test
    @DisplayName("should list vacancies with search filtering by requirement using partial match")
    void shouldListVacancies_withSearch_byRequirement() throws Exception {

        seedVacancy("Java Dev", VacancyStatus.OPEN, List.of("Java 17"));
        seedVacancy("Python Dev", VacancyStatus.OPEN, List.of("Python 3"));

        ResponseEntity<String> response = listVacancies("?search=Java", adminToken);

        assertStatus(response, HttpStatus.OK);

        JsonNode body = parseJson(response);
        assertThat(body.size()).isEqualTo(1);
        assertThat(body.get(0).get("title").asText()).isEqualTo("Java Dev");
    }

    @Test
    @DisplayName("should list vacancies with search filtering by title using partial match")
    void shouldListVacancies_withSearch_byTitle() throws Exception {

        seedVacancy("Backend Developer", VacancyStatus.OPEN, List.of("Java"));
        seedVacancy("Frontend Developer", VacancyStatus.OPEN, List.of("React"));

        ResponseEntity<String> response = listVacancies("?search=backend", adminToken);

        assertStatus(response, HttpStatus.OK);

        JsonNode body = parseJson(response);
        assertThat(body.size()).isEqualTo(1);
        assertThat(body.get(0).get("title").asText()).isEqualTo("Backend Developer");
    }

    @Test
    @DisplayName("should list vacancies with search filtering by description using partial match")
    void shouldListVacancies_withSearch_byDescription() throws Exception {

        seedVacancy("DevOps Engineer", VacancyStatus.OPEN, "Experience with Docker and Kubernetes", List.of("Docker"));
        seedVacancy("QA Analyst", VacancyStatus.OPEN, "Manual and automated testing", List.of("Selenium"));

        ResponseEntity<String> response = listVacancies("?search=kubernetes", adminToken);

        assertStatus(response, HttpStatus.OK);

        JsonNode body = parseJson(response);
        assertThat(body.size()).isEqualTo(1);
        assertThat(body.get(0).get("title").asText()).isEqualTo("DevOps Engineer");
    }

    @Test
    @DisplayName("should find vacancy when keyword matches title partially (e.g. %ja% finds Java)")
    void shouldFindVacancy_withPartialTitleMatch() throws Exception {

        seedVacancy("Java Specialist", VacancyStatus.OPEN, List.of("Spring"));
        seedVacancy("JavaScript Developer", VacancyStatus.OPEN, List.of("React"));

        ResponseEntity<String> response = listVacancies("?search=ja", adminToken);

        assertStatus(response, HttpStatus.OK);

        JsonNode body = parseJson(response);
        assertThat(body.size()).isEqualTo(2);
    }

    @Test
    @DisplayName("should combine search and status filters")
    void shouldCombineSearchAndStatusFilters() throws Exception {

        seedVacancy("Open Java", VacancyStatus.OPEN, List.of("Java"));
        seedVacancy("Closed Java", VacancyStatus.CLOSED, List.of("Java"));

        ResponseEntity<String> response = listVacancies("?status=OPEN&search=Java", adminToken);

        assertStatus(response, HttpStatus.OK);

        JsonNode body = parseJson(response);
        assertThat(body.size()).isEqualTo(1);
        assertThat(body.get(0).get("title").asText()).isEqualTo("Open Java");
    }

    @Test
    @DisplayName("should return empty array when search keyword matches nothing")
    void shouldReturnEmptyArray_whenSearchMatchesNothing() throws Exception {

        seedVacancy("Java Dev", VacancyStatus.OPEN, List.of("Java"));

        ResponseEntity<String> response = listVacancies("?search=COBOL", adminToken);

        assertStatus(response, HttpStatus.OK);

        JsonNode body = parseJson(response);
        assertThat(body.isArray()).isTrue();
        assertThat(body.size()).isEqualTo(0);
    }

    @Test
    @DisplayName("should order vacancies by status OPEN first, CLOSED last when no status filter")
    void shouldOrderVacanciesByStatus_whenNoStatusFilter() throws Exception {

        seedVacancy("Closed Python", VacancyStatus.CLOSED, List.of("Python"));
        seedVacancy("Draft Ruby", VacancyStatus.DRAFT, List.of("Ruby"));
        seedVacancy("Open Java", VacancyStatus.OPEN, List.of("Java"));

        ResponseEntity<String> response = listVacancies("", adminToken);

        assertStatus(response, HttpStatus.OK);

        JsonNode body = parseJson(response);
        assertThat(body.size()).isEqualTo(3);
        assertThat(body.get(0).get("status").asText()).isEqualTo("OPEN");
        assertThat(body.get(1).get("status").asText()).isEqualTo("DRAFT");
        assertThat(body.get(2).get("status").asText()).isEqualTo("CLOSED");
    }

    @Test
    @DisplayName("should get vacancy by id with requirements")
    void shouldGetVacancyById_withRequirements() throws Exception {

        Long id = seedVacancy("Detailed", VacancyStatus.OPEN, List.of("Skill A", "Skill B"));

        ResponseEntity<String> response = getVacancy(id, adminToken);

        assertStatus(response, HttpStatus.OK);

        JsonNode body = parseJson(response);
        assertThat(body.get("id").asLong()).isEqualTo(id);
        assertThat(body.get("requirements").size()).isEqualTo(2);
    }

    @Test
    @DisplayName("should update vacancy as admin")
    void shouldUpdateVacancy_asAdmin() throws Exception {

        Long id = seedVacancy("Old Title", VacancyStatus.DRAFT, List.of("Old"));

        VacancyRequest update = new VacancyRequest("New Title", "Updated desc", List.of("New Skill"), VacancyStatus.OPEN);
        ResponseEntity<String> response = updateVacancy(id, update, adminToken);

        assertStatus(response, HttpStatus.OK);

        JsonNode body = parseJson(response);
        assertThat(body.get("title").asText()).isEqualTo("New Title");
        assertThat(body.get("status").asText()).isEqualTo("OPEN");
        assertThat(body.get("requirements").get(0).get("description").asText()).isEqualTo("New Skill");
    }

    @Test
    @DisplayName("should delete vacancy as admin returning 204")
    void shouldDeleteVacancy_asAdmin() {

        Long id = seedVacancy("To Delete", VacancyStatus.OPEN, List.of());

        ResponseEntity<String> response = deleteVacancy(id, adminToken);

        assertStatus(response, HttpStatus.NO_CONTENT);
    }

    @Test
    @DisplayName("should return 409 when deleting vacancy with existing applications")
    void shouldReturn409_whenDeletingVacancyWithApplications() {

        Long vacancyId = seedVacancy("Popular Vacancy", VacancyStatus.OPEN, List.of("Java"));
        String userToken = loginAsUser();
        applyToVacancy(userToken, vacancyId);

        ResponseEntity<String> response = deleteVacancy(vacancyId, adminToken);

        assertStatus(response, HttpStatus.CONFLICT);
        assertThat(response.getBody()).contains("Close the vacancy instead");
    }

    @Test
    @DisplayName("should reject pending and in-review applications when vacancy is closed")
    void shouldRejectApplications_whenVacancyClosed() throws Exception {

        Long vacancyId = seedVacancy("Closable Vacancy", VacancyStatus.OPEN, List.of("Java"));
        String userA = loginAsUser();
        String userB = loginAsUser();
        String userC = loginAsUser();

        Long appA = applyToVacancy(userA, vacancyId); // PENDING
        Long appB = applyToVacancy(userB, vacancyId); // PENDING -> IN_REVIEW
        Long appC = applyToVacancy(userC, vacancyId); // PENDING -> IN_REVIEW -> APPROVED

        updateApplicationStatus(appB, ApplicationStatus.IN_REVIEW);
        updateApplicationStatus(appC, ApplicationStatus.IN_REVIEW);
        updateApplicationStatus(appC, ApplicationStatus.APPROVED);

        VacancyStatusRequest closeRequest = new VacancyStatusRequest(VacancyStatus.CLOSED);
        ResponseEntity<String> response = updateVacancyStatus(vacancyId, closeRequest, adminToken);

        assertStatus(response, HttpStatus.OK);

        JsonNode body = parseJson(response);
        assertThat(body.get("status").asText()).isEqualTo("CLOSED");

        // PENDING → REJECTED
        assertThat(applicationRepository.findById(appA).orElseThrow().getStatus())
                .isEqualTo(ApplicationStatus.REJECTED);

        // IN_REVIEW → REJECTED
        assertThat(applicationRepository.findById(appB).orElseThrow().getStatus())
                .isEqualTo(ApplicationStatus.REJECTED);

        // APPROVED mantido
        assertThat(applicationRepository.findById(appC).orElseThrow().getStatus())
                .isEqualTo(ApplicationStatus.APPROVED);
    }

    @Test
    @DisplayName("should return 404 when vacancy not found")
    void shouldReturn404_whenVacancyNotFound() {

        ResponseEntity<String> response = getVacancy(99999L, adminToken);

        assertStatus(response, HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("should update vacancy status via PATCH as admin")
    void shouldUpdateVacancyStatus_asAdmin() throws Exception {

        Long id = seedVacancy("Backend Developer", VacancyStatus.DRAFT, List.of("Java 17"));
        VacancyStatusRequest statusUpdate = new VacancyStatusRequest(VacancyStatus.CLOSED);

        ResponseEntity<String> response = updateVacancyStatus(id, statusUpdate, adminToken);

        assertStatus(response, HttpStatus.OK);

        JsonNode body = parseJson(response);
        assertThat(body.get("status").asText()).isEqualTo("CLOSED");
        assertThat(body.get("title").asText()).isEqualTo("Backend Developer");
        assertThat(body.get("requirements").size()).isEqualTo(1);
    }

    @Test
    @DisplayName("should reject status update without ADMIN role returning 403")
    void shouldRejectStatusUpdate_withoutAdminRole() {

        Long id = seedVacancy("Some Vacancy", VacancyStatus.OPEN, List.of());
        String userToken = loginAsUser();
        VacancyStatusRequest statusUpdate = new VacancyStatusRequest(VacancyStatus.CLOSED);

        ResponseEntity<String> response = updateVacancyStatus(id, statusUpdate, userToken);

        assertStatus(response, HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("should list applications by vacancy as admin returning 200 with applications")
    void shouldListApplicationsByVacancy_asAdmin() throws Exception {

        Long vacancyId = seedVacancy("Backend Developer", VacancyStatus.OPEN, List.of("Java"));
        String userToken = loginAsUser();
        applyToVacancy(userToken, vacancyId);

        String userBToken = loginAsUser();
        applyToVacancy(userBToken, vacancyId);

        ResponseEntity<String> response = getVacancyApplications(vacancyId, adminToken);

        assertStatus(response, HttpStatus.OK);

        JsonNode body = parseJson(response);
        assertThat(body.size()).isEqualTo(2);
        assertThat(body.get(0).get("candidate").get("name").asText()).isNotBlank();
        assertThat(body.get(0).get("status").asText()).isEqualTo("PENDING");
        assertThat(body.get(0).get("vacancy").get("id").asLong()).isEqualTo(vacancyId);
    }

    @Test
    @DisplayName("should return empty array when vacancy has no applications")
    void shouldReturnEmptyArray_whenVacancyHasNoApplications() throws Exception {

        Long vacancyId = seedVacancy("Empty Vacancy", VacancyStatus.OPEN, List.of());

        ResponseEntity<String> response = getVacancyApplications(vacancyId, adminToken);

        assertStatus(response, HttpStatus.OK);

        JsonNode body = parseJson(response);
        assertThat(body.isArray()).isTrue();
        assertThat(body.size()).isEqualTo(0);
    }

    @Test
    @DisplayName("should return 404 when listing applications for non-existent vacancy")
    void shouldReturn404_whenListingApplicationsForNonExistentVacancy() {

        ResponseEntity<String> response = getVacancyApplications(99999L, adminToken);

        assertStatus(response, HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("should reject listing applications by vacancy without ADMIN role returning 403")
    void shouldRejectListingApplicationsByVacancy_withoutAdminRole() {

        Long vacancyId = seedVacancy("Secret Vacancy", VacancyStatus.OPEN, List.of());
        String userToken = loginAsUser();

        ResponseEntity<String> response = getVacancyApplications(vacancyId, userToken);

        assertStatus(response, HttpStatus.FORBIDDEN);
    }

    // -------------------------------------------------------------------------
    // Domain helpers
    // -------------------------------------------------------------------------

    private ResponseEntity<String> createVacancy(VacancyRequest request, String token) {
        return post("/api/v1/vacancies", request, token);
    }

    private ResponseEntity<String> listVacancies(String query, String token) {
        return get("/api/v1/vacancies" + query, token);
    }

    private ResponseEntity<String> getVacancy(Long id, String token) {
        return get("/api/v1/vacancies/" + id, token);
    }

    private ResponseEntity<String> updateVacancy(Long id, VacancyRequest request, String token) {
        return put("/api/v1/vacancies/" + id, request, token);
    }

    private ResponseEntity<String> deleteVacancy(Long id, String token) {
        return delete("/api/v1/vacancies/" + id, token);
    }

    private ResponseEntity<String> updateVacancyStatus(Long id, VacancyStatusRequest request, String token) {
        return patch("/api/v1/vacancies/" + id + "/status", request, token);
    }

    private ResponseEntity<String> getVacancyApplications(Long id, String token) {
        return get("/api/v1/vacancies/" + id + "/applications", token);
    }

    private Long seedVacancy(String title, VacancyStatus status, List<String> requirements) {
        VacancyRequest request = new VacancyRequest(title, "Description for " + title, requirements, status);
        ResponseEntity<String> response = createVacancy(request, adminToken);
        try {
            return objectMapper.readTree(response.getBody()).get("id").asLong();
        } catch (Exception e) {
            throw new RuntimeException("Failed to parse vacancy ID", e);
        }
    }

    private Long seedVacancy(String title, VacancyStatus status, String description, List<String> requirements) {
        VacancyRequest request = new VacancyRequest(title, description, requirements, status);
        ResponseEntity<String> response = createVacancy(request, adminToken);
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

    private ResponseEntity<String> put(String path, Object body, String token) {
        HttpHeaders headers = jsonHeaders();
        headers.setBearerAuth(token);
        return restTemplate.exchange(url(path), HttpMethod.PUT, new HttpEntity<>(body, headers), String.class);
    }

    private ResponseEntity<String> delete(String path, String token) {
        HttpHeaders headers = jsonHeaders();
        headers.setBearerAuth(token);
        return restTemplate.exchange(url(path), HttpMethod.DELETE, new HttpEntity<>(headers), String.class);
    }

    private ResponseEntity<String> patch(String path, Object body, String token) {
        HttpHeaders headers = jsonHeaders();
        headers.setBearerAuth(token);
        return restTemplate.exchange(url(path), HttpMethod.PATCH, new HttpEntity<>(body, headers), String.class);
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
