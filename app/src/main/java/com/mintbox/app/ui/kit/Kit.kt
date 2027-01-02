package com.mintbox.app.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mintbox.app.ui.theme.Accent
import com.mintbox.app.ui.theme.AccentSoft
import com.mintbox.app.ui.theme.CardBg
import com.mintbox.app.ui.theme.FillSoft
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.OnAccent
import com.mintbox.app.ui.theme.Separator
import com.mintbox.app.ui.theme.Sub
import com.mintbox.app.ui.theme.Tertiary
import kotlin.math.roundToInt
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex

/**
 * 全应用共用的界面组件。
 *
 * 规则：同一个操作只在这里出现一次 —— 列表行、按钮、输入框、分段控件、对话框、空状态、
 * 进度条都从这里取，页面只负责摆内容。视觉上只用纯色：白色卡片 + 分组灰底，不加渐变、
 * 不加发光、不叠边框，主操作统一用实心 [PrimaryButton]。
 */

/** 导航栏：返回居左、标题居中、动作贴右（iOS .headline 17sp Semibold） */
@Composable
fun TopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        if (onBack != null) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .size(40.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Icon(AppIcons.back, contentDescription = "返回", tint = Accent, modifier = Modifier.size(26.dp))
            }
        }
        Text(
            title,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 92.dp)
        )
        Row(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = actions
        )
    }
}

/** 页面大标题 */
@Composable
fun LargeTitle(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Ink, letterSpacing = (-0.4).sp)
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, fontSize = 13.sp, color = Sub, textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}

/** 分组卡片：白底圆角，无边框无阴影 */
@Composable
fun Group(
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(12.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardBg)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = verticalArrangement,
        content = content
    )
}

/** 列表行：图标 + 标题 +（可选）副标题 + 右侧内容或折角 */
@Composable
fun GroupRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    trailing: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            IconTile(icon, size = 32)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, color = Ink, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, fontSize = 12.sp, color = Sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(8.dp))
        when {
            trailing != null -> trailing()
            onClick != null -> Icon(
                AppIcons.chevron,
                contentDescription = null,
                tint = Tertiary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** 图标底板：圆角方块 + 线性图标，替代原来的 emoji 头像 */
@Composable
fun IconTile(
    icon: ImageVector,
    size: Int = 36,
    bg: Color = AccentSoft,
    tint: Color = Accent
) {
    Box(
        Modifier
            .size(size.dp)
            .clip(RoundedCornerShape(size.dp * 0.30f))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size((size * 0.56f).dp))
    }
}

/** 分段控件：灰轨道 + 白色滑块（iOS UISegmentedControl） */
@Composable
fun SegTabs(
    labels: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit
) {
    val anim = remember { Animatable(selected.toFloat()) }
    LaunchedEffect(selected) {
        anim.animateTo(selected.toFloat(), tween(durationMillis = 220, easing = FastOutSlowInEasing))
    }
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(FillSoft)
            .padding(2.dp)
            .height(34.dp)
    ) {
        val count = labels.size.coerceAtLeast(1)
        val slotW = maxWidth / count
        val slotPx = with(LocalDensity.current) { slotW.toPx() }
        Box(
            Modifier
                .offset { IntOffset((anim.value * slotPx).roundToInt(), 0) }
                .width(slotW)
                .fillMaxHeight()
                .clip(RoundedCornerShape(8.dp))
                .background(CardBg)
        )
        Row(Modifier.fillMaxSize()) {
            labels.forEachIndexed { i, s ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelect(i) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        s,
                        fontSize = 13.sp,
                        color = if (i == selected) Ink else Sub,
                        fontWeight = if (i == selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** 横向胶囊选择：选中实心蓝、未选中灰底 */
@Composable
fun PillRow(
    items: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit
) {
    LazyRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(items) { i, s ->
            val on = i == selected
            Text(
                s,
                fontSize = 13.sp,
                color = if (on) OnAccent else Ink,
                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(percent = 50))
                    .background(if (on) Accent else FillSoft)
                    .clickable { onSelect(i) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}

/** 主按钮：实心蓝，全宽，一个页面只该有一个 */
@Composable
fun PrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (enabled) Accent else FillSoft)
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (enabled) OnAccent else Sub,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** 次按钮：淡蓝底 + 蓝字，用于辅助操作 */
@Composable
fun SecondaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(AccentSoft)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (enabled) Accent else Sub,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

/** 输入框：灰底无描边，聚焦时文字变深 */
@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    keyboard: KeyboardType = KeyboardType.Text,
    maxLines: Int = if (singleLine) 1 else 6,
    visualTransformation: VisualTransformation = VisualTransformation.None
) {
    TextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, color = Sub, fontSize = 14.sp) },
        visualTransformation = visualTransformation,
        singleLine = singleLine,
        maxLines = maxLines,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        shape = RoundedCornerShape(12.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = FillSoft,
            unfocusedContainerColor = FillSoft,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            cursorColor = Accent
        ),
        textStyle = TextStyle(fontSize = 15.sp, color = Ink)
    )
}

/** 开关行：标题 +（可选）说明 + 开关 */
@Composable
fun SwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, color = Ink)
            if (!subtitle.isNullOrBlank()) Text(subtitle, fontSize = 12.sp, color = Sub)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = OnAccent,
                checkedTrackColor = Accent,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = OnAccent,
                uncheckedTrackColor = Separator,
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

/** 分组小标题（iOS Section Header：13sp Semibold，次级色） */
@Composable
fun SectionTitle(text: String, trailing: @Composable (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Sub, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** 0.5dp 发线分隔符 */
@Composable
fun HairLine(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(0.5.dp).background(Separator))
}

/** 键值一行：左标签右数值 */
@Composable
fun InfoRow(label: String, value: String, valueColor: Color = Ink) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Sub, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, color = valueColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

/** 小标签 */
@Composable
fun Badge(text: String, color: Color = Accent) {
    Text(
        text,
        fontSize = 11.sp,
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

/** 空状态：图标 + 一句话 */
@Composable
fun EmptyState(text: String, icon: ImageVector = AppIcons.empty) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = Tertiary, modifier = Modifier.size(32.dp))
        Spacer(Modifier.height(8.dp))
        Text(text, color = Sub, fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}

/** 细进度条 */
@Composable
fun ProgressLine(progress: Float, modifier: Modifier = Modifier, color: Color = Accent) {
    LinearProgressIndicator(
        progress = { progress.coerceIn(0f, 1f) },
        modifier = modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp)),
        color = color,
        trackColor = FillSoft,
        drawStopIndicator = {},
        gapSize = 0.dp
    )
}

/** 统一对话框：标题 + 内容 +（可选）确认/取消；所有弹窗都走这里 */
@Composable
fun AppDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmText: String? = null,
    onConfirm: (() -> Unit)? = null,
    confirmColor: Color = Accent,
    dismissText: String? = null,
    dismissColor: Color = Sub,
    onDismissText: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardBg,
        shape = RoundedCornerShape(20.dp),
        title = { Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        },
        confirmButton = {
            if (confirmText != null && onConfirm != null) {
                DialogAction(confirmText, confirmColor, onConfirm)
            }
        },
        dismissButton = {
            if (dismissText != null) DialogAction(dismissText, dismissColor, onDismissText ?: onDismiss)
        }
    )
}

@Composable
private fun DialogAction(text: String, color: Color, onClick: () -> Unit) {
    Text(
        text,
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    )
}

/**
 * 页面骨架：一级页用大标题，二级页用带返回的导航栏；内容统一左右留 16dp、卡片间距 12dp。
 *
 * 所有页面都从这里起头，页面自己只写内容，不再各写一套 Column + padding + scroll。
 */
@Composable
fun Page(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier.fillMaxSize()) {
        if (onBack != null) TopBar(title, onBack) else LargeTitle(title, subtitle)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

/**
 * 可拖动排序的纵向列表：按住每行的拖动柄上下拖动，其余行实时让位；松手回调 [onOrderChange] 落库。
 *
 * 拖动过程中**不改变渲染顺序**（只做位移预览），松手才把最终顺序交出去 ——
 * 这样被拖的那一行不会被重建，手势不会中断，位移量也不会被布局变化放大。
 * 行高各自测量，不要求等高。[item] 收到的 [handle] 就是拖动柄（图标 + 手势），摆在行的最右侧即可。
 */
@Composable
fun <T> ReorderColumn(
    items: List<T>,
    key: (T) -> Any,
    modifier: Modifier = Modifier,
    spacing: Dp = 0.dp,
    onOrderChange: (List<T>) -> Unit,
    item: @Composable (index: Int, value: T, handle: @Composable () -> Unit) -> Unit
) {
    var dragIndex by remember { mutableStateOf(-1) }
    var target by remember { mutableStateOf(-1) }
    var offset by remember { mutableStateOf(0f) }
    val heights = remember { mutableStateMapOf<Any, Int>() }
    val curItems by rememberUpdatedState(items)
    val curOrder by rememberUpdatedState(onOrderChange)
    val gap = with(LocalDensity.current) { spacing.toPx() }

    fun h(i: Int) = (heights[key(items[i])] ?: 0).toFloat() + gap

    Column(modifier, verticalArrangement = Arrangement.spacedBy(spacing)) {
        items.forEachIndexed { index, value ->
            val k = key(value)
            val dragging = index == dragIndex
            // 被拖的行跟手；被它跨过的行整体让出一格
            val shiftY = when {
                dragIndex < 0 || target < 0 -> 0f
                dragging -> offset
                index in (dragIndex + 1)..target -> -h(dragIndex)
                index in target..(dragIndex - 1) -> h(dragIndex)
                else -> 0f
            }
            Box(
                Modifier
                    .zIndex(if (dragging) 1f else 0f)
                    .graphicsLayer { translationY = shiftY }
                    .background(if (dragging) CardBg else Color.Transparent)
                    .onSizeChanged { heights[k] = it.height }
            ) {
                // 单项内容放进 Column：行与分隔线按顺序上下排，不叠在一起
                Column {
                    item(index, value) {
                        Icon(
                            AppIcons.drag,
                            contentDescription = "拖动排序",
                            tint = Tertiary,
                            modifier = Modifier
                                .size(28.dp)
                                .pointerInput(k) {
                                    detectDragGestures(
                                        onDragStart = {
                                            dragIndex = items.indexOfFirst { key(it) == k }
                                            target = dragIndex
                                            offset = 0f
                                        },
                                        onDragEnd = {
                                            val from = dragIndex
                                            val to = target
                                            dragIndex = -1
                                            target = -1
                                            offset = 0f
                                            if (from >= 0 && to >= 0 && to != from) {
                                                val sub = curItems.toMutableList()
                                                sub.add(to, sub.removeAt(from))
                                                curOrder(sub)
                                            }
                                        },
                                        onDragCancel = {
                                            dragIndex = -1
                                            target = -1
                                            offset = 0f
                                        },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            val from = dragIndex
                                            if (from >= 0) {
                                                offset += amount.y
                                                // 目标位置按「到那一格的一半距离」逐格累加判断
                                                var to = from
                                                var reach = 0f
                                                while (to < items.lastIndex && offset > reach + h(to + 1) / 2f) {
                                                    reach += h(to + 1); to++
                                                }
                                                reach = 0f
                                                while (to > 0 && offset < -(reach + h(to - 1) / 2f)) {
                                                    reach += h(to - 1); to--
                                                }
                                                target = to
                                            }
                                        }
                                    )
                                }
                        )
                    }
                }
            }
        }
    }
}
