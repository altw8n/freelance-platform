ALTER TABLE tasks
    ADD COLUMN pricing_type VARCHAR(16) NOT NULL DEFAULT 'FIXED',
    ADD COLUMN hourly_min INTEGER,
    ADD COLUMN hourly_max INTEGER,
    ADD COLUMN category VARCHAR(20),
    ADD COLUMN experience_level VARCHAR(16),
    ADD COLUMN estimated_days INTEGER,
    ADD COLUMN published_at TIMESTAMPTZ,
    ADD COLUMN publication_version INTEGER NOT NULL DEFAULT 0;

UPDATE tasks SET publication_version = 1 WHERE status <> 'DRAFT';

ALTER TABLE tasks
    DROP CONSTRAINT tasks_budget_check,
    ADD CONSTRAINT tasks_budget_check CHECK (
        (pricing_type = 'FIXED' AND hourly_min IS NULL AND hourly_max IS NULL AND (
            (budget_type = 'FIXED' AND budget_amount IS NOT NULL AND budget_amount > 0)
            OR (budget_type IN ('UNSPECIFIED', 'OPEN_TO_OFFERS') AND budget_amount IS NULL)
        ))
        OR (pricing_type = 'HOURLY' AND budget_amount IS NULL AND (
            (budget_type = 'OPEN_TO_OFFERS' AND hourly_min IS NULL AND hourly_max IS NULL)
            OR (budget_type = 'HOURLY_RANGE' AND hourly_min IS NOT NULL AND hourly_min > 0
                AND hourly_max IS NOT NULL AND hourly_max >= hourly_min)
            OR (budget_type = 'UNSPECIFIED' AND (hourly_min IS NULL OR hourly_min > 0)
                AND (hourly_max IS NULL OR hourly_max > 0) AND (hourly_min IS NULL OR hourly_max IS NULL))
        ))
    ),
    ADD CONSTRAINT tasks_category_check CHECK (category IN ('WEBSITES', 'BOTS', 'AUTOMATION')),
    ADD CONSTRAINT tasks_experience_level_check CHECK (experience_level IN ('ENTRY', 'INTERMEDIATE', 'EXPERT')),
    ADD CONSTRAINT tasks_estimated_days_check CHECK (estimated_days BETWEEN 1 AND 3650);

CREATE INDEX tasks_open_feed_idx
    ON tasks ((COALESCE(published_at, TIMESTAMPTZ '1970-01-01 00:00:00+00')) DESC, id DESC)
    WHERE status = 'OPEN';

ALTER TABLE task_applications
    ADD COLUMN pricing_type VARCHAR(16) NOT NULL DEFAULT 'FIXED',
    ADD CONSTRAINT task_applications_pricing_type_check CHECK (pricing_type IN ('FIXED', 'HOURLY'));
