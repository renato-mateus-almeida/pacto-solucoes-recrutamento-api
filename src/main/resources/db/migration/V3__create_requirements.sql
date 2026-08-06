-- ===================================================================
-- V3: Requirements (requisitos da vaga)
-- ===================================================================
CREATE TABLE requirements (
    id              BIGSERIAL       PRIMARY KEY,
    vacancy_id      BIGINT          NOT NULL REFERENCES vacancies (id) ON DELETE CASCADE,
    description     VARCHAR(255)    NOT NULL
);
