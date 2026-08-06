package br.com.pactosolucoes.recrutamento_api.auth;

import br.com.pactosolucoes.recrutamento_api.TestcontainersConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("deve registrar usuario com dados validos retornando 201 e role USER")
    void deveRegistrarUsuario_comDadosValidos() throws Exception {
        // Arrange
        var request = new RegisterRequest("Renato Mateus", "renato@teste.com", "senha123");

        // Act & Assert
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.email").value("renato@teste.com"))
                .andExpect(jsonPath("$.name").value("Renato Mateus"))
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    @DisplayName("deve rejeitar registro com email duplicado retornando 409")
    void deveRejeitarRegistro_comEmailDuplicado() throws Exception {
        // Arrange: primeiro registro
        var request = new RegisterRequest("Renato Mateus", "dup@teste.com", "senha123");
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)));

        // Act: segundo registro com mesmo email
        var duplicate = new RegisterRequest("Outro Nome", "dup@teste.com", "outra123");

        // Assert
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicate)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Email already registered"));
    }

    @Test
    @DisplayName("deve rejeitar registro com campos em branco retornando 400")
    void deveRejeitarRegistro_comCamposInvalidos() throws Exception {
        // Arrange
        var request = new RegisterRequest("", "invalido", "");

        // Act & Assert
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Validation failed"))
                .andExpect(jsonPath("$.fields").isArray());
    }

    @Test
    @DisplayName("deve autenticar com credenciais corretas retornando 200 e token JWT")
    void deveAutenticar_comCredenciaisCorretas() throws Exception {
        // Arrange: registra usuario primeiro
        var registerRequest = new RegisterRequest("Login Test", "login@teste.com", "senha123");
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(registerRequest)));

        // Act
        var loginRequest = new LoginRequest("login@teste.com", "senha123");

        // Assert
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.name").value("Login Test"))
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    @DisplayName("deve rejeitar login com senha incorreta retornando 401")
    void deveRejeitarLogin_comSenhaIncorreta() throws Exception {
        // Arrange: registra usuario primeiro
        var registerRequest = new RegisterRequest("Wrong Pass", "wrong@teste.com", "senha123");
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(registerRequest)));

        // Act
        var loginRequest = new LoginRequest("wrong@teste.com", "senha_errada");

        // Assert
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Invalid credentials"));
    }
}
