# Архитектура платформы

Приложение состоит из React-клиента и одного Spring Boot backend. Backend разделён по предметным областям, включая аккаунты, задачи, отклики, переписку, соглашения, заказы и модерацию. Все области используют одну базу PostgreSQL.

```mermaid
flowchart LR
    Browser["Браузер заказчика, исполнителя или оператора"]
    subgraph Compose["Локальный Docker Compose"]
        Web["Frontend · React и Vite · порт 5173"]
        subgraph Backend["Backend · Kotlin и Spring Boot · порт 8080"]
            Security["Spring Security · сессии, роли, CSRF"]
            Controllers["HTTP-контроллеры"]
            Services["Сервисы · правила и транзакции"]
            Repositories["Репозитории · Spring Data JPA и EntityManager"]
            Flyway["Flyway"]
            AiClient["Клиент Ollama"]
        end
        DB[("PostgreSQL 17 · том postgres-data")]
        Mail["Mailpit · SMTP 1025 · веб-интерфейс 8025"]
        Model["Ollama · профиль ai · том ollama-data"]
    end
    Browser -->|"страницы и запросы /api"| Web
    Web -->|"прокси /api"| Security
    Security --> Controllers
    Controllers --> Services
    Services --> Repositories
    Repositories -->|"SQL"| DB
    Flyway -->|"миграции при старте"| DB
    Services -->|"SMTP"| Mail
    Services --> AiClient
    AiClient -->|"HTTP /api/chat"| Model
    Browser -.->|"просмотр тестовых писем"| Mail
```

Браузер отправляет запросы на тот же адрес, с которого загружен frontend. Vite проксирует `/api` на `http://backend:8080` по внутренней сети Compose. Spring Security восстанавливает сессию из cookie `JSESSIONID`, проверяет роли и требует CSRF-токен для запросов, меняющих состояние. Сервисы дополнительно проверяют, кому принадлежит объект и допускает ли его текущее состояние операцию.

При запуске Compose backend ждёт готовности PostgreSQL по healthcheck. Flyway применяет миграции, а репозитории выполняют операции через JPA. Для сложных выборок и атомарных операций используется native SQL PostgreSQL через JPA. Данные приложения сохраняются в томе `postgres-data`.

Mailpit принимает тестовые письма для подтверждения адреса и восстановления пароля. Ollama запускается с профилем `ai`. Backend отправляет ей идею и ответы заказчика, а frontend показывает черновик для редактирования. Пользователь сам вставляет текст в описание, сохраняет или публикует задачу.

## HTTP API

Спецификацию [OpenAPI](openapi.yaml) можно открыть в Swagger Editor или в редакторе с поддержкой OpenAPI. В ней описаны операции, тела запросов и ответов, коды ошибок и сессионная авторизация. Для ручных запросов сначала получите CSRF-токен, выполните вход, сохраните cookie и запросите новый токен для этой сессии. Порядок указан и в самой спецификации.

## Тесты и CI

Интеграционные тесты запускают временную PostgreSQL через Testcontainers. GitHub Actions отдельно проверяет backend, frontend и запуск Compose. Проверка Compose обращается к странице frontend и к API через прокси Vite. [Конфигурация CI](../.github/workflows/ci.yml)
