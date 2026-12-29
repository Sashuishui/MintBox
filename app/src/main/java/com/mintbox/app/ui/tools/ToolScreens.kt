package com.mintbox.app.ui.tools

import android.app.DatePickerDialog
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.mintbox.app.core.Dates
import com.mintbox.app.download.Saver
import com.mintbox.app.ui.kit.CardBox
import com.mintbox.app.ui.kit.MintField
import com.mintbox.app.ui.kit.PillRow
import com.mintbox.app.ui.kit.SegTabs
import com.mintbox.app.ui.kit.TopBar
import com.mintbox.app.ui.theme.ExpenseC
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.Mint
import com.mintbox.app.ui.theme.MintDeep
import com.mintbox.app.ui.theme.Sub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.math.BigInteger
import java.util.Calendar
import java.util.Locale
import kotlin.math.pow
import kotlin.random.Random

@Composable
internal fun ToolScaffold(
    title: String,
    back: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TopBar(title, back)
        content()
        Spacer(Modifier.height(24.dp))
    }
}

private fun num(s: String): Double? = s.trim().toDoubleOrNull()

// ---------------- 二维码 ----------------

private fun makeQr(text: String, size: Int = 720): Bitmap {
    val hints = mapOf<EncodeHintType, Any>(
        EncodeHintType.CHARACTER_SET to "UTF-8",
        EncodeHintType.MARGIN to 1,
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M
    )
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
    val pixels = IntArray(size * size)
    for (y in 0 until size) {
        for (x in 0 until size) {
            pixels[y * size + x] = if (matrix[x, y]) 0xFF16241F.toInt() else 0xFFFFFFFF.toInt()
        }
    }
    return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, size, 0, 0, size, size)
    }
}

private fun decodeQr(bmp: Bitmap): String? {
    val w = bmp.width
    val h = bmp.height
    val px = IntArray(w * h)
    bmp.getPixels(px, 0, w, 0, 0, w, h)
    return runCatching {
        val bitmap = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(w, h, px)))
        MultiFormatReader().decode(bitmap, mapOf(DecodeHintType.TRY_HARDER to true)).text
    }.getOrNull()
}

@Composable
fun QrTool(back: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var qr by remember { mutableStateOf<Bitmap?>(null) }
    var decoded by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            msg = ""
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                }.getOrNull()?.let { decodeQr(it) }
            }
            if (result.isNullOrBlank()) msg = "没识别到二维码" else decoded = result
        }
    }

    ToolScaffold("二维码", back) {
        CardBox {
            Text("生成", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            MintField(text, { text = it }, "输入文字或网址", singleLine = false)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallAction("生成") {
                    if (text.isBlank()) {
                        msg = "先输入内容"
                    } else {
                        scope.launch {
                            val bmp = withContext(Dispatchers.Default) {
                                runCatching { makeQr(text) }.getOrNull()
                            }
                            if (bmp == null) msg = "内容太长，二维码放不下，建议控制在 400 字以内" else {
                                qr = bmp
                                msg = ""
                            }
                        }
                    }
                }
                SmallAction("保存到相册") {
                    val b = qr ?: return@SmallAction
                    scope.launch {
                        val file = File(ctx.cacheDir, "qr.png")
                        withContext(Dispatchers.IO) {
                            FileOutputStream(file).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
                            Saver.save("二维码_${System.currentTimeMillis()}.png", "image/png", "image", file)
                        }
                        msg = "已保存到 Pictures/盒记"
                    }
                }
            }
            if (msg.isNotBlank()) Hint(msg)
            qr?.let {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = it.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.size(220.dp)
                    )
                }
            }
        }

        CardBox {
            Text("识别", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallAction("从相册选图") {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                SmallAction("复制结果") {
                    if (decoded.isNotBlank()) {
                        ctx.getSystemService(ClipboardManager::class.java)
                            ?.setPrimaryClip(android.content.ClipData.newPlainText("qr", decoded))
                        msg = "已复制"
                    }
                }
            }
            Hint("不申请相机权限，用相册里的截图识别即可")
            if (decoded.isNotBlank()) ResultText(decoded, emphasis = false)
        }
    }
}

// ---------------- 单位换算 ----------------

private val unitGroups: List<Pair<String, List<Pair<String, Double>>>> = listOf(
    "长度" to listOf("mm" to 0.001, "cm" to 0.01, "m" to 1.0, "km" to 1000.0, "英寸" to 0.0254, "英尺" to 0.3048),
    "重量" to listOf("克" to 0.001, "千克" to 1.0, "吨" to 1000.0, "斤" to 0.5, "磅" to 0.45359237),
    "面积" to listOf("平方米" to 1.0, "平方厘米" to 0.0001, "公顷" to 10000.0, "亩" to 666.6667, "平方英尺" to 0.0929),
    "存储" to listOf("KB" to 1024.0, "MB" to 1048576.0, "GB" to 1073741824.0, "TB" to 1099511627776.0),
    "温度" to listOf("℃" to 0.0, "℉" to 0.0, "K" to 0.0)
)

@Composable
fun UnitTool(back: () -> Unit) {
    var group by remember { mutableStateOf(0) }
    var from by remember { mutableStateOf(0) }
    var to by remember { mutableStateOf(1) }
    var value by remember { mutableStateOf("1") }

    val radixGroup = unitGroups.size
    val groups = unitGroups.map { it.first } + "进制"

    ToolScaffold("单位换算", back) {
        SegTabs(groups, group) {
            group = it
            from = 0
            to = 1
        }

        if (group == radixGroup) {
            RadixBody()
        } else {
            val units = unitGroups[group].second
            val v = num(value)

            fun convert(): String {
                val x = v ?: return "—"
                if (group == 4) {
                    val celsius = when (from) {
                        0 -> x
                        1 -> (x - 32) * 5 / 9
                        else -> x - 273.15
                    }
                    val out = when (to) {
                        0 -> celsius
                        1 -> celsius * 9 / 5 + 32
                        else -> celsius + 273.15
                    }
                    return String.format(Locale.CHINA, "%.2f %s", out, units[to].first)
                }
                val base = x * units[from].second
                val out = base / units[to].second
                return String.format(Locale.CHINA, "%.6f %s", out, units[to].first).trimEnd('0').trimEnd('.')
            }

            CardBox {
                MintField(value, { value = it }, "输入数值", keyboard = KeyboardType.Decimal)
                Text("从", fontSize = 12.sp, color = Sub)
                PillRow(units.map { it.first }, from) { from = it }
                Text("到", fontSize = 12.sp, color = Sub)
                PillRow(units.map { it.first }, to) { to = it }
                ResultText(convert())
            }
        }
    }
}

// ---------------- 进制转换 ----------------

private val radixBases = listOf(2, 8, 10, 16)

private fun radixLabel(b: Int): String = when (b) {
    2 -> "二进制（2）"
    8 -> "八进制（8）"
    10 -> "十进制（10）"
    else -> "十六进制（16）"
}

private fun cleanDigits(raw: String): Pair<String, Boolean>? {
    var s = raw.trim().lowercase().replace(" ", "").replace(",", "").replace("_", "")
    var neg = false
    if (s.startsWith("-")) {
        neg = true
        s = s.substring(1)
    }
    for (pre in listOf("0x", "0b", "0o")) {
        if (s.length > 2 && s.startsWith(pre)) s = s.substring(2)
    }
    if (s.isEmpty()) return null
    return s to neg
}

private fun toDecimal(digits: String, base: Int): BigInteger? {
    var v = BigInteger.ZERO
    val b = BigInteger.valueOf(base.toLong())
    for (ch in digits) {
        val d = "0123456789abcdef".indexOf(ch)
        if (d < 0 || d >= base) return null
        v = v.multiply(b).add(BigInteger.valueOf(d.toLong()))
    }
    return v
}

/** 其他进制 → 十进制：按权展开 */
private fun weightedSteps(digits: String, base: Int, dec: BigInteger): List<String> {
    val out = mutableListOf<String>()
    val parts = mutableListOf<String>()
    for ((i, ch) in digits.withIndex()) {
        val d = "0123456789abcdef".indexOf(ch)
        if (d <= 0) continue
        val p = digits.length - 1 - i
        parts.add(if (p == 0) "$d" else "$d×$base^$p")
    }
    if (parts.isEmpty()) {
        out.add("每一位都是 0 → 十进制 0")
    } else {
        if (digits.length > 10) out.add("共 ${digits.length} 位，下面只列出非零位：")
        out.add(parts.joinToString(" + "))
        out.add("= $dec")
    }
    return out
}

/** 十进制 → 其他进制：除基取余 */
private fun divideSteps(dec: BigInteger, base: Int): List<String> {
    val out = mutableListOf<String>()
    if (dec.signum() == 0) {
        out.add("0 除以任何数余数都是 0 → 结果 0")
        return out
    }
    val b = BigInteger.valueOf(base.toLong())
    val rems = StringBuilder()
    var n = dec
    var guard = 0
    while (n.signum() > 0) {
        if (guard >= 40) {
            out.add("…位数过多，只保留结果")
            break
        }
        val q = n.divide(b)
        val r = n.mod(b)
        val rs = r.toString(base).uppercase()
        out.add("$n ÷ $base = $q 余 $rs")
        rems.append(rs)
        n = q
        guard++
    }
    out.add("商为 0，停止")
    out.add("余数自下往上读 → ${rems.reverse()}")
    return out
}

@Composable
fun RadixTool(back: () -> Unit) {
    ToolScaffold("进制转换", back) { RadixBody() }
}

@Composable
private fun RadixBody() {
    val ctx = LocalContext.current
    var raw by remember { mutableStateOf("") }
    var src by remember { mutableStateOf(2) }
    var stepBase by remember { mutableStateOf(10) }
    var msg by remember { mutableStateOf("") }

    val cleaned = cleanDigits(raw)
    val value: BigInteger? = cleaned?.let { toDecimal(it.first, src)?.let { v -> if (it.second) v.negate() else v } }

    CardBox {
        MintField(raw, { raw = it }, "输入数字，如 1010 / ff / 0x1F")
        Text("原进制", fontSize = 12.sp, color = Sub)
        PillRow(radixBases.map { "$it" }, radixBases.indexOf(src)) { src = radixBases[it] }
        Hint("支持 2 / 8 / 10 / 16 进制，可带 0x、0b、0o 前缀，16 进制大小写均可")
        if (raw.isNotBlank() && value == null) {
            Text("输入不符合 $src 进制规则", fontSize = 12.sp, color = ExpenseC)
        }
    }

    val v = value
    if (v != null) {
        CardBox {
            Text("换算结果", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            radixBases.forEach { b ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(radixLabel(b), fontSize = 11.sp, color = Sub, modifier = Modifier.padding(end = 10.dp))
                    Text(
                        v.toString(b).uppercase(Locale.ROOT),
                        fontSize = 14.sp,
                        color = Ink,
                        fontWeight = if (b == src) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            SmallAction("复制全部结果") {
                val text = radixBases.joinToString("\n") {
                    "${radixLabel(it)}：${v.toString(it).uppercase(Locale.ROOT)}"
                }
                ctx.getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(android.content.ClipData.newPlainText("radix", text))
                msg = "已复制"
            }
            if (msg.isNotBlank()) Hint(msg)
        }

        CardBox {
            Text("运算步骤", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            Text("查看换算到哪个进制的步骤", fontSize = 11.sp, color = Sub)
            val targets = radixBases.filter { it != src }
            val idx = targets.indexOf(stepBase).let { if (it < 0) 0 else it }
            val effTarget = targets[idx]
            PillRow(targets.map { "$it 进制" }, idx) { stepBase = targets[it] }

            val neg = v.signum() < 0
            val absV = v.abs()
            val steps = if (effTarget == 10) {
                val baseSteps = weightedSteps(cleaned!!.first, src, absV)
                if (neg) baseSteps.dropLast(1) + "= -$absV" else baseSteps
            } else {
                val head = listOf("先把 $src 进制展开成绝对值 $absV（最后结果带负号）：")
                val divSteps = divideSteps(absV, effTarget).map { line ->
                    if (neg && line.startsWith("余数自下往上读 → ")) "余数自下往上读 → -" + line.substringAfter("余数自下往上读 → ")
                    else line
                }
                head + divSteps
            }
            steps.forEach { line ->
                Text(line, fontSize = 11.sp, color = Sub)
            }
        }
    }
}

// ---------------- 日期计算 ----------------

@Composable
fun DateTool(back: () -> Unit) {
    val ctx = LocalContext.current
    var a by remember { mutableStateOf(System.currentTimeMillis()) }
    var b by remember { mutableStateOf(System.currentTimeMillis()) }
    var base by remember { mutableStateOf(System.currentTimeMillis()) }
    var days by remember { mutableStateOf("30") }

    fun pick(initial: Long, onPick: (Long) -> Unit) {
        val c = Calendar.getInstance().apply { timeInMillis = initial }
        DatePickerDialog(
            ctx,
            { _, y, m, d ->
                onPick(Calendar.getInstance().apply {
                    timeInMillis = initial
                    set(Calendar.YEAR, y)
                    set(Calendar.MONTH, m)
                    set(Calendar.DAY_OF_MONTH, d)
                }.timeInMillis)
            },
            c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    val diffDays = ((Dates.dayStart(b) - Dates.dayStart(a)) / 86400000L)
    val target = Calendar.getInstance().apply {
        timeInMillis = base
        add(Calendar.DAY_OF_MONTH, num(days)?.toInt() ?: 0)
    }.timeInMillis

    ToolScaffold("日期计算", back) {
        CardBox {
            Text("两个日期相差", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Dates.full(a).take(10), fontSize = 13.sp, color = Ink, modifier = Modifier.weight(1f).clickable { pick(a) { a = it } })
                Text("到", fontSize = 12.sp, color = Sub)
                Spacer(Modifier.size(8.dp))
                Text(Dates.full(b).take(10), fontSize = 13.sp, color = Ink, modifier = Modifier.weight(1f).clickable { pick(b) { b = it } })
            }
            ResultText("${if (diffDays < 0) -diffDays else diffDays} 天")
            Hint("点日期可修改")
        }

        CardBox {
            Text("日期推算", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            Text(Dates.full(base).take(10), fontSize = 13.sp, color = Ink, modifier = Modifier.clickable { pick(base) { base = it } })
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MintField(
                    days,
                    { input -> days = input.filterIndexed { i, ch -> ch.isDigit() || (ch == '-' && i == 0) } },
                    "天数，可为负",
                    keyboard = KeyboardType.Text
                )
            }
            ResultText(Dates.full(target))
            Hint("正数往后推，负数往前推")
        }
    }
}

// ---------------- 文本工具 ----------------

@Composable
fun TextTool(back: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }

    ToolScaffold("文本工具", back) {
        CardBox {
            MintField(text, { text = it }, "粘贴文本", singleLine = false)
            Hint("字符 ${text.length} · 不含空白 ${text.count { !it.isWhitespace() }} · 行 ${if (text.isEmpty()) 0 else text.lines().size}")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallAction("去重行") {
                    text = text.lines().distinct().joinToString("\n")
                    msg = "已去重"
                }
                SmallAction("去空行") {
                    text = text.lines().filter { it.isNotBlank() }.joinToString("\n")
                    msg = "已去空行"
                }
                SmallAction("转大写") { text = text.uppercase() }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallAction("转小写") { text = text.lowercase() }
                SmallAction("Base64 编码") {
                    text = Base64.encodeToString(text.toByteArray(), Base64.NO_WRAP)
                    msg = "已编码"
                }
                SmallAction("Base64 解码") {
                    text = runCatching {
                        String(Base64.decode(text.trim(), Base64.DEFAULT))
                    }.getOrElse {
                        msg = "不是合法的 Base64"
                        text
                    }
                }
            }
            if (msg.isNotBlank()) Hint(msg)
        }
    }
}

// ---------------- 房贷 ----------------

@Composable
fun LoanTool(back: () -> Unit) {
    var amount by remember { mutableStateOf("100") }      // 万元
    var rate by remember { mutableStateOf("3.1") }        // 年利率 %
    var years by remember { mutableStateOf("30") }
    var type by remember { mutableStateOf(0) }            // 0 等额本息 1 等额本金

    val p = (num(amount) ?: 0.0) * 10000
    val r = (num(rate) ?: 0.0) / 100 / 12
    val n = ((num(years) ?: 0.0) * 12).toInt()

    val monthly: Double = if (p <= 0 || n <= 0) 0.0 else if (type == 0) {
        if (r == 0.0) p / n else p * r * (1 + r).pow(n) / ((1 + r).pow(n) - 1)
    } else {
        p / n + p * r
    }
    val totalInterest: Double = if (p <= 0 || n <= 0) 0.0 else if (type == 0) {
        monthly * n - p
    } else {
        p * r * (n + 1) / 2
    }

    ToolScaffold("房贷计算", back) {
        CardBox {
            SegTabs(listOf("等额本息", "等额本金"), type) { type = it }
            MintField(amount, { amount = it }, "贷款金额（万元）", keyboard = KeyboardType.Decimal)
            MintField(rate, { rate = it }, "年利率（%）", keyboard = KeyboardType.Decimal)
            MintField(years, { years = it }, "贷款年限（年）", keyboard = KeyboardType.Number)
        }
        CardBox {
            Text(if (type == 0) "每月月供" else "首月月供", fontSize = 12.sp, color = Sub)
            ResultText("¥ ${String.format(Locale.CHINA, "%,.2f", monthly)}")
            if (n <= 0 || p <= 0) {
                Hint("请把贷款金额和年限填成大于 0 的数")
            } else {
                Hint(
                    if (type == 0) "总利息 ¥${String.format(Locale.CHINA, "%,.0f", totalInterest)} · 还款总额 ¥${String.format(Locale.CHINA, "%,.0f", p + totalInterest)}"
                    else "每月递减约 ¥${String.format(Locale.CHINA, "%.2f", p / n * r)} · 总利息 ¥${String.format(Locale.CHINA, "%,.0f", totalInterest)}"
                )
            }
            Hint("按商业贷款、按月计息估算，实际以银行为准")
        }
    }
}

// ---------------- 油耗 ----------------

@Composable
fun FuelTool(back: () -> Unit) {
    var lastKm by remember { mutableStateOf("") }
    var curKm by remember { mutableStateOf("") }
    var liters by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }

    val distance = ((num(curKm) ?: 0.0) - (num(lastKm) ?: 0.0))
    val l100 = if (distance > 0) (num(liters) ?: 0.0) / distance * 100 else 0.0
    val costPerKm = if (distance > 0) (num(liters) ?: 0.0) * (num(price) ?: 0.0) / distance else 0.0

    ToolScaffold("油耗计算", back) {
        CardBox {
            MintField(lastKm, { lastKm = it }, "上次里程（km）", keyboard = KeyboardType.Decimal)
            MintField(curKm, { curKm = it }, "本次里程（km）", keyboard = KeyboardType.Decimal)
            MintField(liters, { liters = it }, "本次加油量（L）", keyboard = KeyboardType.Decimal)
            MintField(price, { price = it }, "油价（元/L，可空）", keyboard = KeyboardType.Decimal)
        }
        CardBox {
            ResultText(String.format(Locale.CHINA, "%.2f L/100km", l100))
            Hint("行驶 ${String.format(Locale.CHINA, "%.0f", distance)} km")
            if (costPerKm > 0) Hint(String.format(Locale.CHINA, "每公里油费 ¥%.2f", costPerKm))
        }
    }
}

// ---------------- BMI ----------------

@Composable
fun BmiTool(back: () -> Unit) {
    var height by remember { mutableStateOf("170") }
    var weight by remember { mutableStateOf("65") }

    val h = (num(height) ?: 0.0) / 100
    val w = num(weight) ?: 0.0
    val bmi = if (h > 0) w / (h * h) else 0.0
    val level = when {
        bmi <= 0 -> "—"
        bmi < 18.5 -> "偏瘦"
        bmi < 24 -> "正常"
        bmi < 28 -> "偏胖"
        else -> "肥胖"
    }

    ToolScaffold("BMI", back) {
        CardBox {
            MintField(height, { height = it }, "身高（cm）", keyboard = KeyboardType.Decimal)
            MintField(weight, { weight = it }, "体重（kg）", keyboard = KeyboardType.Decimal)
        }
        CardBox {
            ResultText(String.format(Locale.CHINA, "%.1f", bmi))
            Text(level, fontSize = 14.sp, color = MintDeep, fontWeight = FontWeight.Medium)
            Hint("中国成人标准：<18.5 偏瘦，18.5–23.9 正常，24–27.9 偏胖，≥28 肥胖")
        }
    }
}

// ---------------- 抽签骰子 ----------------

@Composable
fun DiceTool(back: () -> Unit) {
    var tab by remember { mutableStateOf(0) }
    var dice by remember { mutableStateOf(1) }
    var pool by remember { mutableStateOf("火锅\n烧烤\n面条\n炒菜") }
    var picked by remember { mutableStateOf("") }
    var rolling by remember { mutableStateOf(false) }

    ToolScaffold("抽签骰子", back) {
        SegTabs(listOf("骰子", "抽签"), tab) { tab = it }

        if (tab == 0) {
            CardBox {
                Text("点击掷骰子", fontSize = 12.sp, color = Sub)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFFF2F2F7))
                        .clickable {
                            rolling = true
                            dice = Random.nextInt(1, 7)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        when (dice) {
                            1 -> "⚀"; 2 -> "⚁"; 3 -> "⚂"; 4 -> "⚃"; 5 -> "⚄"; else -> "⚅"
                        },
                        fontSize = 64.sp,
                        color = Mint
                    )
                }
                Hint(if (rolling) "本次结果：$dice 点 · 再点一次重掷" else "点上面的区域开始")
            }
        } else {
            CardBox {
                MintField(pool, { pool = it }, "每行一个候选项", singleLine = false)
                SmallAction("抽一个") {
                    val items = pool.lines().map { it.trim() }.filter { it.isNotEmpty() }
                    picked = if (items.isEmpty()) "先写几个候选项" else items[Random.nextInt(items.size)]
                }
                if (picked.isNotBlank()) ResultText(picked)
            }
        }
    }
}
