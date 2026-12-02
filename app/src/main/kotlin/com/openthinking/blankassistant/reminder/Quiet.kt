package com.openthinking.blankassistant.reminder

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

object Quiet {
    /**
     * Shifts [at] to the end of quiet hours if it falls within the window.
     * startMinute and endMinute are minutes after midnight (0..1439).
     * If startMinute == endMinute, no quiet hours.
     * End of window is exclusive.
     */
    fun shift(at: Long, startMinute: Int, endMinute: Int, zone: ZoneId): Long {
        if (startMinute == endMinute) return at

        val local = Instant.ofEpochMilli(at).atZone(zone)
        val time = local.toLocalTime()
        val start = toLocalTime(startMinute)
        val end = toLocalTime(endMinute)

        if (start == end) return at

        val inside = if (start < end) {
            !time.isBefore(start) && time.isBefore(end)
        } else {
            !time.isBefore(start) || time.isBefore(end)
        }

        if (!inside) return at

        val targetDate = if (start > end && !time.isBefore(start)) {
            local.toLocalDate().plusDays(1)
        } else {
            local.toLocalDate()
        }

        val shifted = targetDate.atTime(end).atZone(zone)
        // In a fall-back overlap the earlier offset can land before [at]; then the later one is the real end.
        val ms = shifted.toInstant().toEpochMilli()
        return if (ms < at) shifted.withLaterOffsetAtOverlap().toInstant().toEpochMilli() else ms
    }

    private fun toLocalTime(minuteOfDay: Int): LocalTime {
        val normalized = ((minuteOfDay % 1440) + 1440) % 1440
        return LocalTime.of(normalized / 60, normalized % 60)
    }
}
