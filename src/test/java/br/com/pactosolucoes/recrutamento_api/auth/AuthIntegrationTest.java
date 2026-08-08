package br.com.pactosolucoes.recrutamento_api.auth;

import br.com.pactosolucoes.recrutamento_api.TestcontainersConfiguration;
import br.com.pactosolucoes.recrutamento_api.user.UserRole;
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
        String testEmail = "login@teste.com";
        String testPassword = "senha123";
        String testUserName = "Test User";

        registerUser(new RegisterRequest(testUserName, testEmail, testPassword));

        ResponseEntity<String> response = loginUser(new LoginRequest(testEmail, testPassword));

        assertStatus(response, HttpStatus.OK);
        var body = parseJson(response);
        assertThat(body.get("token").asText()).isNotBlank();
        assertThat(body.get("name").asText()).isEqualTo(testUserName);
        assertThat(body.get("role").asText()).isEqualTo(UserRole.USER.toString());
    }

    @Test
    @DisplayName("should reject login with wrong password returning 401")
    void shouldRejectLogin_withWrongPassword() {

        ResponseEntity<String> registerResponse = registerUser(new RegisterRequest("Test User", "wrong@teste.com", "senha123"));
        assertStatus(registerResponse, HttpStatus.CREATED);

        ResponseEntity<String> loginResponse = loginUser(new LoginRequest("wrong@teste.com", "wrong_password"));

        assertStatus(loginResponse, HttpStatus.UNAUTHORIZED);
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
