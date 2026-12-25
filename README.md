# Платформа цифровых задач

![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?logo=kotlin&logoColor=white)
![Java](https://img.shields.io/badge/Java-21-ED8B00)
![React](https://img.shields.io/badge/React-19-149ECA?logo=react&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-17-4169E1?logo=postgresql&logoColor=white)

Фриланс-платформа для заказчиков и исполнителей цифровых задач. Заказчик публикует задачу и выбирает специалиста по откликам и портфолио. Исполнитель может показать учебные, личные и внешние проекты, обсудить условия и выполнить заказ. Платформа находится в разработке.

## Возможности MVP

- Регистрация, вход и выход. При регистрации выбирается одна роль — заказчик или исполнитель.
- Профиль исполнителя с навыками и портфолио.
- Создание черновика задачи, публикация, поиск и фильтрация ленты. Бюджет можно указать фиксированной суммой, почасовой ставкой или оставить для обсуждения.
- Отклики с предложением цены и срока, сравнение кандидатов и выбор исполнителя.
- Приватная переписка заказчика с исполнителем по отклику.
- Согласование версий условий и начало работы после подтверждения обеими сторонами.
- Сдача результата, запрос исправлений, повторная сдача и приёмка. История заказа сохраняется.
- Отзыв заказчика после приёмки, рейтинг исполнителя, обращения и закрытый раздел оператора.


## Технологии

| Часть проекта | Технологии |
| --- | --- |
| Backend | Kotlin 2.4.21, Java 21, Spring Boot 4.2.0, Spring Security, Spring Data JPA, Flyway |
| Frontend | React 19, TypeScript, Vite, CSS |
| Данные и локальная среда | PostgreSQL 17, Docker Compose, Mailpit |
| Сборка | Gradle Wrapper, npm |

Backend использует серверные сессии и CSRF-защиту. Flyway применяет миграции базы данных при запуске backend.

Доступ к данным backend организован через JPA и Spring Data JPA. Для сложных выборок и атомарных операций, использующих возможности PostgreSQL, репозитории выполняют native SQL через JPA. Тесты миграций также используют JDBC для непосредственной проверки схемы базы.



## Структура проекта

```text
freelance-platform/
├── backend/
│   ├── src/main/kotlin/    # API и логика приложения
│   ├── src/main/resources/ # настройки и миграции Flyway
│   ├── src/test/           # тесты backend
│   ├── scripts/            # административные SQL-скрипты
│   └── gradlew             # Gradle Wrapper
├── frontend/
│   ├── src/features/       # страницы и функции по разделам
│   ├── src/App.tsx         # навигация и маршруты
│   └── package.json        # зависимости и команды frontend
├── docs/                   # документы
├── compose.yaml            # frontend, backend, PostgreSQL и Mailpit
└── README.md
```



## Локальный запуск

Весь проект запускается через Docker Compose из корневой папки. Локально устанавливать JDK, Gradle или Node.js не нужно.

### Что установить

- Git.
- Docker Engine или Docker Desktop с Docker Compose. Проверьте команды `docker --version` и `docker compose version` и убедитесь, что Docker запущен.
- Доступ в интернет для первой загрузки образов и зависимостей.

### 1. Клонировать репозиторий

```bash
git clone https://github.com/altw8n/freelance-platform.git
cd freelance-platform
```

### 2. Создать файл окружения

```bash
cp .env.example .env
```

В `.env` задаётся пароль локальной базы `POSTGRES_PASSWORD`. При желании замените пример пароля. Файл `.env` игнорируется Git.

### 3. Запустить приложение

```bash
docker compose up --build -d
```

При первом запуске загрузка зависимостей и сборка могут занять несколько минут. Посмотреть состояние и журналы можно командами:

```bash
docker compose ps
docker compose logs -f backend frontend
```

Дождитесь сообщения `Started BackendApplicationKt` в журнале backend. Остановить просмотр журналов можно сочетанием `Ctrl+C`: контейнеры продолжат работу.

- Приложение: [http://localhost:5173](http://localhost:5173).
- Backend: `http://localhost:8080`.
- Письма Mailpit: [http://localhost:8025](http://localhost:8025).

PostgreSQL запускается в контейнере; Flyway автоматически применяет миграции при запуске backend. Порты сервисов доступны только на локальном компьютере.

### Изменения кода и письма

Frontend работает через сервер разработки Vite: изменения в `frontend/src`, `frontend/public`, `frontend/index.html` и `frontend/vite.config.ts` доступны контейнеру сразу. После изменения npm-зависимостей пересоберите frontend:

```bash
docker compose up -d --build frontend
```

Backend запускается из собранного JAR. После изменения его исходного кода пересоберите контейнер:

```bash
docker compose up -d --build backend
```

По умолчанию подтверждение почты при регистрации отключено. Чтобы включить его, добавьте `EMAIL_VERIFICATION_REQUIRED=true` в `.env` и пересоздайте backend командой `docker compose up -d backend`. Письма для подтверждения и восстановления пароля можно посмотреть в Mailpit.

### Завершение работы

```bash
docker compose down
```

Данные PostgreSQL сохраняются в Docker-томе `postgres-data` между запусками. При первом создании тома PostgreSQL использует пароль из `.env`. Если позже изменить только `.env`, пароль существующего пользователя в базе автоматически не изменится. Команда `docker compose down -v` удаляет том и данные базы.

## Тесты backend

Для запуска тестов нужны JDK 21 и работающий Docker, доступный текущему пользователю. В корне проекта выполните:

```bash
cd backend
./gradlew test
```

Testcontainers автоматически запускает временную PostgreSQL 17 и передаёт параметры подключения Spring. Отдельно поднимать базу через Compose и задавать `SPRING_DATASOURCE_*` не нужно. При первом запуске Docker может скачать образ PostgreSQL и вспомогательные образы. Тестовая база не использует данные приложения и удаляется после завершения тестов.

## Непрерывная интеграция

GitHub Actions запускает проверки при push в `main` и при создании или обновлении pull request в `main`. Workflow находится в `.github/workflows/ci.yml` и выполняет три независимые задачи:

- Backend: сборка и тесты Gradle с временной базой PostgreSQL 17 через Testcontainers. При ошибке отчёт тестов сохраняется как артефакт, если он был создан.
- Frontend: установка зависимостей через `npm ci`, проверка линтером и сборка с проверкой TypeScript.
- Docker Compose: сборка и запуск сервисов, проверка доступности frontend и API через Vite. При ошибке журналы контейнеров доступны в выводе задачи.

Результаты и журналы доступны во вкладке Actions репозитория и в проверках pull request. Проверка Docker Compose использует временный тестовый пароль; CI не требует секретов или локального файла `.env`. Он не публикует и не развёртывает приложение.
