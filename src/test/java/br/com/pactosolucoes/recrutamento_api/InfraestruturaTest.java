package br.com.pactosolucoes.recrutamento_api;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Testes de infraestrutura para a Fase 0.
 * Valida que o contexto sobe, Flyway executa migrations,
 * tabelas sao criadas e admin seed e inserido.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@ActiveProfiles("test")
class InfraestruturaTest {

    @Autowired
    private ApplicationContext context;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("Contexto da aplicacao deve carregar com todas as configuracoes de infraestrutura")
    void deveCarregarContexto_comInfraestruturaCompleta() {
        // Arrange: nada — o contexto ja foi carregado pelo SpringBootTest
        // Act & Assert: contexto nao e nulo
        assertThat(context).isNotNull();
        assertThat(context.getBeanDefinitionCount()).isPositive();
    }

    @Test
    @DisplayName("Flyway deve criar 6 tabelas: users, vacancies, requirements, applications, notifications, evaluations")
    void deveCriarTabelas_viaFlywayMigration() throws Exception {
        // Arrange
        // Act
        String[] expectedTables = {"users", "vacancies", "requirements",
            "applications", "notifications", "evaluations"};

        // Assert: cada tabela deve existir
        try (Connection conn = dataSource.getConnection();
             ResultSet rs = conn.getMetaData()
                 .getTables(null, "public", null, new String[]{"TABLE"})) {

            java.util.Set<String> actualTables = new java.util.HashSet<>();
            while (rs.next()) {
                actualTables.add(rs.getString("TABLE_NAME").toLowerCase());
            }

            for (String table : expectedTables) {
                assertThat(actualTables)
                    .as("Tabela '%s' deve existir no banco de dados", table)
                    .contains(table);
            }
        }
    }

    @Test
    @DisplayName("Migration V7 deve inserir usuario admin com role ADMIN")
    void deveInserirAdminSeed_comRoleAdmin() {
        // Arrange
        // Act
        List<String> roles = jdbcTemplate.queryForList(
            "SELECT role FROM users WHERE email = ?",
            String.class,
            "admin@pactosolucoes.com"
        );

        // Assert
        assertThat(roles)
            .as("Deve existir exatamente um usuario admin@pactosolucoes.com")
            .hasSize(1);
        assertThat(roles.getFirst())
            .as("Role do admin deve ser ADMIN")
            .isEqualTo("ADMIN");
    }

    @Test
    @DisplayName("Senha do admin deve estar hasheada com BCrypt (nao plain text)")
    void deveTerSenhaHashada_adminSeed() {
        // Arrange
        // Act
        List<String> passwords = jdbcTemplate.queryForList(
            "SELECT password FROM users WHERE email = ?",
            String.class,
            "admin@pactosolucoes.com"
        );

        // Assert
        assertThat(passwords).hasSize(1);
        String hash = passwords.getFirst();
        assertThat(hash)
            .as("Senha deve comecar com '$2a$' indicando BCrypt")
            .startsWith("$2a$");
        assertThat(hash)
            .as("Hash BCrypt deve ter pelo menos 60 caracteres")
            .hasSizeGreaterThanOrEqualTo(60);
    }

    @Test
    @DisplayName("Propriedade spring.application.name deve estar configurada")
    void deveTerApplicationName_configurado() {
        // Arrange & Act
        String appName = context.getEnvironment()
            .getProperty("spring.application.name");

        // Assert
        assertThat(appName)
            .as("spring.application.name deve ser 'recrutamento-api'")
            .isEqualTo("recrutamento-api");
    }
}
