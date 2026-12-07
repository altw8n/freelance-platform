ALTER TABLE tasks
    DROP CONSTRAINT tasks_status_check,
    DROP CONSTRAINT tasks_selected_application_requires_publication;

UPDATE tasks
SET status = CASE WHEN selected_application_id IS NULL THEN 'OPEN' ELSE 'AGREEMENT' END
WHERE status = 'PUBLISHED';

ALTER TABLE tasks
    ADD CONSTRAINT tasks_status_check
        CHECK (status IN ('DRAFT', 'OPEN', 'AGREEMENT', 'IN_PROGRESS', 'REVIEW', 'COMPLETED', 'CANCELLED')),
    ADD CONSTRAINT tasks_status_selection_check CHECK (
        (status IN ('DRAFT', 'OPEN') AND selected_application_id IS NULL)
        OR (status IN ('AGREEMENT', 'IN_PROGRESS', 'REVIEW', 'COMPLETED') AND selected_application_id IS NOT NULL)
        OR status = 'CANCELLED'
    );
