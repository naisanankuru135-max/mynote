package com.mynote.app.data

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

internal fun examDays(target: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
  fun date(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
  return ChronoUnit.DAYS.between(date(now), date(target))
}

internal fun examTarget(days: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
  Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(days).atStartOfDay(zone).toInstant().toEpochMilli()
