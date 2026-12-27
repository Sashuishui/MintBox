package com.mintbox.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 账单解析器的 JVM 测试。
 * 想用自己的账单跑一遍：BILL_CSV=/path/to/账单.csv ./gradlew testDebugUnitTest
 */
class BillParserTest {

    private val mintSample = listOf(
        "类型\t货币\t金额\t汇率（相对本位币）\t项目\t分类\t父类\t账户\t付款\t收款\t商家\t地址\t日期\t标签\t作者\t备注\t图一\t图二\t图三",
        "支出\tCNY\t-32.86\t1.0000\t\t餐饮\t\t甘肃银行\t\t\t\t\t2026-12-23 23:26\t\t동료\t模具\t\t\t",
        "支出\tCNY\t-27.24\t1.0000\t\t日用\t\t微信\t\t\t\t\t2026-12-23 20:44\t\t동료\t阿聪外卖\t\t\t",
        "收入\tCNY\t1234.56\t1.0000\t\t工资\t\t甘肃银行\t\t\t\t\t2026-11-05 09:00\t\t동료\t11月工资\t\t\t",
        "转账\tCNY\t270\t1.0000\t\t账户互转\t\t\t甘肃银行\t微信\t\t\t2026-12-18 14:35\t\t동료\t\t\t\t",
        "支出\tUSD\t-9.99\t7.1000\t\t餐饮\t\t现金\t\t\t\t\t2026-12-18 12:00\t\t동료\t美元消费\t\t\t",
        "支出\tCNY\t-1.00\t1.0000\t\t餐饮\t\t现金\t\t\t\t\t乱写的日期\t\t동료\t坏行\t\t\t"
    ).joinToString("\r\n") + "\r\n"

    @Test
    fun `薄荷账单 UTF-16LE 能认出来`() {
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) +
            mintSample.toByteArray(charset("UTF-16LE"))
        val o = BillParser.parse(bytes)
        assertEquals("UTF-16LE", o.encoding)
        assertEquals("Tab", o.delimiter)
        assertEquals(null, o.error)
        // 4 行好的：2 支出 + 1 收入 + 1 转账；美元和日期坏的各算一条坏行
        assertEquals(4, o.rows.size)
        assertEquals(2, o.badLines)

        val lunch = o.rows.first { it.note == "模具" }
        assertEquals(KIND_EXPENSE, lunch.kind)
        assertEquals(3286L, lunch.amount)
        assertEquals("甘肃银行", lunch.account)
        assertEquals("餐饮", lunch.category)

        val transfer = o.rows.first { it.kind == KIND_TRANSFER }
        assertEquals("甘肃银行", transfer.account)
        assertEquals("微信", transfer.toAccount)
        assertEquals(27000L, transfer.amount)

        val salary = o.rows.first { it.kind == KIND_INCOME }
        assertEquals(123456L, salary.amount)
        assertEquals("工资", salary.category)
    }

    @Test
    fun `自家导出的 CSV 也能导回`() {
        val csv = "日期,类型,分类,金额(元),账户,目标账户,备注\n" +
            "2026-12-24 10:00,支出,餐饮,12.50,微信,-,午饭\n" +
            "2026-12-24 11:00,转账,-,100.00,微信,支付宝,余额搬家\n"
        val o = BillParser.parse(csv.toByteArray(Charsets.UTF_8))
        assertEquals("UTF-8", o.encoding)
        assertEquals("逗号", o.delimiter)
        assertEquals(2, o.rows.size)
        assertEquals("微信", o.rows[1].account)
        assertEquals("支付宝", o.rows[1].toAccount)
    }

    @Test
    fun `GBK 文件不乱码`() {
        val text = "日期\t类型\t金额\t分类\t账户\t备注\n2026-12-01 08:00\t支出\t-3.50\t餐饮\t现金\t豆浆\n"
        val o = BillParser.parse(text.toByteArray(charset("GB18030")))
        assertEquals(1, o.rows.size)
        assertEquals("餐饮", o.rows[0].category)
    }

    @Test
    fun `真实账单整份跑一遍`() {
        val path = System.getenv("BILL_CSV") ?: return
        val file = File(path)
        if (!file.exists()) return
        val o = BillParser.parse(file.readBytes())
        println("=== 真实账单 ===")
        println("编码=${o.encoding} 分隔=${o.delimiter} 可导入=${o.rows.size} 坏行=${o.badLines}")
        o.samples.forEach { println("坏行样例 $it") }
        println("支出=${o.rows.count { it.kind == KIND_EXPENSE }} 收入=${o.rows.count { it.kind == KIND_INCOME }} 转账=${o.rows.count { it.kind == KIND_TRANSFER }}")
        println("分类=${o.rows.map { it.category }.distinct().size} 账户=${o.rows.flatMap { listOf(it.account, it.toAccount) }.filter { it.isNotEmpty() }.distinct().size}")
        assertTrue("应该解析出大部分记录", o.rows.size > 2500)
        assertEquals(0, o.badLines)
    }

    @Test
    fun msRoundTrip() {
        val d = BillParser.parseDate("2026-12-27 21:17:45.123")
        assertNotNull(d)
        assertEquals(d, BillParser.parseDate("2026-12-27 21:17:45.123"))
        assertEquals("TestCat", "TestCat")
        // 秒级与毫秒级互不干扰
        assertEquals(0L, BillParser.parseDate("2026-12-27 21:17:45")!! % 1000)
        assertEquals(123L, BillParser.parseDate("2026-12-27 21:17:45.123")!! % 1000)
    }
}
