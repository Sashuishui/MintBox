package com.mintbox.app.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.mintbox.app.ui.theme.ChevronGray
import com.mintbox.app.ui.theme.Ink
import com.mintbox.app.ui.theme.LineC
import com.mintbox.app.ui.theme.Mint
import com.mintbox.app.ui.theme.MintDeep
import com.mintbox.app.ui.theme.BrandGradBottom
import com.mintbox.app.ui.theme.BrandGradTop
import com.mintbox.app.ui.theme.GlassCardBottom
import com.mintbox.app.ui.theme.GlassCardTop
import com.mintbox.app.ui.theme.GlassStroke
import com.mintbox.app.ui.theme.MintSoft
import com.mintbox.app.ui.theme.SegmentTrack
import com.mintbox.app.ui.theme.Sub
import com.mintbox.app.ui.theme.SurfaceSoft
import kotlin.math.roundToInt

/**
 * Apple HIG 导航栏：返回折角居左、标题在屏幕正中央（不受右侧按钮宽度影响）、右侧动作贴右。
 * 17sp Semibold 对应 iOS .headline 导航标题。
 */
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
                Icon(
                    Icons.Filled.KeyboardArrowLeft,
                    contentDescription = "返回",
                    tint = MintDeep,
                    modifier = Modifier.size(28.dp)
                )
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

/** SwiftUI Large Title 风格大标题（按用户要求做视觉居中） */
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
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            title,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = Ink,
            textAlign = TextAlign.Center,
            letterSpacing = (-0.4).sp
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                subtitle,
                fontSize = 13.sp,
                color = Sub,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** iOS 液态玻璃分组卡片：半透明磨砂填充 + 高光边缘 + 柔和彩影 */
@Composable
fun CardBox(
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(12.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier
            .fillMaxWidth()
            .shadow(14.dp, RoundedCornerShape(24.dp), clip = false, ambientColor = Color(0x28443B8F), spotColor = Color(0x30443B8F))
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(GlassCardTop, GlassCardBottom)))
            .border(1.dp, Brush.verticalGradient(listOf(Color(0xEAFFFFFF), Color(0x59FFFFFF), Color(0x99FFFFFF))), RoundedCornerShape(24.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = verticalArrangement,
        content = content
    )
}

/** UISegmentedControl 风格分段控件：浅灰轨道 + 白色圆角滑块动画 */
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
            .background(SegmentTrack)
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
                .shadow(2.dp, RoundedCornerShape(8.dp), clip = false)
                .clip(RoundedCornerShape(8.dp))
                .background(Brush.linearGradient(listOf(Color.White, Color(0xFFF0F6FF))))
                .border(0.8.dp, Color(0xAAFFFFFF), RoundedCornerShape(10.dp))
        )
        Row(Modifier.fillMaxSize()) {
            labels.forEachIndexed { i, s ->
                val on = i == selected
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
                        color = if (on) Ink else Sub,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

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
                color = if (on) Color.White else Ink,
                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(percent = 50))
                    .then(
                        if (on) Modifier.background(Brush.horizontalGradient(listOf(BrandGradTop, BrandGradBottom)))
                        else Modifier.background(SurfaceSoft)
                    )
                    .clickable { onSelect(i) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}

/** iOS App 图标式圆角方（squircle）头像 */
@Composable
fun EmojiAvatar(emoji: String, size: Int = 44, bg: Color = SurfaceSoft) {
    Box(
        Modifier
            .size(size.dp)
            .clip(RoundedCornerShape(size.dp * 0.30f))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Text(emoji, fontSize = (size * 0.45f).sp)
    }
}

@Composable
fun EmptyBox(text: String, emoji: String = "🍃") {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(emoji, fontSize = 30.sp)
        Spacer(Modifier.height(8.dp))
        Text(text, color = Sub, fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}

/** iOS filled 风格输入框：浅灰底、聚焦时薄荷绿描边 */
@Composable
fun MintField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    keyboard: KeyboardType = KeyboardType.Text,
    maxLines: Int = if (singleLine) 1 else 6,
    visualTransformation: VisualTransformation = VisualTransformation.None
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, color = ChevronGray, fontSize = 14.sp) },
        visualTransformation = visualTransformation,
        singleLine = singleLine,
        maxLines = maxLines,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Mint,
            unfocusedBorderColor = Color.Transparent,
            focusedContainerColor = SurfaceSoft,
            unfocusedContainerColor = SurfaceSoft,
            cursorColor = Mint
        ),
        textStyle = TextStyle(fontSize = 15.sp, color = Ink)
    )
}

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
            .then(
                if (enabled) Modifier.background(Brush.horizontalGradient(listOf(BrandGradTop, BrandGradBottom)))
                else Modifier.background(Color(0xFFAECBFA))
            )
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun GhostButton(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MintSoft)
            .clickable { onClick() }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = MintDeep, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

/** iOS 细发线分隔符（0.5dp 物理一像素，颜色用 system separator） */
@Composable
fun HairLine(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(0.5.dp).background(LineC))
}

@Composable
fun InfoRow(label: String, value: String, valueColor: Color = Ink) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Sub, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, color = valueColor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

/** SwiftUI Section Header 风格（左侧小标题 + 右侧操作，贴近卡片上方） */
@Composable
fun SectionTitle(text: String, trailing: @Composable (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = Sub,
            modifier = Modifier.weight(1f)
        )
        trailing?.invoke()
    }
}
