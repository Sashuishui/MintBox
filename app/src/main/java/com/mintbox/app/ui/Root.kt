package com.mintbox.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mintbox.app.ui.book.AccountsScreen
import com.mintbox.app.ui.book.BookHome
import com.mintbox.app.ui.book.CategoriesScreen
import com.mintbox.app.ui.book.ImportBillScreen
import com.mintbox.app.ui.book.StatsScreen
import com.mintbox.app.ui.book.TxnEdit
import com.mintbox.app.ui.book.TxnList
import com.mintbox.app.ui.download.DownloadScreen
import com.mintbox.app.ui.kit.HairLine
import com.mintbox.app.ui.mine.MineScreen
import com.mintbox.app.ui.theme.Mint
import com.mintbox.app.ui.theme.Sub
import com.mintbox.app.ui.theme.PageBg
import com.mintbox.app.update.Update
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
import kotlin.math.roundToInt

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
}

@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val items: List<Triple<String, ImageVector, Int>> = listOf(
        Triple("记账", Icons.Filled.Home, 0),
        Triple("下载", Icons.Filled.PlayArrow, 1),
        Triple("工具", Icons.Filled.Build, 2),
        Triple("我的", Icons.Filled.Person, 3)
    )

    // 色块位置（单位：第几格），只有滑动动画真正结束才把 settledTab 改成目标页，
    // 这样图标和文字颜色严格在胶囊到位之后才变
    val anim = remember { Animatable(selected.toFloat()) }
    var settledTab by remember { mutableStateOf(selected) }
    LaunchedEffect(selected) {
        anim.animateTo(
            targetValue = selected.toFloat(),
            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
        )
        settledTab = selected
    }

    Column(Modifier.fillMaxWidth().background(Color.White)) {
        HairLine()
        Box(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(Color(0xFFF1F7F4))
                    .padding(4.dp)
            ) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val slotW = maxWidth / items.size
                    val slotPx = with(LocalDensity.current) { slotW.toPx() }

                    // 滑动的胶囊色块
                    Box(
                        Modifier
                            .offset { IntOffset((anim.value * slotPx).roundToInt(), 0) }
                            .width(slotW)
                            .fillMaxHeight()
                            .padding(horizontal = 2.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .background(Mint)
                    )

                    // 前景图标与文字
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
                                        tint = if (on) Color.White else Sub,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    // 「我的」页发现新版本时点个小圆点
                                    if (item.third == 3 && Update.latest != null) {
                                        Box(
                                            Modifier
                                                .offset(x = 4.dp, y = (-2).dp)
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFF26D5B))
                                        )
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = item.first,
                                    fontSize = 11.sp,
                                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (on) Color.White else Sub
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
