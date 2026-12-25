package com.freelanceplatform.backend.task

import com.freelanceplatform.backend.PostgresTestConfiguration
import java.util.UUID
import javax.sql.DataSource
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@SpringBootTest
@Import(PostgresTestConfiguration::class)
class TaskLifecycleMigrationIntegrationTest @Autowired constructor(
    private val dataSource: DataSource,
    private val database: JdbcTemplate,
) {
    @Test
    fun `new lifecycle, profile and publication migrations preserve historical data`() {
        val schema = "lifecycle_${UUID.randomUUID().toString().replace("-", "")}"
        try {
            Flyway.configure().dataSource(dataSource).schemas(schema).target("8").load().migrate()
            database.execute(
                """
                INSERT INTO $schema.users (id, email, password_hash, role) VALUES
                    (1, 'customer@example.test', 'hash', 'CUSTOMER'),
                    (2, 'selected@example.test', 'hash', 'FREELANCER'),
                    (3, 'other@example.test', 'hash', 'FREELANCER');
                INSERT INTO $schema.freelancer_profiles (user_id, first_name, last_name) VALUES
                    (2, 'Анна', 'Иванова'), (3, 'Иван', 'Петров');
                INSERT INTO $schema.tasks (id, customer_id, title, description, status, budget_type, budget_amount) VALUES
                    (11, 1, 'Черновик', NULL, 'DRAFT', 'UNSPECIFIED', NULL),
                    (12, 1, 'Старая открытая задача', 'Исходное описание', 'PUBLISHED', 'UNSPECIFIED', NULL),
                    (13, 1, 'Задача с выбором', 'Исходное описание', 'PUBLISHED', 'FIXED', 30000);
                INSERT INTO $schema.task_applications (id, task_id, freelancer_id, price, duration_days, terms) VALUES
                    (21, 13, 2, 28000, 7, 'Первый отклик'),
                    (22, 13, 3, 30000, 10, 'Второй отклик'),
                    (23, 12, 3, 31000, 5, 'На открытую задачу');
                UPDATE $schema.tasks SET selected_application_id = 21 WHERE id = 13;
                """.trimIndent(),
            )

            Flyway.configure().dataSource(dataSource).schemas(schema).target("9").load().migrate()

            val tasks = database.queryForList(
                "SELECT id, status, selected_application_id, budget_amount, description FROM $schema.tasks ORDER BY id",
            )
            assertEquals(listOf("DRAFT", "OPEN", "AGREEMENT"), tasks.map { it["status"] })
            assertEquals(listOf(null, null, 21L), tasks.map { it["selected_application_id"] })
            assertEquals(listOf(null, null, 30000), tasks.map { it["budget_amount"] })
            assertEquals(listOf(null, "Исходное описание", "Исходное описание"), tasks.map { it["description"] })
            assertEquals(
                listOf(21L, 22L, 23L),
                database.queryForList("SELECT id FROM $schema.task_applications ORDER BY id", Long::class.javaObjectType),
            )
            assertEquals(
                listOf(null, null),
                database.queryForList("SELECT about FROM $schema.freelancer_profiles ORDER BY user_id", String::class.java),
            )
            assertFailsWith<DataIntegrityViolationException> {
                database.update("UPDATE $schema.tasks SET status = 'OPEN' WHERE id = 13")
            }
            assertFailsWith<DataIntegrityViolationException> {
                database.update("UPDATE $schema.tasks SET selected_application_id = 23 WHERE id = 13")
            }

            Flyway.configure().dataSource(dataSource).schemas(schema).target("10").load().migrate()
            assertEquals(
                listOf("Анна", "Иван"),
                database.queryForList("SELECT first_name FROM $schema.freelancer_profiles ORDER BY user_id", String::class.java),
            )
            assertEquals(3L, database.queryForObject("SELECT count(*) FROM $schema.task_applications", Long::class.javaObjectType))
            assertEquals(0L, database.queryForObject("SELECT count(*) FROM $schema.freelancer_skills", Long::class.javaObjectType))
            assertEquals(0L, database.queryForObject("SELECT count(*) FROM $schema.portfolio_projects", Long::class.javaObjectType))

            Flyway.configure().dataSource(dataSource).schemas(schema).target("12").load().migrate()
            val publication = database.queryForList(
                "SELECT description, budget_amount, pricing_type, publication_version, published_at FROM $schema.tasks ORDER BY id",
            )
            assertEquals(listOf(null, "Исходное описание", "Исходное описание"), publication.map { it["description"] })
            assertEquals(listOf(null, null, 30000), publication.map { it["budget_amount"] })
            assertEquals(listOf("FIXED", "FIXED", "FIXED"), publication.map { it["pricing_type"] })
            assertEquals(listOf(0, 1, 1), publication.map { it["publication_version"] })
            assertEquals(listOf(null, null, null), publication.map { it["published_at"] })
            assertEquals(
                listOf("FIXED", "FIXED", "FIXED"),
                database.queryForList("SELECT pricing_type FROM $schema.task_applications ORDER BY id", String::class.java),
            )
            val offers = database.queryForList(
                "SELECT duration_days, terms, created_at, closure_reason FROM $schema.task_applications ORDER BY id",
            )
            assertEquals(listOf(7, 10, 5), offers.map { it["duration_days"] })
            assertEquals(listOf("Первый отклик", "Второй отклик", "На открытую задачу"), offers.map { it["terms"] })
            assertEquals(listOf(null, null, null), offers.map { it["created_at"] })
            assertEquals(listOf(null, null, null), offers.map { it["closure_reason"] })
            assertEquals(1, database.update("UPDATE $schema.task_applications SET closure_reason = 'WITHDRAWN' WHERE id = 23"))
            Flyway.configure().dataSource(dataSource).schemas(schema).target("13").load().migrate()
            assertEquals(
                listOf(21L),
                database.queryForList("SELECT application_id FROM $schema.conversations", Long::class.javaObjectType),
            )
            assertEquals(0L, database.queryForObject("SELECT count(*) FROM $schema.messages", Long::class.javaObjectType))
            Flyway.configure().dataSource(dataSource).schemas(schema).target("14").load().migrate()
            val agreement = database.queryForMap(
                """
                SELECT ag.application_id, ag.started_at, ag.accepted_version_id,
                    v.version_number, v.scope, v.price, v.duration_days, v.acceptance_criteria
                FROM $schema.agreement_attempts ag JOIN $schema.terms_versions v ON v.attempt_id = ag.id
                """.trimIndent(),
            )
            assertEquals(21L, agreement["application_id"])
            assertEquals(1, agreement["version_number"])
            assertEquals("Исходное описание", agreement["scope"])
            assertEquals(28000, agreement["price"])
            assertEquals(7, agreement["duration_days"])
            assertEquals(null, agreement["acceptance_criteria"])
            assertEquals(null, agreement["started_at"])
            assertEquals(null, agreement["accepted_version_id"])
            assertEquals(0L, database.queryForObject("SELECT count(*) FROM $schema.terms_acceptances", Long::class.javaObjectType))
            Flyway.configure().dataSource(dataSource).schemas(schema).target("15").load().migrate()
            val event = database.queryForMap("SELECT task_id, actor_id, kind FROM $schema.order_events")
            assertEquals(13L, event["task_id"])
            assertEquals(1L, event["actor_id"])
            assertEquals("AGREEMENT_OPENED", event["kind"])
            assertEquals(0L, database.queryForObject("SELECT count(*) FROM $schema.order_submissions", Long::class.javaObjectType))
            assertEquals("AGREEMENT", database.queryForObject("SELECT status FROM $schema.tasks WHERE id = 13", String::class.java))
            Flyway.configure().dataSource(dataSource).schemas(schema).target("16").load().migrate()
            assertEquals(0L, database.queryForObject("SELECT count(*) FROM $schema.order_reviews", Long::class.javaObjectType))
            assertEquals(0L, database.queryForObject("SELECT count(*) FROM $schema.report_operators", Long::class.javaObjectType))
            assertEquals(3L, database.queryForObject("SELECT count(*) FROM $schema.task_applications", Long::class.javaObjectType))
        } finally {
            database.execute("DROP SCHEMA IF EXISTS $schema CASCADE")
        }
    }
}
