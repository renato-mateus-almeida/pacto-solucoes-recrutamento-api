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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.DefaultResponseErrorHandler;
import org.springframework.web.client.RestTemplate;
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
        restTemplate = criarRestTemplateToleranteAErros();
        objectMapper = new ObjectMapper();
    }

    private static RestTemplate criarRestTemplateToleranteAErros() {
        RestTemplate restTemplate = new RestTemplate();
        restTemplate.setErrorHandler(new DefaultResponseErrorHandler() {
            @Override
            public boolean hasError(ClientHttpResponse response) {
                return false;
            }
        });
        return restTemplate;
    }

    @Test
    @DisplayName("deve registrar usuario com dados validos retornando 201 e role USER")
    void deveRegistrarUsuario_comDadosValidos() throws Exception {
        // Arrange
        var request = new RegisterRequest("Renato Mateus", "renato@teste.com", "senha123");
        var httpEntity = new HttpEntity<>(request, jsonHeaders());

        // Act
        ResponseEntity<String> response = restTemplate
                .exchange(url("/api/v1/auth/register"), HttpMethod.POST, httpEntity, String.class);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        var body = objectMapper.readTree(response.getBody());
        assertThat(body.get("id").asLong()).isPositive();
        assertThat(body.get("email").asText()).isEqualTo("renato@teste.com");
        assertThat(body.get("name").asText()).isEqualTo("Renato Mateus");
        assertThat(body.get("role").asText()).isEqualTo("USER");
    }

    @Test
    @DisplayName("deve rejeitar registro com email duplicado retornando 409")
    void deveRejeitarRegistro_comEmailDuplicado() {
        // Arrange: primeiro registro
        var request = new RegisterRequest("Renato Mateus", "dup@teste.com", "senha123");
        restTemplate.exchange(url("/api/v1/auth/register"), HttpMethod.POST,
                new HttpEntity<>(request, jsonHeaders()), String.class);

        // Act: segundo registro com mesmo email
        var duplicate = new RegisterRequest("Outro Nome", "dup@teste.com", "outra123");

        // Assert
        ResponseEntity<String> response = restTemplate
                .exchange(url("/api/v1/auth/register"), HttpMethod.POST,
                        new HttpEntity<>(duplicate, jsonHeaders()), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).contains("Email already registered");
    }

    @Test
    @DisplayName("deve rejeitar registro com campos em branco retornando 400")
    void deveRejeitarRegistro_comCamposInvalidos() {
        // Arrange
        var request = new RegisterRequest("", "invalido", "");

        // Act
        ResponseEntity<String> response = restTemplate
                .exchange(url("/api/v1/auth/register"), HttpMethod.POST,
                        new HttpEntity<>(request, jsonHeaders()), String.class);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("Validation failed");
    }

    @Test
    @DisplayName("deve autenticar com credenciais corretas retornando 200 e token JWT")
    void deveAutenticar_comCredenciaisCorretas() throws Exception {
        // Arrange: registra usuario primeiro
        var registerRequest = new RegisterRequest("Login Test", "login@teste.com", "senha123");
        restTemplate.exchange(url("/api/v1/auth/register"), HttpMethod.POST,
                new HttpEntity<>(registerRequest, jsonHeaders()), String.class);

        // Act
        var loginRequest = new LoginRequest("login@teste.com", "senha123");

        // Assert
        ResponseEntity<String> response = restTemplate
                .exchange(url("/api/v1/auth/login"), HttpMethod.POST,
                        new HttpEntity<>(loginRequest, jsonHeaders()), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        var body = objectMapper.readTree(response.getBody());
        assertThat(body.get("token").asText()).isNotBlank();
        assertThat(body.get("name").asText()).isEqualTo("Login Test");
        assertThat(body.get("role").asText()).isEqualTo("USER");
    }

    @Test
    @DisplayName("deve rejeitar login com senha incorreta retornando 401")
    void deveRejeitarLogin_comSenhaIncorreta() {
        // Arrange: registra usuario primeiro
        var registerRequest = new RegisterRequest("Wrong Pass", "wrong@teste.com", "senha123");
        restTemplate.exchange(url("/api/v1/auth/register"), HttpMethod.POST,
                new HttpEntity<>(registerRequest, jsonHeaders()), String.class);

        // Act
        var loginRequest = new LoginRequest("wrong@teste.com", "senha_errada");

        // Assert
        ResponseEntity<String> response = restTemplate
                .exchange(url("/api/v1/auth/login"), HttpMethod.POST,
                        new HttpEntity<>(loginRequest, jsonHeaders()), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        // Spring Security suprime o corpo em respostas 401 — validamos apenas o status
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
