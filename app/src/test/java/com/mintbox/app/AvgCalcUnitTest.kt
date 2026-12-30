package com.mintbox.app

import com.mintbox.app.core.AvgCalc
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class AvgCalcUnitTest {
    private fun ts(y: Int, m: Int, d: Int, h: Int = 12): Long {
        val c = Calendar.getInstance()
        c.clear()
        c.set(y, m - 1, d, h, 0, 0)
        return c.timeInMillis
    }

    @Test
    fun dayAvg_thisWeekDividedByElapsedDays() {
        // 2026-12-30 是周三，本周周一为 12-28，已过 3 天
        val entries = listOf(
            ts(2026, 12, 28, 9) to 10000L,
            ts(2026, 12, 29, 9) to 20000L,
            ts(2026, 12, 30, 9) to 30000L,
            ts(2026, 12, 21, 9) to 70000L, // 上周一，计入上周日均：70000/7 = 10000
            ts(2026, 12, 20, 9) to 888800L, // 上上周日，不计入
            ts(2026, 12, 31, 9) to 888800L  // 明天（本周四），不计入已过天数
        )
        val r = AvgCalc.compute(entries, AvgCalc.PERIOD_DAY, ts(2026, 12, 30, 10))
        assertEquals(listOf(10000L, 20000L, 30000L), r.series)
        assertEquals(3, r.pointLabels.size)
        assertEquals(60000L, r.windowTotalCents)
        assertEquals(20000L, r.avgCents)
        assertEquals(10000L, r.prevAvgCents)
        assertEquals(30000L, r.peakCents)
        assertEquals("较上周日均", r.compareLabel)
        assertEquals("本周累计", r.totalLabel)
        assertEquals(100.0, r.changePct!!, 0.01)
    }

    @Test
    fun weekAvg_28daysDividedBy4() {
        val now = ts(2026, 12, 30, 15)
        // 近 7 天 7000，上一个 7 天 7000 -> 28 天合计 14000，周均 3500
        val entries = listOf(ts(2026, 12, 29) to 4000L, ts(2026, 12, 25) to 3000L, ts(2026, 12, 22) to 7000L)
        val r = AvgCalc.compute(entries, AvgCalc.PERIOD_WEEK, now)
        assertEquals(4, r.series.size)
        assertEquals(14000L, r.windowTotalCents)
        assertEquals(3500L, r.avgCents)
        assertEquals(7000L, r.peakCents)
    }

    @Test
    fun monthAvg_last6MonthsDividedBy6() {
        val now = ts(2026, 12, 30, 15)
        val entries = listOf(
            ts(2026, 12, 1) to 60000L,
            ts(2026, 11, 10) to 30000L,
            ts(2026, 6, 10) to 99999L // 超出近 6 个月窗口（6月为第7个月前? 7~12月为近6个月，6月不在内）
        )
        val r = AvgCalc.compute(entries, AvgCalc.PERIOD_MONTH, now)
        assertEquals(6, r.series.size)
        assertEquals(90000L, r.windowTotalCents)
        assertEquals(15000L, r.avgCents)
    }

    @Test
    fun yearAvg_singleYearAndMultiYear() {
        val now = ts(2026, 12, 30, 15)
        val only2026 = listOf(ts(2026, 3, 1) to 120000L)
        val r1 = AvgCalc.compute(only2026, AvgCalc.PERIOD_YEAR, now)
        assertEquals(120000L, r1.avgCents)
        assertEquals(12, r1.series.size) // 单年回退画月度曲线
        assertEquals(120000L, r1.peakCents)

        val twoYears = only2026 + listOf(ts(2025, 5, 1) to 240000L)
        val r2 = AvgCalc.compute(twoYears, AvgCalc.PERIOD_YEAR, now)
        assertEquals(2, r2.series.size)
        assertEquals(180000L, r2.avgCents)
        assertEquals(listOf("2025年", "2026年"), r2.pointLabels)
    }

    @Test
    fun windowBounds_matchWindowTotalForAllPeriods() {
        val now = ts(2026, 12, 30, 10)
        val entries = listOf(
            ts(2026, 12, 28) to 10000L,
            ts(2026, 12, 30) to 20000L,
            ts(2026, 11, 15) to 50000L,
            ts(2025, 6, 1) to 70000L
        )
        for (p in 0..3) {
            val r = AvgCalc.compute(entries, p, now)
            val sumInWindow = entries.filter { it.first >= r.windowStartMs && it.first < r.windowEndMs }.sumOf { it.second }
            assertEquals("period $p window sum mismatch", r.windowTotalCents, sumInWindow)
        }
    }
}
