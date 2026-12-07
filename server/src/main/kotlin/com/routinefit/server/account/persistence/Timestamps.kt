package com.routinefit.server.account.persistence

import java.sql.ResultSet
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset

// PostgreSQL 드라이버는 timestamptz를 OffsetDateTime으로 주고받는다
internal fun Instant.toColumn(): OffsetDateTime = OffsetDateTime.ofInstant(this, ZoneOffset.UTC)

internal fun ResultSet.getInstant(column: String): Instant? = getObject(column, OffsetDateTime::class.java)?.toInstant()
