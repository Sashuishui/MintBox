package com.mintbox.app.data

import com.mintbox.app.core.Money
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale

/** 解析出来的一行，account/toAccount/category 都是名字，落库时再映射成 id */
data class ImportRow(
    val date: Long,
    val kind: String,
    val amount: Long,
    val account: String,
    val toAccount: String,
    val category: String,
    val note: String,
    val hash: String
)

/** 解析结果，供预览页展示 */
data class ParseOutcome(
    val rows: List<ImportRow>,
    val badLines: Int,
    val encoding: String,
    val delimiter: String,
    val error: String? = null,
    val samples: List<String> = emptyList()
)

/** 计划：哪些行要写入、哪些跳过、要新建什么 */
data class ImportPlan(
    val rows: List<ImportRow>,
    val dupCount: Int,
    val newCategories: List<Pair<String, String>>, // name to kind
    val newAccounts: List<String>,
    val badLines: Int,
    val encoding: String,
    val delimiter: String,
    val monthly: List<Pair<String, Int>> = emptyList(),
    val samples: List<String> = emptyList()
)

object BillParser {

    private val dateFmts = listOf(
        "yyyy-MM-dd HH:mm:ss.SSS",
        "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm", "yyyy-MM-dd",
        "yyyy/M/d HH:mm:ss", "yyyy/M/d HH:mm", "yyyy/M/d",
        "yyyy.MM.dd HH:mm", "yyyy.MM.dd", "yyyyMMddHHmmss", "yyyyMMdd"
    )

    /** 自动识别编码：BOM 优先，其次用「严格解码不报错 + 中文可读」挑一个 */
    fun decode(bytes: ByteArray): Pair<String, String> {
        if (bytes.size >= 2) {
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte())
                return String(bytes, 2, bytes.size - 2, Charset.forName("UTF-16LE")) to "UTF-16LE"
            if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte())
                return String(bytes, 2, bytes.size - 2, Charset.forName("UTF-16BE")) to "UTF-16BE"
            if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte())
                return String(bytes, 3, bytes.size - 3, Charsets.UTF_8) to "UTF-8"
        }
        // 没有 BOM 的 UTF-16：几乎是 ASCII 的那种，隔一个字节就有一个 0
        val pairs = bytes.size / 2
        if (pairs > 20) {
            var evenZero = 0
            var oddZero = 0
            var i = 0
            while (i + 1 < bytes.size) {
                if (bytes[i] == 0.toByte()) evenZero++
                if (bytes[i + 1] == 0.toByte()) oddZero++
                i += 2
            }
            if (oddZero > pairs * 0.3 && evenZero < pairs * 0.1)
                return strict(bytes, "UTF-16LE") ?: (String(bytes, Charset.forName("UTF-16LE")) to "UTF-16LE")
            if (evenZero > pairs * 0.3 && oddZero < pairs * 0.1)
                return strict(bytes, "UTF-16BE") ?: (String(bytes, Charset.forName("UTF-16BE")) to "UTF-16BE")
        }
        // 正常账单：UTF-8 先试，不合法再按 GBK/GB18030 读（国内软件常见）
        for (name in listOf("UTF-8", "GB18030", "GBK")) {
            strict(bytes, name)?.let { return it }
        }
        return String(bytes, Charsets.UTF_8) to "UTF-8"
    }

    /** 严格解码：遇到非法字节就返回 null，用来判断编码对不对 */
    private fun strict(bytes: ByteArray, name: String): Pair<String, String>? {
        return try {
            val cs = Charset.forName(name)
            val dec = cs.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            dec.decode(ByteBuffer.wrap(bytes)).toString() to name
        } catch (e: Exception) {
            null
        }
    }

    fun parse(bytes: ByteArray): ParseOutcome {
        val (text0, enc) = decode(bytes)
        val text = text0.removePrefix("\uFEFF")
        val lines = text.split("\r\n", "\n").filter { it.isNotBlank() }
        if (lines.size < 2) return ParseOutcome(emptyList(), 0, enc, "", "文件是空的，或者只读到一行")

        val first = lines.first()
        val delim = if (first.count { it == '\t' } >= first.count { it == ',' }) '\t' else ','
        val delimName = if (delim == '\t') "Tab" else "逗号"

        val headers = splitLine(first, delim).map { normalizeHeader(it) }
        val idx = resolveHeaders(headers)
        if (idx.date < 0 || idx.amount < 0) {
            return ParseOutcome(
                emptyList(), 0, enc, delimName,
                "没找到「日期」或「金额」列。请确认是 CSV / TSV 账单文件。"
            )
        }

        val out = mutableListOf<ImportRow>()
        val samples = mutableListOf<String>()
        var bad = 0
        for (i in 1 until lines.size) {
            val cells = splitLine(lines[i], delim)
            val row = parseRow(cells, idx)
            if (row == null) {
                bad++
                if (samples.size < 4) samples.add("第${i + 1}行：" + why(cells, idx))
            } else out.add(row)
        }
        return ParseOutcome(
            out, bad, enc, delimName,
            if (out.isEmpty()) "没有可导入的记录" else null,
            samples
        )
    }

    /** 给用户看的「这行为什么没读进来」 */
    private fun why(cells: List<String>, idx: Idx): String {
        fun cell(i: Int): String = if (i >= 0 && i < cells.size) cells[i].trim() else ""
        val date = cell(idx.date)
        if (parseDate(date) == null) return "日期「$date」认不出"
        val amt = cell(idx.amount)
        if (Money.parse(amt.replace("¥", "").replace(",", "").replace("-", "").replace("+", "")) == null)
            return "金额「$amt」认不出"
        val cur = cell(idx.currency)
        if (cur.isNotEmpty() && !cur.equals("CNY", true) && !cur.contains("人民币")) return "货币「$cur」不是人民币"
        return "账户或分类是空的"
    }

    private class Idx(
        val date: Int, val kind: Int, val amount: Int, val category: Int,
        val account: Int, val from: Int, val to: Int, val target: Int,
        val note: Int, val tag: Int, val currency: Int
    )

    private fun normalizeHeader(h: String): String =
        h.removePrefix("\uFEFF").trim().replace(" ", "").replace("　", "").lowercase(Locale.CHINA)

    private fun resolveHeaders(h: List<String>): Idx {
        val used = mutableSetOf<Int>()
        // 先按列名精确找，找不到再退一步用「包含」匹配；绝不反向匹配，
        // 否则「目标账户」会被拆成「账户」抢走账户列
        fun pick(vararg keys: String): Int {
            for (k in keys) {
                val i = h.indexOf(k)
                if (i >= 0 && i !in used) { used.add(i); return i }
            }
            for (k in keys) {
                if (k.length < 2) continue
                val i = h.indices.firstOrNull { j ->
                    j !in used && h[j].length >= 2 && h[j].contains(k)
                } ?: -1
                if (i >= 0) { used.add(i); return i }
            }
            return -1
        }
        val date = pick("日期", "时间", "date", "交易时间", "记账时间")
        val kind = pick("类型", "收支", "收支类型", "type")
        val amount = pick("金额", "金额元", "金额（元）", "金额(元)", "amount", "money")
        val category = pick("分类", "类别", "category")
        val account = pick("账户", "account", "支付账户", "卡号")
        val from = pick("付款", "转出", "付款账户", "from")
        val to = pick("收款", "转入", "收款账户", "to")
        val target = pick("目标账户", "对方账户", "toaccount")
        return Idx(
            date = date,
            kind = kind,
            amount = amount,
            category = category,
            account = account,
            from = from,
            to = to,
            target = target,
            note = pick("备注", "说明", "摘要", "note", "remark"),
            tag = pick("标签", "tag"),
            currency = pick("货币", "币种", "currency")
        )
    }

    private fun splitLine(line: String, delim: Char): List<String> {
        if (delim == '\t') return line.split('\t')
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuote = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuote && i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"'); i++
                    } else inQuote = !inQuote
                }
                c == delim && !inQuote -> { out.add(sb.toString()); sb.clear() }
                else -> sb.append(c)
            }
            i++
        }
        out.add(sb.toString())
        return out
    }

    private fun parseRow(cells: List<String>, idx: Idx): ImportRow? {
        fun cell(i: Int): String = if (i >= 0 && i < cells.size) cells[i].trim() else ""

        val dateRaw = cell(idx.date)
        val date = parseDate(dateRaw) ?: return null

        val cur = cell(idx.currency)
        if (cur.isNotEmpty() && !cur.equals("CNY", true) && !cur.contains("人民币") && cur != "¥") return null

        val amtRaw = cell(idx.amount).replace("¥", "").replace("￥", "").replace(" ", "")
        val negative = amtRaw.startsWith("-") || (amtRaw.startsWith("(") && amtRaw.endsWith(")"))
        val clean = amtRaw.replace("(", "").replace(")", "").replace("-", "").replace("+", "")
        val amount = Money.parse(clean) ?: return null
        if (amount == 0L) return null

        val kindRaw = cell(idx.kind)
        val kind = when {
            kindRaw.contains("转账") || kindRaw.contains("互转") || kindRaw.contains("transfer") -> KIND_TRANSFER
            kindRaw.contains("收入") || kindRaw.contains("income") || kindRaw.contains("入账") -> KIND_INCOME
            kindRaw.contains("支出") || kindRaw.contains("expense") || kindRaw.contains("出账") -> KIND_EXPENSE
            else -> if (negative) KIND_EXPENSE else KIND_INCOME
        }

        val accountCol = cell(idx.account)
        val fromCol = cell(idx.from)
        val toCol = cell(idx.to).ifEmpty { cell(idx.target) }

        val account: String
        val toAccount: String
        if (kind == KIND_TRANSFER) {
            account = fromCol.ifEmpty { accountCol }
            toAccount = toCol
            if (account.isEmpty() || toAccount.isEmpty()) return null
        } else {
            account = accountCol.ifEmpty { fromCol }
            toAccount = ""
            if (account.isEmpty()) return null
        }

        val category = cell(idx.category).ifEmpty { if (kind == KIND_TRANSFER) "" else "其他" }

        var note = cell(idx.note)
        val tag = cell(idx.tag)
        if (tag.isNotEmpty()) {
            val tags = tag.split('|', ',', '，', ' ').map { it.trim() }.filter { it.isNotEmpty() }
            if (tags.isNotEmpty()) note = (note + " #" + tags.joinToString(" #")).trim()
        }

        val hash = hashOf(date, kind, amount, account, toAccount, note)
        return ImportRow(date, kind, amount, account, toAccount, category, note, hash)
    }

    fun parseDate(raw: String): Long? {
        val t = raw.trim()
        if (t.isEmpty()) return null
        for (p in dateFmts) {
            try {
                val f = SimpleDateFormat(p, Locale.CHINA)
                f.isLenient = false
                val d = f.parse(t)
                if (d != null) return d.time
            } catch (e: Exception) {
                // 下一个格式
            }
        }
        return null
    }

    fun hashOf(date: Long, kind: String, amount: Long, account: String, toAccount: String, note: String): String =
        md5("$date|$kind|$amount|$account|$toAccount|$note")

    private fun md5(s: String): String {
        val d = MessageDigest.getInstance("MD5").digest(s.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder()
        for (b in d) sb.append(String.format(Locale.CHINA, "%02x", b))
        return sb.toString()
    }

    /** 按分类名猜一个图标 key（对应 ui.kit 的 categoryIcon），认不出就给个通用图标 */
    fun guessIcon(name: String, kind: String): String {
        val table = listOf(
            "餐饮" to "food", "吃饭" to "food", "外卖" to "food", "早餐" to "food", "午" to "food", "晚" to "food",
            "零食" to "dessert", "水果" to "veg", "买菜" to "grocery", "菜" to "veg", "饮料" to "drink", "咖啡" to "coffee",
            "交通" to "bus", "打车" to "taxi", "地铁" to "subway", "公交" to "bus", "加油" to "fuel", "停车" to "parking",
            "日用" to "daily", "购物" to "shopping", "服饰" to "clothes", "衣" to "clothes", "鞋" to "clothes",
            "化妆" to "beauty", "美容" to "beauty",
            "宠物" to "pet", "猫" to "pet", "狗" to "pet",
            "娱乐" to "game", "游戏" to "game", "电影" to "movie", "旅游" to "flight", "旅行" to "flight",
            "医疗" to "pill", "药" to "pill", "健康" to "hospital", "体检" to "hospital",
            "学习" to "book", "书" to "book", "教育" to "school", "培训" to "school",
            "社交" to "social", "人情" to "gift", "礼" to "gift", "红包" to "redpacket",
            "居住" to "home", "房租" to "home", "房" to "home", "物业" to "building", "水电" to "power",
            "燃气" to "gas", "暖气" to "gas",
            "通讯" to "phone", "话费" to "phone", "流量" to "internet", "宽带" to "internet",
            "办公" to "office", "数码" to "computer", "电子" to "computer",
            "工资" to "salary", "薪" to "salary", "奖金" to "bonus", "兼职" to "parttime", "利息" to "invest",
            "理财" to "invest", "投资" to "invest", "报销" to "receipt", "退款" to "refund",
            "转账" to "transfer", "互转" to "transfer"
        )
        for ((k, v) in table) if (name.contains(k)) return v
        return if (kind == KIND_INCOME) "salary" else "receipt"
    }

    /** 按账户名猜账户类型 */
    fun guessAccountType(name: String): String = when {
        name.contains("微信") -> "wechat"
        name.contains("支付宝") -> "alipay"
        name.contains("花呗") || name.contains("信用") || name.contains("白条") -> "credit"
        name.contains("银行卡") || name.contains("银行") || name.contains("农行") || name.contains("建行") ||
            name.contains("工行") || name.contains("中行") || name.contains("招行") || name.contains("邮储") ||
            name.contains("信用社") || name.contains("饭卡") || name.contains("利宝") || name.contains("余额宝") ||
            name.contains("零钱通") -> "bank"
        name.contains("现金") || name.contains("钱包") -> "cash"
        else -> "other"
    }
}
