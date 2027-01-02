package com.mintbox.app.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mintbox.app.ui.Route
import com.mintbox.app.ui.kit.AppIcons
import com.mintbox.app.ui.kit.Page
import com.mintbox.app.ui.kit.SectionTitle
import com.mintbox.app.ui.theme.Accent
import com.mintbox.app.ui.theme.AccentSoft
import com.mintbox.app.ui.theme.CardBg
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.Sub
import com.mintbox.app.ui.theme.PageBg

private data class ToolItem(
    val icon: ImageVector,
    val name: String,
    val desc: String,
    val route: Route
)

@Composable
fun ToolsScreen(go: (Route) -> Unit) {
    Page(title = "工具箱", subtitle = "全部本地离线运行") {
        SectionTitle("效率")
        ToolGrid(
            listOf(
                ToolItem(AppIcons.qr, "二维码", "生成 / 从相册识别", Route.ToolQr),
                ToolItem(AppIcons.unit, "单位换算", "长度 重量 存储 进制", Route.ToolUnit),
                ToolItem(AppIcons.media, "媒体工坊", "音视频分离 · 格式互转", Route.ToolMedia),
                ToolItem(AppIcons.date, "日期计算", "间隔天数 / 推算日期", Route.ToolDate),
                ToolItem(AppIcons.text, "文本工具", "去重 去空行 大小写 Base64", Route.ToolText)
            ), go
        )

        SectionTitle("生活")
        ToolGrid(
            listOf(
                ToolItem(AppIcons.loan, "房贷计算", "等额本息 / 等额本金", Route.ToolLoan),
                ToolItem(AppIcons.fuel, "油耗计算", "百公里油耗 / 每公里花费", Route.ToolFuel),
                ToolItem(AppIcons.bmi, "BMI", "体重身高指数", Route.ToolBmi),
                ToolItem(AppIcons.dice, "抽签骰子", "随机决定，不用纠结", Route.ToolDice)
            ), go
        )
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun ToolGrid(items: List<ToolItem>, go: (Route) -> Unit) {
    items.chunked(2).forEach { rowItems ->
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            rowItems.forEach { item ->
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(CardBg)
                        .clickable { go(item.route) }
                        .padding(vertical = 18.dp, horizontal = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(AccentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(item.icon, item.name, tint = Accent, modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(item.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Ink, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(4.dp))
                    Text(item.desc, fontSize = 11.sp, color = Sub, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
            }
            if (rowItems.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
internal fun ResultText(text: String, emphasis: Boolean = true) {
    Text(
        text,
        fontSize = if (emphasis) 18.sp else 13.sp,
        fontWeight = if (emphasis) FontWeight.SemiBold else FontWeight.Normal,
        color = Ink
    )
}

@Composable
internal fun Hint(text: String) {
    Text(text, fontSize = 11.sp, color = Sub)
}

@Composable
internal fun SmallAction(text: String, onClick: () -> Unit) {
    Text(
        text,
        fontSize = 12.sp,
        color = Ink,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(PageBg)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}
