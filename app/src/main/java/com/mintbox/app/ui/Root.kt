package com.mintbox.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mintbox.app.download.DownloadCenter
import com.mintbox.app.ui.book.AccountsScreen
import com.mintbox.app.ui.book.BookHome
import com.mintbox.app.ui.book.CategoriesScreen
import com.mintbox.app.ui.book.ImportBillScreen
import com.mintbox.app.ui.book.StatsScreen
import com.mintbox.app.ui.book.TxnEdit
import com.mintbox.app.ui.book.TxnList
import com.mintbox.app.ui.download.DownloadScreen
import com.mintbox.app.ui.kit.AppDialog
import com.mintbox.app.ui.kit.AppIcons
import com.mintbox.app.ui.mine.MineAboutScreen
import com.mintbox.app.ui.mine.MineConfigScreen
import com.mintbox.app.ui.mine.MineGuideScreen
import com.mintbox.app.ui.mine.MineLedgerScreen
import com.mintbox.app.ui.mine.MineScreen
import com.mintbox.app.ui.mine.MineUpdateScreen
import com.mintbox.app.ui.theme.Accent
import com.mintbox.app.ui.theme.CardBg
import com.mintbox.app.ui.theme.ExpenseC
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.OnAccent
import com.mintbox.app.ui.theme.PageBg
import com.mintbox.app.ui.theme.Sub
import com.mintbox.app.ui.tools.BmiTool
import com.mintbox.app.ui.tools.DateTool
import com.mintbox.app.ui.tools.DiceTool
import com.mintbox.app.ui.tools.FuelTool
import com.mintbox.app.ui.tools.LoanTool
import com.mintbox.app.ui.tools.MediaTool
import com.mintbox.app.ui.tools.QrTool
import com.mintbox.app.ui.tools.TextTool
import com.mintbox.app.ui.tools.ToolsScreen
import com.mintbox.app.ui.tools.UnitTool
import com.mintbox.app.update.Update
import kotlin.math.roundToInt
import com.mintbox.app.ui.mine.MineSettingsScreen

sealed class Route(val tab: Int, val showBar: Boolean = true) {
    data object BookHome : Route(0)
    data object TxnList : Route(0)
    data object Accounts : Route(0)
    data object Stats : Route(0)
    data object Categories : Route(0)
    data object BillImport : Route(0)
    data class TxnEdit(val id: Long = 0L) : Route(0, showBar = false)

    data object Download : Route(1)

    data object Tools : Route(2)
    data object ToolQr : Route(2)
    data object ToolUnit : Route(2)
    data object ToolMedia : Route(2)
    data object ToolDate : Route(2)
    data object ToolText : Route(2)
    data object ToolLoan : Route(2)
    data object ToolFuel : Route(2)
    data object ToolBmi : Route(2)
    data object ToolDice : Route(2)

    data object Mine : Route(3)
    data object MineLedger : Route(3, showBar = false)
    data object MineConfig : Route(3, showBar = false)
    data object MineSettings : Route(3, showBar = false)
    data object MineUpdate : Route(3, showBar = false)
    data object MineAbout : Route(3, showBar = false)
    data object MineGuide : Route(3, showBar = false)
}

@Composable
fun RootScreen() {
    val stack = remember { mutableStateListOf<Route>(Route.BookHome) }
    val current = stack.last()

    val go: (Route) -> Unit = { stack.add(it) }
    val back: () -> Unit = { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    BackHandler(enabled = stack.size > 1) { back() }

    Scaffold(
        containerColor = PageBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (current.showBar) {
                BottomBar(current.tab) { tab ->
                    stack.clear()
                    stack.add(
                        when (tab) {
                            0 -> Route.BookHome
                            1 -> Route.Download
                            2 -> Route.Tools
                            else -> Route.Mine
                        }
                    )
                }
            }
        }
    ) { inner ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(inner)
                .statusBarsPadding()
        ) {
            when (current) {
                is Route.BookHome -> BookHome(go)
                is Route.TxnList -> TxnList(go, back)
                is Route.Accounts -> AccountsScreen(back)
                is Route.Stats -> StatsScreen(back)
                is Route.Categories -> CategoriesScreen(back)
                is Route.BillImport -> ImportBillScreen(back, go)
                is Route.TxnEdit -> TxnEdit(current.id, back)
                is Route.Download -> DownloadScreen()
                is Route.Tools -> ToolsScreen(go)
                is Route.Mine -> MineScreen(go)
                is Route.MineLedger -> MineLedgerScreen(back, go)
                is Route.MineConfig -> MineConfigScreen(back)
                is Route.MineSettings -> MineSettingsScreen(back)
                is Route.MineUpdate -> MineUpdateScreen(back)
                is Route.MineAbout -> MineAboutScreen(back)
                is Route.MineGuide -> MineGuideScreen(back)
                is Route.ToolQr -> QrTool(back)
                is Route.ToolUnit -> UnitTool(back)
                is Route.ToolMedia -> MediaTool(back)
                is Route.ToolDate -> DateTool(back)
                is Route.ToolText -> TextTool(back)
                is Route.ToolLoan -> LoanTool(back)
                is Route.ToolFuel -> FuelTool(back)
                is Route.ToolBmi -> BmiTool(back)
                is Route.ToolDice -> DiceTool(back)
            }
        }
    }

    // 下载完成提示：统一走 AppDialog
    val done = DownloadCenter.doneNotices
    if (done.isNotEmpty()) {
        AppDialog(
            title = if (done.size == 1) "下载完成" else "下载完成（${done.size} 个）",
            onDismiss = { DownloadCenter.clearDoneNotices() },
            confirmText = "知道了",
            onConfirm = { DownloadCenter.clearDoneNotices() }
        ) {
            done.take(4).forEach { info ->
                Text(info.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Ink)
                if (info.path.isNotBlank()) Text("位置：${info.path}", fontSize = 12.sp, color = Sub)
            }
            if (done.size > 4) Text("…等共 ${done.size} 个文件已保存", fontSize = 12.sp, color = Sub)
        }
    }
}

/** 底部胶囊导航：白色胶囊 + 蓝色滑块；滑块到位后图标与文字才变白 */
@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val items: List<Triple<String, ImageVector, Int>> = listOf(
        Triple("记账", AppIcons.tabBook, 0),
        Triple("下载", AppIcons.tabDownload, 1),
        Triple("工具", AppIcons.tabTools, 2),
        Triple("我的", AppIcons.tabMine, 3)
    )

    val anim = remember { Animatable(selected.toFloat()) }
    var settledTab by remember { mutableStateOf(selected) }
    LaunchedEffect(selected) {
        anim.animateTo(selected.toFloat(), tween(durationMillis = 260, easing = FastOutSlowInEasing))
        settledTab = selected
    }

    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(CardBg)
                .padding(4.dp)
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val slotW = maxWidth / items.size
                val slotPx = with(LocalDensity.current) { slotW.toPx() }

                Box(
                    Modifier
                        .offset { IntOffset((anim.value * slotPx).roundToInt(), 0) }
                        .width(slotW)
                        .fillMaxHeight()
                        .padding(horizontal = 2.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(Accent)
                )

                Row(Modifier.fillMaxSize()) {
                    items.forEach { item ->
                        val on = item.third == settledTab
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(percent = 50))
                                .clickable { onSelect(item.third) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(contentAlignment = Alignment.TopEnd) {
                                Icon(
                                    imageVector = item.second,
                                    contentDescription = item.first,
                                    tint = if (on) OnAccent else Sub,
                                    modifier = Modifier.size(21.dp)
                                )
                                if (item.third == 3 && Update.latest != null) {
                                    Box(
                                        Modifier
                                            .offset(x = 4.dp, y = (-2).dp)
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(ExpenseC)
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = item.first,
                                fontSize = 11.sp,
                                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (on) OnAccent else Sub
                            )
                        }
                    }
                }
            }
        }
    }
}
