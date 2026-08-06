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
        restTemplate = criarRestTemplateToleranteAErros();
        objectMapper = new ObjectMapper();
    }

    // -------------------------------------------------------------------------
    // Testes
    // -------------------------------------------------------------------------

    @Test
    @DisplayName("deve registrar usuario com dados validos retornando 201 e role USER")
    void deveRegistrarUsuario_comDadosValidos() throws Exception {

        ResponseEntity<String> response = registrarUsuario(new RegisterRequest("Renato Mateus", "renato@teste.com", "senha123"));
        assertStatus(response, HttpStatus.CREATED);

        var body = parseJson(response);
        assertThat(body.get("id").asLong()).isPositive();
        assertThat(body.get("email").asText()).isEqualTo("renato@teste.com");
        assertThat(body.get("name").asText()).isEqualTo("Renato Mateus");
        assertThat(body.get("role").asText()).isEqualTo("USER");
    }

    @Test
    @DisplayName("deve rejeitar registro com email duplicado retornando 409")
    void deveRejeitarRegistro_comEmailDuplicado() {

        registrarUsuario(new RegisterRequest("Test User", "dup@teste.com", "senha123"));
        ResponseEntity<String> response = registrarUsuario(new RegisterRequest("Test User", "dup@teste.com", "senha123"));

        assertStatus(response, HttpStatus.CONFLICT);
        assertThat(response.getBody()).contains("Email already registered");
    }

    @Test
    @DisplayName("deve rejeitar registro com campos em branco retornando 400")
    void deveRejeitarRegistro_comCamposInvalidos() {
        ResponseEntity<String> response = registrarUsuario(new RegisterRequest("", "invalido", ""));

        assertStatus(response, HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("Validation failed");
    }

    @Test
    @DisplayName("deve autenticar com credenciais corretas retornando 200 e token JWT")
    void deveAutenticar_comCredenciaisCorretas() throws Exception {
        registrarUsuario(new RegisterRequest("Test User", "login@teste.com", "senha123"));

        ResponseEntity<String> response = logarUsuario(new LoginRequest("login@teste.com", "senha123"));

        assertStatus(response, HttpStatus.OK);
        var body = parseJson(response);
        assertThat(body.get("token").asText()).isNotBlank();
        assertThat(body.get("name").asText()).isEqualTo("Test User");
        assertThat(body.get("role").asText()).isEqualTo("USER");
    }

    @Test
    @DisplayName("deve rejeitar login com senha incorreta retornando 401")
    void deveRejeitarLogin_comSenhaIncorreta() {

        ResponseEntity<String> registerResponse = registrarUsuario(new RegisterRequest("Test User", "wrong@teste.com", "senha123"));
        assertStatus(registerResponse, HttpStatus.CREATED);

        ResponseEntity<String> loginResponse = logarUsuario(new LoginRequest("wrong@teste.com", "senha_errada"));

        assertStatus(loginResponse, HttpStatus.UNAUTHORIZED);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private ResponseEntity<String> post(String path, Object body) {
        return restTemplate.exchange(
                url(path), HttpMethod.POST, new HttpEntity<>(body, jsonHeaders()), String.class);
    }

    private ResponseEntity<String> registrarUsuario(RegisterRequest userRequest) {
        return post("/api/v1/auth/register", userRequest);
    }

    private ResponseEntity<String> logarUsuario(LoginRequest loginRequest) {
        return post("/api/v1/auth/login", loginRequest);
    }

    private void assertStatus(ResponseEntity<String> response, HttpStatus expected) {
        assertThat(response.getStatusCode()).isEqualTo(expected);
    }

    private JsonNode parseJson(ResponseEntity<String> response) throws Exception {
        return objectMapper.readTree(response.getBody());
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

    private String url(String path) {
        return "http://localhost:" + port + path;
    }

    private HttpHeaders jsonHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }
}
