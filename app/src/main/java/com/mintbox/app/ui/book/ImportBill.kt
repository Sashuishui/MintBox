package com.mintbox.app.ui.book

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mintbox.app.Store
import com.mintbox.app.core.Dates
import com.mintbox.app.data.BillParser
import com.mintbox.app.data.ImportPlan
import com.mintbox.app.data.KIND_TRANSFER
import com.mintbox.app.data.Repo
import com.mintbox.app.ui.Route
import com.mintbox.app.ui.kit.CardBox
import com.mintbox.app.ui.kit.GhostButton
import com.mintbox.app.ui.kit.HairLine
import com.mintbox.app.ui.kit.InfoRow
import com.mintbox.app.ui.kit.PrimaryButton
import com.mintbox.app.ui.kit.SectionTitle
import com.mintbox.app.ui.kit.TopBar
import com.mintbox.app.ui.theme.ExpenseC
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.MintDeep
import com.mintbox.app.ui.theme.MintSoft
import com.mintbox.app.ui.theme.Sub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ImportBillScreen(back: () -> Unit, go: (Route) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var plan by remember { mutableStateOf<ImportPlan?>(null) }
    var fileName by remember { mutableStateOf("") }
    var doneCount by remember { mutableStateOf<Int?>(null) }
    var doneSkipped by remember { mutableStateOf(0) }
    var doneNewCat by remember { mutableStateOf(0) }
    var doneNewAcc by remember { mutableStateOf(0) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        err = null
        plan = null
        doneCount = null
        scope.launch {
            try {
                val name = runCatching {
                    ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                        val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (i >= 0 && c.moveToFirst()) c.getString(i) else null
                    }
                }.getOrNull() ?: "账单文件"
                val bytes = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }
                if (bytes == null) {
                    err = "这个文件读不出来，换个文件试试"
                    busy = false
                    return@launch
                }
                val outcome = withContext(Dispatchers.Default) { BillParser.parse(bytes) }
                if (outcome.error != null) {
                    err = outcome.error
                    busy = false
                    return@launch
                }
                val p = Repo.planImport(outcome)
                fileName = name
                plan = p
            } catch (e: Exception) {
                err = "解析出错了：${e.message}"
            }
            busy = false
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TopBar("导入外部账单", back)

        CardBox {
            Text("从别的记账软件搬过来", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Ink)
            Text(
                "支持薄荷记账等导出的 CSV / TSV 文件（UTF-16、UTF-8、GBK 自动识别）。" +
                    "导入时会自动补上缺的分类和账户，同一笔账单导第二遍会自动跳过，不会重复记账。",
                fontSize = 11.sp,
                color = Sub
            )
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("支出")
                Chip("收入")
                Chip("转账")
                Chip("去重")
            }
        }

        err?.let {
            CardBox {
                Text(it, fontSize = 12.sp, color = ExpenseC)
            }
        }

        if (busy) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 24.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(color = MintDeep, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("正在读账单…", fontSize = 12.sp, color = Sub)
            }
        }

        // ---------- 导入完成 ----------
        val dc = doneCount
        if (dc != null) {
            CardBox {
                Text("导入完成", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MintDeep)
                InfoRow("写入流水", "$dc 笔")
                if (doneSkipped > 0) InfoRow("跳过重复", "$doneSkipped 笔")
                if (doneNewCat > 0) InfoRow("新建分类", "$doneNewCat 个")
                if (doneNewAcc > 0) InfoRow("新建账户", "$doneNewAcc 个")
                Text(
                    "已经出现在记账首页和账单列表里了，分类可以去「分类管理」再调整。",
                    fontSize = 11.sp,
                    color = Sub
                )
            }
            PrimaryButton("再导一个文件") {
                doneCount = null
                plan = null
                picker.launch(arrayOf("*/*"))
            }
            GhostButton("去看看账单") { go(Route.TxnList) }
        }

        // ---------- 预览 ----------
        val p = plan
        if (p != null && dc == null) {
            val earliest = p.rows.minOfOrNull { it.date }
            val latest = p.rows.maxOfOrNull { it.date }
            val transferCount = p.rows.count { it.kind == KIND_TRANSFER }

            SectionTitle("导入预览")
            CardBox {
                Text(fileName, fontSize = 12.sp, color = Sub, maxLines = 1)
                Spacer(Modifier.height(6.dp))
                InfoRow("可导入", "${p.rows.size} 笔")
                if (p.dupCount > 0) InfoRow("已有、自动跳过", "${p.dupCount} 笔")
                if (p.badLines > 0) InfoRow("读不懂的行", "${p.badLines} 行")
                InfoRow("其中转账", "$transferCount 笔")
                if (earliest != null && latest != null) {
                    InfoRow("时间范围", "${Dates.full(earliest)} ~ ${Dates.full(latest)}")
                }
                InfoRow("文件编码", p.encoding + " / " + p.delimiter)
                if (p.monthly.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "按月：" + p.monthly.take(8).joinToString("  ") { "${it.first} ${it.second}笔" } +
                            if (p.monthly.size > 8) " …共 ${p.monthly.size} 个月" else "",
                        fontSize = 11.sp,
                        color = Sub
                    )
                }
                if (p.samples.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    p.samples.forEach {
                        Text(it, fontSize = 10.sp, color = ExpenseC.copy(alpha = 0.9f))
                    }
                }
            }

            if (p.newCategories.isNotEmpty()) {
                SectionTitle("会自动新建的分类（${p.newCategories.size}）")
                CardBox {
                    Text(
                        p.newCategories.joinToString("、") { it.first },
                        fontSize = 12.sp,
                        color = Ink
                    )
                    Text("导入后可在「分类管理」改名、换图标", fontSize = 11.sp, color = Sub)
                }
            }
            if (p.newAccounts.isNotEmpty()) {
                SectionTitle("会自动新建的账户（${p.newAccounts.size}）")
                CardBox {
                    Text(p.newAccounts.joinToString("、"), fontSize = 12.sp, color = Ink)
                }
            }

            if (p.rows.isEmpty()) {
                CardBox {
                    Text(
                        "这个文件的记录都已经在账本里了，没有新东西可导入。",
                        fontSize = 12.sp,
                        color = Sub
                    )
                }
            } else {
                PrimaryButton("确认导入 ${p.rows.size} 笔") {
                    busy = true
                    scope.launch {
                        try {
                            val n = Repo.applyImport(p)
                            doneSkipped = p.dupCount
                            doneNewCat = p.newCategories.size
                            doneNewAcc = p.newAccounts.size
                            plan = null
                            doneCount = n
                            Store.touch()
                        } catch (e: Exception) {
                            err = "写入失败：${e.message}"
                        }
                        busy = false
                    }
                }
            }
            GhostButton("换个文件") { picker.launch(arrayOf("*/*")) }
        }

        // ---------- 初始 ----------
        if (plan == null && dc == null && !busy) {
            PrimaryButton("选择账单文件") { picker.launch(arrayOf("*/*")) }
            CardBox {
                Text("怎么导出？", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Ink)
                Text(
                    "薄荷记账：更多 → 数据导出 → 账单，得到一个 .csv 文件，直接把那个文件选进来就行。\n" +
                        "其他软件：只要有「日期、金额、类型、分类、账户」这几列，一般都能认出来。",
                    fontSize = 11.sp,
                    color = Sub
                )
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Chip(text: String) {
    Text(
        text,
        fontSize = 10.sp,
        color = MintDeep,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MintSoft)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}
