package com.example.scrollfit.core.usage

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * A repeating local wall-clock window. Overnight windows belong to their start day.
 */
data class FocusWindow(
    val startDays: Set<DayOfWeek>,
    val startMinute: Int,
    val endMinute: Int,
) {
    init {
        require(startDays.isNotEmpty())
        require(startMinute in 0 until 1440 && endMinute in 0 until 1440)
        require(startMinute != endMinute)
    }

    fun isActive(instant: Instant, zone: ZoneId): Boolean {
        val local = instant.atZone(zone)
        val minute = local.hour * 60 + local.minute
        return if (startMinute < endMinute) {
            local.dayOfWeek in startDays && minute >= startMinute && minute < endMinute
        } else {
            (local.dayOfWeek in startDays && minute >= startMinute) ||
                (local.dayOfWeek.minus(1) in startDays && minute < endMinute)
        }
    }

    /** Returns the first real instant after [instant] at which the state changes. */
    fun nextTransition(instant: Instant, zone: ZoneId): Instant? {
        val initial = isActive(instant, zone)
        val rules = zone.rules
        val limit = instant.plus(9, ChronoUnit.DAYS)
        val candidates = mutableListOf<Instant>()
        val firstDate = instant.atZone(zone).toLocalDate().minusDays(1)
        for (dayOffset in 0L..11L) {
            val startDate = firstDate.plusDays(dayOffset)
            if (startDate.dayOfWeek !in startDays) continue
            val endDate = if (endMinute < startMinute) startDate.plusDays(1) else startDate
            listOf(startDate.atStartOfDay().plusMinutes(startMinute.toLong()),
                endDate.atStartOfDay().plusMinutes(endMinute.toLong())).forEach { local ->
                rules.getValidOffsets(local).forEach { candidates += local.toInstant(it) }
            }
        }
        var transition = rules.nextTransition(instant)
        while (transition != null && transition.instant <= limit) {
            candidates += transition.instant
            transition = rules.nextTransition(transition.instant)
        }
        return candidates.asSequence().filter { it > instant && it <= limit }.sorted()
            .firstOrNull { isActive(it, zone) != initial }
    }
}
