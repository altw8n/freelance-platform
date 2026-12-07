ALTER TABLE task_applications
    ALTER COLUMN duration_days DROP NOT NULL,
    DROP CONSTRAINT task_applications_terms_check,
    ADD COLUMN created_at TIMESTAMPTZ,
    ADD COLUMN closure_reason VARCHAR(16);

ALTER TABLE task_applications
    ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP,
    ADD CONSTRAINT task_applications_terms_check CHECK (char_length(terms) BETWEEN 1 AND 10000),
    ADD CONSTRAINT task_applications_new_proposal_check CHECK (
        created_at IS NULL OR (char_length(terms) >= 40 AND (duration_days IS NULL OR duration_days <= 3650))
    ),
    ADD CONSTRAINT task_applications_closure_reason_check CHECK (closure_reason IN ('WITHDRAWN', 'DECLINED'));

CREATE INDEX task_applications_freelancer_recent_idx
    ON task_applications (freelancer_id, created_at DESC NULLS LAST, id DESC);
