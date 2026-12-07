package com.eventstracker.domain.util

import com.eventstracker.domain.model.RepeatRule
import org.junit.Assert.assertEquals
import org.junit.Test

class RRuleMapperTest {

    @Test
    fun simpleFrequenciesMap() {
        assertEquals(RepeatRule.YEARLY, RRuleMapper.map("FREQ=YEARLY"))
        assertEquals(RepeatRule.MONTHLY, RRuleMapper.map("FREQ=MONTHLY;BYMONTHDAY=15"))
        assertEquals(RepeatRule.WEEKLY, RRuleMapper.map("FREQ=WEEKLY;BYDAY=MO"))
        assertEquals(RepeatRule.WEEKLY, RRuleMapper.map("FREQ=WEEKLY;INTERVAL=1"))
    }

    @Test
    fun unrepresentableRulesBecomeNone() {
        assertEquals(RepeatRule.NONE, RRuleMapper.map("FREQ=DAILY"))
        assertEquals(RepeatRule.NONE, RRuleMapper.map("FREQ=WEEKLY;INTERVAL=2"))
        assertEquals(RepeatRule.NONE, RRuleMapper.map("FREQ=WEEKLY;BYDAY=MO,WE,FR"))
        assertEquals(RepeatRule.NONE, RRuleMapper.map("FREQ=MONTHLY;BYDAY=2TU"))
        assertEquals(RepeatRule.NONE, RRuleMapper.map("FREQ=MONTHLY;BYDAY=TU;BYSETPOS=2"))
        assertEquals(RepeatRule.NONE, RRuleMapper.map("FREQ=YEARLY;INTERVAL=2"))
        assertEquals(RepeatRule.NONE, RRuleMapper.map("FREQ=WEEKLY;COUNT=4"))
        assertEquals(RepeatRule.NONE, RRuleMapper.map("FREQ=YEARLY;UNTIL=20300101T000000Z"))
    }

    @Test
    fun blankOrMalformedIsNone() {
        assertEquals(RepeatRule.NONE, RRuleMapper.map(null))
        assertEquals(RepeatRule.NONE, RRuleMapper.map(""))
        assertEquals(RepeatRule.NONE, RRuleMapper.map("garbage"))
    }

    @Test
    fun caseAndPrefixAreTolerated() {
        assertEquals(RepeatRule.YEARLY, RRuleMapper.map("rrule:freq=yearly"))
    }
}
