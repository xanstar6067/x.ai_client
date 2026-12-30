package com.adam.xai_client.domain.model

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

internal class UsagePeriod(val today: LocalDate, zone: ZoneId) {
    val months = (2 downTo 0).map { YearMonth.from(today).minusMonths(it.toLong()) }
    val starts = months.map { it.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() }
    val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
}
