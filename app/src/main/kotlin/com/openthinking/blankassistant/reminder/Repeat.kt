package com.openthinking.blankassistant.reminder

import java.time.Instant
import java.time.ZoneId

/** How often a reminder comes back. */
enum class Rule { DAILY, WEEKLY, MONTHLY, YEARLY }

object Repeat {
    /**
     * The first time strictly after [now], counting from [at] on the local clock, so 9:00 stays 9:00 across DST.
     * Every step is counted from [at] itself, so Jan 31 goes Feb 28, then back to Mar 31.
     *
     * ponytail: walks one step at a time (daily over 10 years is about 3650 cheap steps); work out the step count if that ever shows up.
     */
    fun next(at: Long, rule: Rule, zone: ZoneId, now: Long): Long {
        val first = Instant.ofEpochMilli(at).atZone(zone)
        return generateSequence(0L) { it + 1 }
            .map { n ->
                when (rule) {
                    Rule.DAILY -> first.plusDays(n)
                    Rule.WEEKLY -> first.plusWeeks(n)
                    Rule.MONTHLY -> first.plusMonths(n)
                    Rule.YEARLY -> first.plusYears(n)
                }.toInstant().toEpochMilli()
            }
            .first { it > now }
    }

    /** A saved rule name back to a [Rule]; null for none or one we don't know. */
    fun parse(name: String?): Rule? = name?.substringBefore('@')?.let { n -> Rule.entries.firstOrNull { it.name.equals(n, ignoreCase = true) } }
}
