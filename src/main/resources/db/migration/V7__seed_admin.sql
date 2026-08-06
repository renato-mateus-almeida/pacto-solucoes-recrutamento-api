-- ===================================================================
-- V7: Seed — usuario administrador inicial
-- Senha: admin123 (BCrypt hash)
-- ===================================================================
INSERT INTO users (email, password, name, role, created_at, updated_at)
VALUES ('admin@pactosolucoes.com',
        '$2a$10$ihpuWq8EsMFbFgpSeNMeEOFeJ5z3fIQEUDFv/8KBrO4nlVtQqEyGS',
        'Administrador',
        'ADMIN',
        NOW(), NOW());
