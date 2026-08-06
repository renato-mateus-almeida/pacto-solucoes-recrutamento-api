-- ===================================================================
-- V2: Vacancies (vagas)
-- ===================================================================
CREATE TABLE vacancies (
    id              BIGSERIAL       PRIMARY KEY,
    title           VARCHAR(255)    NOT NULL,
    description     TEXT,
    status          VARCHAR(50)     NOT NULL,
    created_by      BIGINT          NOT NULL REFERENCES users (id),
    created_at      TIMESTAMP       NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP       NOT NULL DEFAULT NOW()
);
