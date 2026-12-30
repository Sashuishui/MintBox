package com.mintbox.app.core

import java.util.Calendar

data class AvgStatResult(
    val avgCents: Long,
    val prevAvgCents: Long,
    val windowTotalCents: Long,
    val peakCents: Long,
    val series: List<Long>,
    val windowStartMs: Long,
    val windowEndMs: Long,
    val pointLabels: List<String>,
    val chartTitle: String,
    val totalLabel: String,
    val peakLabel: String,
    val compareLabel: String,
    val changePct: Double?,
    val axisLabels: List<String>
)

/** 均收支纯计算：日均 / 周均 / 月均 / 年均，金额单位为分 */
object AvgCalc {
    const val PERIOD_DAY = 0
    const val PERIOD_WEEK = 1
    const val PERIOD_MONTH = 2
    const val PERIOD_YEAR = 3

    private fun addDays(t: Long, days: Int): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = t
        c.add(Calendar.DAY_OF_MONTH, days)
        return c.timeInMillis
    }

    private fun yearStart(y: Int): Long {
        val c = Calendar.getInstance()
        c.clear()
        c.set(y, Calendar.JANUARY, 1, 0, 0, 0)
        return c.timeInMillis
    }

    private fun yearOf(t: Long): Int {
        val c = Calendar.getInstance()
        c.timeInMillis = t
        return c.get(Calendar.YEAR)
    }

    private fun sumBetween(entries: List<Pair<Long, Long>>, s: Long, e: Long): Long =
        entries.filter { it.first >= s && it.first < e }.sumOf { it.second }

    private fun mdLabel(t: Long): String {
        val c = Calendar.getInstance().apply { timeInMillis = t }
        return "${c.get(Calendar.MONTH) + 1}月${c.get(Calendar.DAY_OF_MONTH)}日"
    }

    private fun weekCn(t: Long): String {
        val c = Calendar.getInstance().apply { timeInMillis = t }
        return "周" + arrayOf("日", "一", "二", "三", "四", "五", "六")[c.get(Calendar.DAY_OF_WEEK) - 1]
    }

    private fun pctOrNull(cur: Long, prev: Long): Double? =
        if (prev <= 0L) null else (cur - prev) * 100.0 / prev

    fun compute(entries: List<Pair<Long, Long>>, periodIdx: Int, nowMs: Long): AvgStatResult {
        val today = Dates.dayStart(nowMs)
        return when (periodIdx) {
            PERIOD_DAY -> {
                // 本周口径：周一 00:00 起至今天，按本周已过天数均摊
                val dow = Calendar.getInstance().apply { timeInMillis = today }.get(Calendar.DAY_OF_WEEK)
                val offsetFromMonday = if (dow == Calendar.SUNDAY) 6 else dow - Calendar.MONDAY
                val dayCount = offsetFromMonday + 1
                val mondayStart = addDays(today, -offsetFromMonday)
                val dayStarts = (0 until dayCount).map { addDays(mondayStart, it) }
                val series = dayStarts.map { st -> sumBetween(entries, st, addDays(st, 1)) }
                val total = series.sum()
                val avg = total / dayCount
                val peak = series.maxOrNull() ?: 0L

                val prevWeekStart = addDays(mondayStart, -7)
                val pTotal = sumBetween(entries, prevWeekStart, mondayStart)
                val pAvg = pTotal / 7

                AvgStatResult(
                    avgCents = avg,
                    prevAvgCents = pAvg,
                    windowTotalCents = total,
                    peakCents = peak,
                    series = series,
                    windowStartMs = mondayStart,
                    windowEndMs = addDays(mondayStart, dayCount),
                    pointLabels = dayStarts.map { "${mdLabel(it)} ${weekCn(it)}" },
                    chartTitle = "本周每日金额走势",
                    totalLabel = "本周累计",
                    peakLabel = "单日峰值",
                    compareLabel = "较上周日均",
                    changePct = pctOrNull(avg, pAvg),
                    axisLabels = if (dayCount >= 3) {
                        listOf(weekCn(dayStarts.first()), weekCn(dayStarts[dayCount / 2]), "今天")
                    } else listOf("", "", "今天")
                )
            }

            PERIOD_WEEK -> {
                val winStart = addDays(today, -27)
                val series = (0 until 4).map { b ->
                    sumBetween(entries, addDays(winStart, b * 7), addDays(winStart, (b + 1) * 7))
                }
                val total = series.sum()
                val avg = total / 4
                val peak = series.maxOrNull() ?: 0L
                val pTotal = sumBetween(entries, addDays(winStart, -28), winStart)
                val pAvg = pTotal / 4

                AvgStatResult(
                    avgCents = avg,
                    prevAvgCents = pAvg,
                    windowTotalCents = total,
                    peakCents = peak,
                    series = series,
                    windowStartMs = winStart,
                    windowEndMs = addDays(winStart, 28),
                    pointLabels = (0 until 4).map { b ->
                        val st = addDays(winStart, b * 7)
                        "${mdLabel(st)}–${mdLabel(addDays(st, 6))}"
                    },
                    chartTitle = "近 4 周各周金额走势",
                    totalLabel = "近 4 周合计",
                    peakLabel = "单周峰值",
                    compareLabel = "较前 4 周",
                    changePct = pctOrNull(avg, pAvg),
                    axisLabels = listOf("4 周前", "2 周前", "本周")
                )
            }

            PERIOD_MONTH -> {
                val key = Dates.monthKey(nowMs)
                val mKeys = (5 downTo 0).map { Dates.shiftMonth(key, -it) }
                val series = mKeys.map { sumBetween(entries, Dates.monthStart(it), Dates.monthEnd(it)) }
                val total = series.sum()
                val avg = total / 6
                val peak = series.maxOrNull() ?: 0L
                val pKeys = (11 downTo 6).map { Dates.shiftMonth(key, -it) }
                val pTotal = pKeys.sumOf { sumBetween(entries, Dates.monthStart(it), Dates.monthEnd(it)) }
                val pAvg = pTotal / 6

                AvgStatResult(
                    avgCents = avg,
                    prevAvgCents = pAvg,
                    windowTotalCents = total,
                    peakCents = peak,
                    series = series,
                    windowStartMs = Dates.monthStart(mKeys.first()),
                    windowEndMs = Dates.monthEnd(key),
                    pointLabels = mKeys.map { "${it.substring(0, 4)}年${it.substring(5).toInt()}月" },
                    chartTitle = "近 6 个月各月金额走势",
                    totalLabel = "近 6 月合计",
                    peakLabel = "单月峰值",
                    compareLabel = "较前 6 个月",
                    changePct = pctOrNull(avg, pAvg),
                    axisLabels = listOf(
                        "${mKeys.first().substring(5).toInt()}月",
                        "${mKeys[2].substring(5).toInt()}月",
                        "本月"
                    )
                )
            }

            else -> {
                val curY = Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.YEAR)
                val years = if (entries.isEmpty()) {
                    listOf(curY)
                } else {
                    val minY = yearOf(entries.minOf { it.first }).coerceAtMost(curY)
                    (maxOf(minY, curY - 2)..curY).toList()
                }
                val n = years.size
                val yearSeries = years.map { y -> sumBetween(entries, yearStart(y), yearStart(y + 1)) }
                val total = yearSeries.sum()
                val avg = total / n
                val prevTotal = sumBetween(entries, yearStart(years.first() - n), yearStart(years.first()))
                val pAvg = prevTotal / n

                val chartSeries: List<Long>
                val pointLabels: List<String>
                val peak: Long
                val chartTitle: String
                val peakLabel: String
                val axis: List<String>
                if (n >= 2) {
                    chartSeries = yearSeries
                    pointLabels = years.map { "${it}年" }
                    peak = yearSeries.maxOrNull() ?: 0L
                    chartTitle = "近 $n 个年度金额走势"
                    peakLabel = "年度峰值"
                    axis = if (n == 2) listOf("${years[0]}年", "", "${years[1]}年")
                    else listOf("${years.first()}年", "${years[n / 2]}年", "${years.last()}年")
                } else {
                    val y = years[0]
                    chartSeries = (0 until 12).map { m ->
                        val s = yearStart(y) .let { st ->
                            Calendar.getInstance().apply {
                                timeInMillis = st
                                add(Calendar.MONTH, m)
                            }.timeInMillis
                        }
                        val e = Calendar.getInstance().apply {
                            timeInMillis = s
                            add(Calendar.MONTH, 1)
                        }.timeInMillis
                        sumBetween(entries, s, e)
                    }
                    pointLabels = (0 until 12).map { "${y}年${it + 1}月" }
                    peak = chartSeries.maxOrNull() ?: 0L
                    chartTitle = "${y} 年各月金额走势"
                    peakLabel = "单月峰值"
                    axis = listOf("1月", "6月", "12月")
                }

                AvgStatResult(
                    avgCents = avg,
                    prevAvgCents = pAvg,
                    windowTotalCents = total,
                    peakCents = peak,
                    series = chartSeries,
                    windowStartMs = yearStart(years.first()),
                    windowEndMs = yearStart(years.last() + 1),
                    pointLabels = pointLabels,
                    chartTitle = chartTitle,
                    totalLabel = "区间累计",
                    peakLabel = peakLabel,
                    compareLabel = if (n == 1) "较去年" else "较上期年均",
                    changePct = pctOrNull(avg, pAvg),
                    axisLabels = axis
                )
            }
        }
    }
}
