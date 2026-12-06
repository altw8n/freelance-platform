ALTER TABLE tasks
    ADD COLUMN budget_type VARCHAR(32) NOT NULL DEFAULT 'UNSPECIFIED',
    ADD COLUMN budget_amount INTEGER,
    ADD CONSTRAINT tasks_budget_check CHECK (
        (budget_type = 'FIXED' AND budget_amount IS NOT NULL AND budget_amount > 0)
        OR (budget_type IN ('UNSPECIFIED', 'OPEN_TO_OFFERS') AND budget_amount IS NULL)
    );
