-- ===================================================================
-- V6: Evaluations (avaliacoes de candidatos)
-- ===================================================================
CREATE TABLE evaluations (
    id              BIGSERIAL       PRIMARY KEY,
    application_id  BIGINT          NOT NULL UNIQUE REFERENCES applications (id),
    evaluator_id    BIGINT          NOT NULL REFERENCES users (id),
    score           INT             NOT NULL,
    feedback        TEXT,
    created_at      TIMESTAMP       NOT NULL DEFAULT NOW()
);
