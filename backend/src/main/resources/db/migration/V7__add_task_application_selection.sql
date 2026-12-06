ALTER TABLE task_applications
    ADD CONSTRAINT task_applications_task_id_application_id_unique UNIQUE (task_id, id);

ALTER TABLE tasks
    ADD COLUMN selected_application_id BIGINT,
    ADD CONSTRAINT tasks_selected_application_fk
        FOREIGN KEY (id, selected_application_id) REFERENCES task_applications(task_id, id),
    ADD CONSTRAINT tasks_selected_application_requires_publication
        CHECK (selected_application_id IS NULL OR status = 'PUBLISHED');
