package moe.huiguang.pixiv.ui.history

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.effect.CouiFloatingRenderer
import com.itos.coui.effect.CouiFloatingSurface
import com.itos.coui.effect.SpotlightPreset
import com.itos.coui.effect.couiFabFeedback
import com.itos.coui.effect.couiFloatingSurfaces
import com.itos.coui.effect.couiNavigationFeedback
import com.itos.coui.effect.couiToolbarFeedback
import com.itos.coui.effect.rememberCouiSpotlight
import com.itos.coui.floatingactionbutton.CouiFabColor
import com.itos.coui.floatingactionbutton.CouiFabDefaults
import com.itos.coui.floatingtoolbar.CouiFloatingToolbarDefaults
import com.itos.coui.icons.CouiIcons
import com.itos.coui.motion.CouiPressMotion
import com.itos.coui.motion.CouiTouchMotion
import com.itos.coui.motion.couiPressMotion
import com.itos.coui.motion.couiTouchMotion
import com.itos.coui.motion.rememberCouiPressMotion
import com.itos.coui.motion.rememberCouiScaleVisibility
import com.itos.coui.motion.rememberCouiTouchMotion
import com.itos.coui.navigation.CouiNavigationBarDefaults
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.theme.CouiTheme
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.design.icons.LucideThin
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class HistoryPanel { FILTER, SEARCH }

// COUI's internal accessory expansion uses a 0.55 s response and 0.35 bounce.
// Only animate geometry here; COUI still handles the material, fusion and touch response.
@Composable
internal fun rememberPanelLift(open: Boolean): State<Float> = animateFloatAsState(
    targetValue = if (open) 1f else 0f,
    animationSpec = spring(dampingRatio = 0.65f, stiffness = ((2 * PI / 0.55) * (2 * PI / 0.55)).toFloat()),
    visibilityThreshold = 0.001f,
    label = "History panel lift",
)

/** One COUI render node lets the toolbar and the return button fuse with the same bar. */
@Composable
internal fun HistoryControls(
    backdrop: CouiBackdrop,
    panel: HistoryPanel?,
    lift: State<Float>,
    onPanel: (HistoryPanel) -> Unit,
    mask: Int,
    onMask: (Int) -> Unit,
    search: TextFieldState,
    showTop: Boolean,
    onTop: () -> Unit,
    leftHanded: Boolean,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val renderer = remember { CouiFloatingRenderer() }
    val nav = rememberHistoryNode(true)
    val shortcut = rememberHistoryNode(showTop)
    val toolbar = CouiFloatingToolbarDefaults.style(dark)
    val bar = CouiNavigationBarDefaults.material(dark)
    val top = CouiNavigationBarDefaults.coloredActionStyle(
        CouiFabDefaults.containerColor(CouiFabColor.InfraredRemote, dark), dark,
    )
    val normal = if (dark) Color.White else Color.Black
    val blue = CouiTheme.colorSchemeFor(dark).accent
    val mode = remember { Animatable(if (panel == HistoryPanel.SEARCH) 1f else 0f) }
    LaunchedEffect(panel) {
        if (panel == null) return@LaunchedEffect
        val target = if (panel == HistoryPanel.SEARCH) 1f else 0f
        // While open, morph the same capsule in place instead of closing and reopening it.
        if (lift.value < 0.15f) mode.snapTo(target) else mode.animateTo(target, tween(260))
    }
    val filters by remember { derivedStateOf { mode.value < 0.5f } }
    val present by remember(lift) { derivedStateOf { lift.value > 0f } }
    val ready by remember(lift) {
        derivedStateOf { lift.value >= 0.96f && abs(mode.value - 0.5f) >= 0.48f }
    }
    val interactive = ready && panel == (if (filters) HistoryPanel.FILTER else HistoryPanel.SEARCH)
    val popup = rememberHistoryNode(interactive)
    val topMotion = rememberCouiScaleVisibility(showTop)
    val bottom = if (WindowInsets.tappableElement.getBottom(density) > 0) 16.dp else 32.dp
    BoxWithConstraints(
        modifier.windowInsetsPadding(WindowInsets.tappableElement.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(start = 12.dp, end = 12.dp, bottom = bottom)
            .widthIn(max = 372.dp).fillMaxWidth().height(124.dp),
    ) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val size = with(density) { 56.dp.roundToPx().toFloat() }
        val slot = with(density) { 68.dp.roundToPx().toFloat() }
        val barWidth = minOf(172.dp, (maxWidth - 68.dp).coerceAtLeast(0.dp))
        val barPx = with(density) { barWidth.roundToPx().toFloat() }
        val sign = if (leftHanded) -1f else 1f
        fun barBounds(): Rect {
            val center = (width - sign * slot * topMotion.alpha.value) / 2f
            return Rect(center - barPx / 2, height - size, center + barPx / 2, height)
        }
        val filterWidth = minOf(248.dp, maxWidth)
        val filterHeight = CouiFloatingToolbarDefaults.height
        val filterPx = with(density) { filterWidth.roundToPx().toFloat() }
        val filterH = with(density) { filterHeight.roundToPx().toFloat() }
        fun panelBounds(): Rect {
            val progress = lift.value.coerceIn(0f, 1f)
            val targetW = filterPx + (width - filterPx) * mode.value
            val targetH = filterH + (size - filterH) * mode.value
            // Start inside the navigation capsule. Widen only as its upper edge clears the bar.
            val startW = barPx * 0.65f
            val spread = ((progress - 0.35f) / 0.65f).coerceIn(0f, 1f)
            val widthFraction = spread * spread * (3f - 2f * spread)
            val w = (startW + (targetW - startW) * widthFraction).roundToInt().coerceAtLeast(1)
            val h = (targetH * (0.5f + 0.5f * progress)).roundToInt().coerceAtLeast(1)
            val center = barBounds().center
            val x = center.x + (width / 2 - center.x) * progress - w / 2f
            val y = center.y - (slot + (targetH - size) / 2) * lift.value - h / 2f
            return Rect(x, y, x + w, y + h)
        }
        fun topBounds(): Rect {
            val dx = (barPx - size) / 2 + slot * topMotion.alpha.value
            val x = barBounds().center.x + sign * dx - size / 2
            return Rect(x, height - size, x + size, height)
        }
        fun barSurface() = nav.surface(barBounds())
        fun panelSurface(): CouiFloatingSurface {
            val bounds = panelBounds()
            val exposed = ((barBounds().top - bounds.top) / bounds.height).coerceIn(0f, 1f)
            return popup.surface(bounds, alpha = exposed * 2f, visible = present && exposed > 0f)
        }
        fun topSurface() = shortcut.surface(
            topBounds(), topMotion.scale.value, topMotion.alpha.value, topMotion.isPresent,
        )
        Box(
            Modifier.fillMaxSize().couiFloatingSurfaces(
                backdrop = backdrop,
                renderer = renderer,
                materials = listOf(toolbar.material.copy(index = 2), bar.copy(index = 1), top.material.copy(index = 2)),
                shadows = listOf(toolbar.shadow, toolbar.shadow, top.shadow),
                shapes = listOf(toolbar.shape, CouiCapsuleShape, CouiFabDefaults.circleShape),
                contentLayers = listOf(popup.layer, nav.layer, shortcut.layer),
                contourGlowEnabled = toolbar.contourGlowEnabled,
            ) {
                listOf(panelSurface(), barSurface(), topSurface())
            },
        ) {
            if (present) {
                Row(
                    Modifier.layout { measurable, _ ->
                        val bounds = panelBounds()
                        val w = bounds.width.roundToInt()
                        val h = bounds.height.roundToInt()
                        val child = measurable.measure(Constraints.fixed(w, h))
                        layout(w, h) { child.place(0, 0) }
                    }.recordSurface(popup, ::panelSurface, dark, toolbar.lightColor, toolbar.shape)
                        // Reflow the gaps, not the glyphs, so the end icons stay inside the moving caps.
                        .wrapContentHeight(unbounded = true)
                        .fillMaxWidth().height(if (filters) filterHeight else 56.dp)
                        .graphicsLayer {
                            val revealed = ((lift.value - 0.78f) / 0.22f).coerceIn(0f, 1f)
                            val content = if (filters) 1f - 2f * mode.value else 2f * mode.value - 1f
                            alpha = revealed * content.coerceIn(0f, 1f)
                        }
                        .padding(horizontal = if (filters) 6.dp else 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (filters) 4.dp else 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (filters) HistoryFilters(mask, onMask, normal, blue, dark, interactive)
                    else HistorySearch(search, normal, blue, interactive)
                }
            }
            Row(
                Modifier.size(barWidth, 56.dp)
                    .recordSurface(nav, ::barSurface, dark, bar.lightColor, CouiCapsuleShape)
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HistoryAction(stringResource(R.string.history_filter), CouiIcons.Outlined.SliderCustom,
                    if (panel == HistoryPanel.FILTER || mask != 0) blue else normal, dark) { onPanel(HistoryPanel.FILTER) }
                HistoryAction(stringResource(R.string.tab_search), CouiIcons.Outlined.Search,
                    if (panel == HistoryPanel.SEARCH || search.text.isNotEmpty()) blue else normal, dark) { onPanel(HistoryPanel.SEARCH) }
            }
            if (topMotion.isPresent) {
                val source = remember { MutableInteractionSource() }
                Box(Modifier.size(56.dp)
                    .recordSurface(shortcut, ::topSurface, dark, Color.White, CouiFabDefaults.circleShape, fab = true)
                    .couiFabFeedback(dark, source)
                    .clickable(source, indication = null, enabled = showTop, role = Role.Button, onClick = onTop),
                    contentAlignment = Alignment.Center) {
                    Image(LucideThin.ArrowUpToLine, stringResource(R.string.action_scroll_to_top),
                        Modifier.size(24.dp), colorFilter = ColorFilter.tint(top.contentColor))
                }
            }
        }
    }
}

private class HistoryNode(
    val layer: GraphicsLayer,
    val motion: CouiTouchMotion,
    val press: CouiPressMotion,
    val interactive: Boolean,
) {
    fun surface(bounds: Rect, scale: Float = 1f, alpha: Float = 1f, visible: Boolean = true) =
        CouiFloatingSurface(
            bounds.translate(Offset(motion.translationX.value, motion.translationY.value)),
            scaleX = (motion.scaleX.value + press.scale.value - 1f) * scale,
            scaleY = (motion.scaleY.value + press.scale.value - 1f) * scale,
            alpha = alpha.coerceIn(0f, 1f), visible = visible,
        )
}

@Composable
private fun rememberHistoryNode(interactive: Boolean) = HistoryNode(
    rememberGraphicsLayer(), rememberCouiTouchMotion(interactive), rememberCouiPressMotion(), interactive,
)

// The renderer and the hit target must use the same pivot, translation and press scale.
@Composable
private fun Modifier.recordSurface(
    node: HistoryNode, surface: () -> CouiFloatingSurface, dark: Boolean,
    lightColor: Color, shape: Shape, fab: Boolean = false,
): Modifier {
    val (input, drawLight) = rememberCouiSpotlight(
        interactive = node.interactive, dark = dark, color = lightColor,
        preset = if (fab) SpotlightPreset.OpaqueSmall1 else SpotlightPreset.OpaqueSmall2,
    )
    return graphicsLayer {
        val frame = surface()
        translationX = frame.bounds.left
        translationY = frame.bounds.top
        scaleX = frame.scaleX
        scaleY = frame.scaleY
    }.then(
        if (node.interactive) Modifier.couiTouchMotion(node.motion, true).couiPressMotion(node.press).then(input)
        else Modifier,
    ).drawWithContent {
        node.layer.pivotOffset = Offset(size.width / 2, size.height / 2)
        node.layer.record { this@drawWithContent.drawContent() }
    }.clip(shape).drawBehind { drawLight?.invoke(this) }
}

@Composable
private fun RowScope.HistoryFilters(mask: Int, onMask: (Int) -> Unit, normal: Color, blue: Color, dark: Boolean, enabled: Boolean) {
    for (category in HistoryCategory.entries) {
        val (label, icon) = when (category) {
            HistoryCategory.ILLUST -> R.string.filter_illust to CouiIcons.Outlined.Photo
            HistoryCategory.MANGA -> R.string.filter_manga to CouiIcons.Outlined.Album
            HistoryCategory.NOVEL -> R.string.filter_novel to CouiIcons.Filled.BookOpen
            HistoryCategory.AUTHOR -> R.string.work_type_author to CouiIcons.Filled.UserCircle
            HistoryCategory.FEATURE -> R.string.pixivision_title to CouiIcons.Outlined.LayoutSpliced
        }
        val checked = mask and category.bit != 0
        val source = remember { MutableInteractionSource() }
        Box(
            Modifier.weight(1f).height(40.dp)
                .couiToolbarFeedback(dark, source, enabled, pressFeedback = true, maskInset = (-4).dp)
                .toggleable(checked, source, indication = null, enabled = enabled, role = Role.Checkbox) {
                    onMask(mask xor category.bit)
                },
            contentAlignment = Alignment.Center,
        ) {
            Image(icon, stringResource(label), Modifier.size(24.dp),
                colorFilter = ColorFilter.tint(if (checked) blue else normal))
        }
    }
}

@Composable
private fun RowScope.HistoryAction(label: String, icon: ImageVector, tint: Color, dark: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(
        Modifier.weight(1f).height(48.dp).couiNavigationFeedback(dark, source)
            .clickable(source, indication = null, role = Role.Button, onClick = onClick).padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(icon, null, Modifier.size(24.dp), colorFilter = ColorFilter.tint(tint))
        Spacer(Modifier.height(2.dp))
        BasicText(label, style = TextStyle(color = tint, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Medium),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun RowScope.HistorySearch(search: TextFieldState, normal: Color, blue: Color, enabled: Boolean) {
    val requester = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    LaunchedEffect(enabled) {
        if (enabled) requester.requestFocus() else focus.clearFocus()
    }
    val style = TextStyle(fontSize = 16.sp, color = normal)
    Image(CouiIcons.Outlined.Search, null, Modifier.padding(horizontal = 10.dp).size(22.dp),
        colorFilter = ColorFilter.tint(normal))
    BasicTextField(
        state = search,
        enabled = enabled,
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = style,
        cursorBrush = SolidColor(blue),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = { focus.clearFocus() },
        modifier = Modifier.weight(1f).focusRequester(requester),
        decorator = { input ->
            Box(Modifier.height(48.dp), contentAlignment = Alignment.CenterStart) {
                if (search.text.isEmpty()) BasicText(stringResource(R.string.history_search_hint),
                    style = style.copy(color = normal.copy(alpha = 0.52f)), maxLines = 1)
                input()
            }
        },
    )
    if (search.text.isNotEmpty()) Image(CouiIcons.Filled.Close, stringResource(R.string.search_clear),
        Modifier.size(44.dp).clickable(enabled = enabled, role = Role.Button) { search.clearText() }.padding(12.dp),
        colorFilter = ColorFilter.tint(normal))
}
