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
├── compose.yaml            # PostgreSQL и Mailpit для локального запуска
└── README.md
```



## Локальный запуск

Инструкция рассчитана на Linux и macOS. Нужны три терминала из корневой папки проекта. Docker Compose запустит PostgreSQL и Mailpit, backend и frontend запускаются локально.

### Что установить

- Git.
- Docker Engine или Docker Desktop с Docker Compose. Должны работать команды `docker --version` и `docker compose version`.
- JDK 21. Проверьте версию командой `java -version`. Если установлено несколько JDK, настройте `JAVA_HOME` на JDK 21.
- Node.js версии 20.19 или новее в ветке 20, либо 22.12 или новее. npm входит в состав Node.js.
- Доступ в интернет для первой загрузки Docker-образов и зависимостей Gradle и npm.


### 1. Клонировать репозиторий

```bash
git clone https://github.com/altw8n/freelance-platform.git
cd freelance-platform
```

### 2. Создать локальный файл окружения

В корне проекта создайте файл `.env`:

```dotenv
POSTGRES_PASSWORD=local_dev_password
```

Для локальной разработки можно выбрать другой пароль без пробелов и специальных символов оболочки. Он понадобится контейнеру PostgreSQL и backend. Файл `.env` игнорируется Git и создаётся отдельно после клонирования.

### 3. Запустить PostgreSQL и Mailpit

В первом терминале из корня проекта выполните:

```bash
docker compose up -d --wait
docker compose ps
```

Ожидайте, пока PostgreSQL станет `healthy`. Mailpit принимает отладочные письма и показывает их по адресу [http://localhost:8025](http://localhost:8025).

### 4. Запустить backend

Во втором терминале перейдите в папку backend и загрузите пароль из корневого `.env`:

```bash
cd backend
set -a
. ../.env
set +a
```

Запустите приложение, передав параметры подключения:

```bash
SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:5432/freelance \
SPRING_DATASOURCE_USERNAME=freelance \
SPRING_DATASOURCE_PASSWORD="$POSTGRES_PASSWORD" \
./gradlew bootRun
```

При первом запуске Gradle скачает зависимости. Дождитесь сообщения `Started BackendApplicationKt`. Backend будет доступен на `http://localhost:8080`. Flyway автоматически создаст и обновит таблицы.

### 5. Запустить frontend

В третьем терминале из корня проекта выполните:

```bash
cd frontend
npm ci
npm run dev
```

Откройте адрес, который покажет Vite. Обычно это [http://localhost:5173](http://localhost:5173). В режиме разработки Vite перенаправляет запросы `/api` на backend через порт 8080.


### Письма в локальной среде

По умолчанию обязательное подтверждение почты при регистрации отключено. Для проверки восстановления пароля запросите ссылку на странице входа и откройте письмо в Mailpit по адресу [http://localhost:8025](http://localhost:8025). Письма остаются в локальном Mailpit.

Чтобы проверить обязательное подтверждение почты, запустите backend с переменной окружения `EMAIL_VERIFICATION_REQUIRED=true`. Например, добавьте её к команде запуска backend:

```bash
EMAIL_VERIFICATION_REQUIRED=true \
SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:5432/freelance \
SPRING_DATASOURCE_USERNAME=freelance \
SPRING_DATASOURCE_PASSWORD="$POSTGRES_PASSWORD" \
./gradlew bootRun
```

Эту команду выполняют из папки `backend` после загрузки `../.env`, как показано выше.

### Завершение работы

Остановите frontend и backend сочетанием `Ctrl+C` в соответствующих терминалах. Затем из корня проекта остановите контейнеры:

```bash
docker compose down
```

Данные PostgreSQL сохраняются в Docker-томе `postgres-data` между запусками. При первом создании тома PostgreSQL использует пароль из `.env`. Если позже изменить только `.env`, пароль существующего пользователя в базе автоматически не изменится.

