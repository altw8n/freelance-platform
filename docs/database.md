# ER-диаграмма PostgreSQL

Диаграмма отражает прикладные таблицы после миграций Flyway V1–V16. В блоках показаны ключи и основные поля. Полный состав колонок, индексов и ограничений задан в [SQL-миграциях](../backend/src/main/resources/db/migration).

Таблицы `reports`, `report_operators` и `moderation_actions` сохранены историческими миграциями для совместимости существующих баз; приложение MVP их не использует.

```mermaid
erDiagram
    users ||--o| freelancer_profiles : "профиль"
    users ||--o{ account_email_tokens : "почтовые токены"
    users ||--o{ tasks : "заказчик"
    users ||--o| report_operators : "права оператора"
    freelancer_profiles ||--o{ freelancer_skills : "навыки"
    freelancer_profiles ||--o{ portfolio_projects : "проекты"
    freelancer_profiles ||--o{ task_applications : "исполнитель"
    tasks ||--o{ task_applications : "отклики"
    task_applications o|--o| tasks : "выбранный отклик"
    task_applications ||--o| conversations : "переписка"
    conversations ||--o{ messages : "сообщения"
    users ||--o{ messages : "отправитель"
    task_applications ||--o{ agreement_attempts : "попытки согласования"
    agreement_attempts ||--o{ terms_versions : "версии условий"
    terms_versions o|--o| agreement_attempts : "согласованная версия"
    users ||--o{ terms_versions : "автор версии"
    users o|--o{ agreement_attempts : "архивировал"
    terms_versions ||--o{ terms_acceptances : "подтверждения"
    users ||--o{ terms_acceptances : "подтвердил"
    terms_versions ||--o{ order_submissions : "сдача по версии"
    agreement_attempts ||--o{ order_submissions : "сдачи результата"
    users ||--o{ order_submissions : "автор сдачи"
    order_submissions ||--o| order_review_decisions : "решение по сдаче"
    users ||--o{ order_review_decisions : "принял решение"
    agreement_attempts ||--o{ order_cancellation_requests : "запросы отмены"
    users ||--o{ order_cancellation_requests : "инициатор"
    users o|--o{ order_cancellation_requests : "ответил"
    tasks ||--o{ order_events : "история"
    agreement_attempts o|--o{ order_events : "связанное соглашение"
    users ||--o{ order_events : "автор события"
    agreement_attempts ||--o| order_reviews : "отзыв"
    users ||--o{ order_reviews : "автор отзыва"
    freelancer_profiles ||--o{ order_reviews : "получатель отзыва"
    users o|--o{ order_reviews : "скрыл отзыв"
    users ||--o{ reports : "заявитель"
    users o|--o{ reports : "объект обращения"
    tasks o|--o{ reports : "объект обращения"
    conversations o|--o{ reports : "объект обращения"
    messages o|--o{ reports : "объект обращения"
    messages o|--o{ reports : "граница контекста"
    order_reviews o|--o{ reports : "объект обращения"
    reports ||--o{ moderation_actions : "журнал модерации"
    users ||--o{ moderation_actions : "оператор"

    users {
        bigint id PK
        varchar email UK
        varchar role
    }
    account_email_tokens {
        varchar token_hash PK
        bigint user_id FK
        varchar purpose
        timestamptz expires_at
    }
    freelancer_profiles {
        bigint user_id PK, FK
        varchar first_name
        varchar last_name
        varchar specialization
    }
    freelancer_skills {
        bigint user_id PK, FK
        integer position PK
        varchar skill
    }
    portfolio_projects {
        bigint id PK
        bigint owner_id FK
        varchar title
        varchar type
    }
    tasks {
        bigint id PK
        bigint customer_id FK
        bigint selected_application_id FK
        varchar status
        integer publication_version
    }
    task_applications {
        bigint id PK
        bigint task_id FK
        bigint freelancer_id FK
        integer price
        varchar closure_reason
    }
    conversations {
        bigint id PK
        bigint application_id FK, UK
        timestamptz last_activity_at
    }
    messages {
        bigint id PK
        bigint conversation_id FK
        bigint sender_id FK
        uuid client_message_id
        text body
    }
    agreement_attempts {
        bigint id PK
        bigint task_id FK
        bigint application_id FK
        bigint accepted_version_id FK
        bigint archived_by FK
        timestamptz archived_at
    }
    terms_versions {
        bigint id PK
        bigint attempt_id FK
        bigint author_id FK
        integer version_number
    }
    terms_acceptances {
        bigint version_id PK, FK
        bigint participant_id PK, FK
        timestamptz accepted_at
    }
    order_submissions {
        bigint id PK
        bigint attempt_id FK
        bigint terms_version_id FK
        bigint author_id FK
        uuid client_request_id
    }
    order_review_decisions {
        bigint submission_id PK, FK
        bigint author_id FK
        varchar decision
    }
    order_cancellation_requests {
        bigint id PK
        bigint attempt_id FK
        bigint initiator_id FK
        bigint decided_by FK
        varchar status
    }
    order_events {
        bigint id PK
        bigint task_id FK
        bigint attempt_id FK
        bigint actor_id FK
        varchar kind
    }
    order_reviews {
        bigint id PK
        bigint task_id FK, UK
        bigint attempt_id FK
        bigint author_id FK
        bigint freelancer_id FK
        bigint hidden_by FK
        smallint rating
    }
    report_operators {
        bigint user_id PK, FK
        timestamptz granted_at
    }
    reports {
        bigint id PK
        bigint reporter_id FK
        bigint target_user_id FK
        bigint task_id FK
        bigint conversation_id FK
        bigint message_id FK
        bigint context_anchor_id FK
        bigint review_id FK
        varchar status
    }
    moderation_actions {
        bigint id PK
        bigint report_id FK
        bigint operator_id FK
        varchar kind
    }
```

- **Задача и отклик.** Исполнитель отправляет не более одного отклика на задачу. Составной внешний ключ проверяет, что выбранный отклик принадлежит той же задаче.
- **Соглашение.** По задаче может существовать только одна неархивированная попытка согласования. Составные ключи связывают попытку с откликом на ту же задачу и согласованной версией условий этой попытки.
- **Заказ.** Сдача результата ссылается на версию условий того же соглашения. У одной сдачи может быть одно решение, а у задачи — один отзыв. Запрос отмены со статусом `PENDING` может быть только один на соглашение.
- **Обращение.** База требует ровно один объект из пяти вариантов: задача, переписка, сообщение, отзыв или пользователь. Дополнительная ссылка на сообщение фиксирует границу контекста переписки.
