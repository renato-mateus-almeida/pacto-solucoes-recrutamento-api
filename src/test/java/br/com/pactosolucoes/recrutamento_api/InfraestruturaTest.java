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
    @DisplayName("Application context should load with all infrastructure configurations")
    void shouldLoadContext_withFullInfrastructure() {
        assertThat(context).isNotNull();
        assertThat(context.getBeanDefinitionCount()).isPositive();
    }

    @Test
    @DisplayName("Flyway should create 6 tables: users, vacancies, requirements, applications, notifications, evaluations")
    void shouldCreateTables_viaFlywayMigration() throws Exception {
        String[] expectedTables = {"users", "vacancies", "requirements",
            "applications", "notifications", "evaluations"};

        try (Connection conn = dataSource.getConnection();
             ResultSet rs = conn.getMetaData()
                 .getTables(null, "public", null, new String[]{"TABLE"})) {

            java.util.Set<String> actualTables = new java.util.HashSet<>();
            while (rs.next()) {
                actualTables.add(rs.getString("TABLE_NAME").toLowerCase());
            }

            for (String table : expectedTables) {
                assertThat(actualTables)
                    .as("Table '%s' should exist in the database", table)
                    .contains(table);
            }
        }
    }

    @Test
    @DisplayName("Migration V7 should insert admin user with ADMIN role")
    void shouldInsertAdminSeed_withAdminRole() {
        List<String> roles = jdbcTemplate.queryForList(
            "SELECT role FROM users WHERE email = ?",
            String.class,
            "admin@pactosolucoes.com"
        );

        assertThat(roles)
            .as("There should be exactly one user admin@pactosolucoes.com")
            .hasSize(1);
        assertThat(roles.getFirst())
            .as("Admin role should be ADMIN")
            .isEqualTo("ADMIN");
    }

    @Test
    @DisplayName("Admin password should be hashed with BCrypt (not plain text)")
    void shouldHaveHashedPassword_adminSeed() {
        List<String> passwords = jdbcTemplate.queryForList(
            "SELECT password FROM users WHERE email = ?",
            String.class,
            "admin@pactosolucoes.com"
        );

        assertThat(passwords).hasSize(1);
        String hash = passwords.getFirst();
        assertThat(hash)
            .as("Password should start with '$2a$' indicating BCrypt")
            .startsWith("$2a$");
        assertThat(hash)
            .as("BCrypt hash should have at least 60 characters")
            .hasSizeGreaterThanOrEqualTo(60);
    }

    @Test
    @DisplayName("Property spring.application.name should be configured")
    void shouldHaveApplicationName_configured() {
        String appName = context.getEnvironment()
            .getProperty("spring.application.name");

        assertThat(appName)
            .as("spring.application.name should be 'recrutamento-api'")
            .isEqualTo("recrutamento-api");
    }
}
