-- ===================================================================
-- V7: Seed — usuario administrador inicial
-- Senha: admin123 (BCrypt hash)
-- ===================================================================
INSERT INTO users (email, password, name, role, created_at, updated_at)
VALUES ('admin@pactosolucoes.com',
        '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy',
        'Administrador',
        'ADMIN',
        NOW(), NOW());
