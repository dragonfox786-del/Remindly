package com.eventstracker.domain.util

import com.eventstracker.domain.model.RepeatRule
import java.util.Locale

/**
 * Maps an iCalendar RRULE onto the limited [RepeatRule] set.
 *
 * Only rules that [RepeatRule] represents exactly are mapped. Anything else (DAILY, INTERVAL > 1,
 * multiple BYDAY/BYMONTHDAY/BYMONTH values, BYSETPOS, COUNT/UNTIL-limited series) maps to
 * [RepeatRule.NONE], i.e. only the next instance is imported as a one-time event. This avoids
 * silently turning "every 2 weeks" into "weekly".
 */
object RRuleMapper {

    fun map(rrule: String?): RepeatRule {
        if (rrule.isNullOrBlank()) return RepeatRule.NONE

        val parts = rrule.trim()
            .removePrefix("RRULE:")
            .uppercase(Locale.US)
            .split(';')
            .mapNotNull { part ->
                val idx = part.indexOf('=')
                if (idx <= 0) null else part.substring(0, idx).trim() to part.substring(idx + 1).trim()
            }
            .toMap()

        val freq = parts["FREQ"] ?: return RepeatRule.NONE

        val interval = parts["INTERVAL"]?.toIntOrNull() ?: 1
        if (interval != 1) return RepeatRule.NONE
        if (parts.containsKey("COUNT") || parts.containsKey("UNTIL")) return RepeatRule.NONE
        if (parts.containsKey("BYSETPOS")) return RepeatRule.NONE

        fun isSingle(key: String): Boolean {
            val v = parts[key] ?: return true
            return v.isNotBlank() && !v.contains(',')
        }

        return when (freq) {
            "WEEKLY" -> {
                if (isSingle("BYDAY") && !parts.containsKey("BYMONTHDAY")) RepeatRule.WEEKLY else RepeatRule.NONE
            }
            "MONTHLY" -> {
                if (!parts.containsKey("BYDAY") && isSingle("BYMONTHDAY")) RepeatRule.MONTHLY else RepeatRule.NONE
            }
            "YEARLY" -> {
                if (!parts.containsKey("BYDAY") && isSingle("BYMONTH") && isSingle("BYMONTHDAY")) {
                    RepeatRule.YEARLY
                } else {
                    RepeatRule.NONE
                }
            }
            else -> RepeatRule.NONE
        }
    }
}
