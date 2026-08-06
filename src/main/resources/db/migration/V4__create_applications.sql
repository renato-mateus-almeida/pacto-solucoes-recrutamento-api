-- ===================================================================
-- V4: Applications (candidaturas)
-- ===================================================================
CREATE TABLE applications (
    id              BIGSERIAL       PRIMARY KEY,
    candidate_id    BIGINT          NOT NULL REFERENCES users (id),
    vacancy_id      BIGINT          NOT NULL REFERENCES vacancies (id),
    status          VARCHAR(50)     NOT NULL,
    applied_at      TIMESTAMP       NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP       NOT NULL DEFAULT NOW(),
    UNIQUE (candidate_id, vacancy_id)
);
