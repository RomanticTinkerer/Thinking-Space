package com.openthinking.blankassistant.today

import java.time.ZoneId

enum class Kind { REMINDER, TODO }

data class Entry(val base: String, val title: String, val at: Long, val kind: Kind)

data class Agenda(val overdue: List<Entry>, val next: List<Entry>)

object Agendas {
    private const val SEVEN_DAYS_MS = 7L * 24 * 60 * 60 * 1000L

    /**
     * Builds an agenda from reminders and due to-dos.
     * Handled reminders are dropped; to-dos are already filtered for completion by the caller.
     * Overdue holds items up to 7 days in the past, newest first.
     * Next holds upcoming items, soonest first, up to max.
     */
    fun build(
        reminders: List<Entry>,
        dueTodos: List<Entry>,
        handled: Set<String>,
        now: Long,
        zone: ZoneId,
        max: Int = 3,
    ): Agenda {
        val pool = reminders.filterNot { it.base in handled } + dueTodos
        val cutoff = now - SEVEN_DAYS_MS
        val overdue = pool.filter { it.at < now && it.at >= cutoff }.sortedByDescending { it.at }
        val next = pool.filter { it.at >= now }.sortedBy { it.at }.take(max)
        return Agenda(overdue = overdue, next = next)
    }
}
