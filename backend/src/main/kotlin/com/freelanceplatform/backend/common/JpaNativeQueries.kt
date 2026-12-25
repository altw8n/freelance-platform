package com.freelanceplatform.backend.common

import jakarta.persistence.EntityManager
import jakarta.persistence.Tuple
import java.sql.Timestamp
import java.time.Instant
import java.time.OffsetDateTime
import org.springframework.stereotype.Component

/** Native PostgreSQL queries for projections and operations that require database-specific SQL. */
@Component
class JpaNativeQueries(private val entityManager: EntityManager) {
    fun rows(sql: String, parameters: Map<String, Any?> = emptyMap()): List<Tuple> {
        val query = entityManager.createNativeQuery(sql, Tuple::class.java)
        parameters.forEach { (name, value) -> query.setParameter(name, value) }
        @Suppress("UNCHECKED_CAST")
        return query.resultList as List<Tuple>
    }

    fun scalar(sql: String, parameters: Map<String, Any?> = emptyMap()): Any? {
        val query = entityManager.createNativeQuery(sql)
        parameters.forEach { (name, value) -> query.setParameter(name, value) }
        return query.resultList.singleOrNull()
    }

    fun update(sql: String, parameters: Map<String, Any?> = emptyMap()): Int {
        val query = entityManager.createNativeQuery(sql)
        parameters.forEach { (name, value) -> query.setParameter(name, value) }
        return query.executeUpdate()
    }
}

fun Tuple.long(name: String): Long = (get(name) as Number).toLong()
fun Tuple.longOrNull(name: String): Long? = (get(name) as Number?)?.toLong()
fun Tuple.int(name: String): Int = (get(name) as Number).toInt()
fun Tuple.intOrNull(name: String): Int? = (get(name) as Number?)?.toInt()
fun Tuple.string(name: String): String? = get(name) as String?
fun Tuple.instantOrNull(name: String): Instant? = when (val value = get(name)) {
    null -> null
    is Instant -> value
    is OffsetDateTime -> value.toInstant()
    is Timestamp -> value.toInstant()
    else -> error("Unexpected timestamp type: ${value.javaClass}")
}
