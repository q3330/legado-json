package io.legado.app.ui.design.components.compose

import android.app.Activity
import android.content.ContextWrapper
import android.view.View
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnit
import io.legado.app.R
import io.legado.app.ui.design.components.NgDialogVariant
import io.legado.app.ui.design.theme.NgButtonTextPalette
import io.legado.app.ui.design.theme.NgTheme

enum class NgDialogColorMode {
    STANDARD,
    INHERIT_HOST,
}

/** Host-owned colors are opt-in and remain scoped to the dialog tree, including child dialogs. */
val LocalNgDialogColorMode = staticCompositionLocalOf { NgDialogColorMode.STANDARD }
internal val LocalNgDialogContainerColor = staticCompositionLocalOf<Color?> { null }

@Composable
internal fun ngDialogSurfaceColor(): Color {
    val snapshot = NgTheme.snapshot
    val alpha = if (snapshot.isEInk) 1f else snapshot.effects.dialogAlpha
    return (LocalNgDialogContainerColor.current ?: Color(snapshot.colors.dialogContainer))
        .copy(alpha = alpha)
}

@Composable
internal fun ngDialogContentCardColor(): Color {
    val snapshot = NgTheme.snapshot
    val alpha = if (snapshot.isEInk) 1f else snapshot.effects.containerAlpha
    return (LocalNgDialogContainerColor.current ?: Color(snapshot.colors.cardContainer))
        .copy(alpha = alpha)
}

@Composable
internal fun ngDialogBorder(): BorderStroke = BorderStroke(
    width = if (NgTheme.snapshot.isEInk) 1.dp else 0.7.dp,
    color = Color(
        if (NgTheme.snapshot.isEInk) NgTheme.colors.outline else NgTheme.colors.outlineVariant
    ).copy(alpha = if (NgTheme.snapshot.isEInk) 1f else 0.28f),
)

@Composable
internal fun rememberNgDialogBackdropSource(): View? {
    val context = LocalContext.current
    val currentView = LocalView.current
    return remember(context, currentView) {
        val activityRoot = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>()
            .firstOrNull()
            ?.window
            ?.decorView
        activityRoot?.findViewById<View>(R.id.ng_liquid_glass_backdrop_source)
            ?: activityRoot
            ?: currentView.rootView.findViewById(R.id.ng_liquid_glass_backdrop_source)
            ?: currentView.rootView
    }
}

@Composable
internal fun ngDialogGlassStyle(): NgGlassStyle {
    val snapshot = NgTheme.snapshot
    val containerOverride = LocalNgDialogContainerColor.current
    val dialogAlpha = if (snapshot.isEInk) 1f else snapshot.effects.drawerAlpha
    val base = NgGlassDefaults.style(containerAlpha = dialogAlpha)
    return remember(snapshot, containerOverride, base, dialogAlpha) {
        if (containerOverride == null || snapshot.isEInk) {
            base.copy(shadowElevation = snapshot.effects.overlayElevationDp.dp)
        } else {
            val topAlpha = (dialogAlpha + 0.04f).coerceAtMost(1f)
            base.copy(
                containerTop = containerOverride.copy(alpha = topAlpha),
                containerBottom = containerOverride.copy(alpha = dialogAlpha),
                shadowElevation = snapshot.effects.overlayElevationDp.dp,
            )
        }
    }
}

@Composable
private fun NgDialogGlassShell(
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    NgVisualSurface(
        modifier = modifier.fillMaxWidth(),
        role = NgMaterialRole.OVERLAY,
        cornerRadius = cornerRadius,
        shape = shape,
        style = ngDialogGlassStyle(),
        viewBackdropSource = rememberNgDialogBackdropSource(),
        content = content,
    )
}

@Composable
private fun NgDialogTheme(content: @Composable () -> Unit) {
    content()
}

/** 常规弹窗的玻璃态外壳，自动跟随「外观 → 组件材质」（透明玻璃 / 液态玻璃）与全局主题。 */
@Composable
fun NgDialogSurface(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = NgTheme.shapes.extraLargeDp.dp,
    content: @Composable () -> Unit,
) = NgDialogTheme {
    NgDialogGlassShell(
        cornerRadius = cornerRadius,
        modifier = modifier,
    ) {
        content()
    }
}

/** Compose NG 居中弹窗内容外壳；窗口尺寸与遮罩仍由 applyNgDialogWindow 统一处理。 */
@Composable
fun NgDialog(
    title: String?,
    modifier: Modifier = Modifier,
    variant: NgDialogVariant = NgDialogVariant.STANDARD,
    titleFontSize: TextUnit? = null,
    titleFontWeight: FontWeight = FontWeight.Bold,
    titleLineHeight: TextUnit? = null,
    actions: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) = NgDialogTheme {
    val metrics = dialogMetrics(variant)
    val cornerRadius = when (variant) {
        NgDialogVariant.COMPACT_CONFIRMATION,
        NgDialogVariant.SIMPLE_CONFIRMATION -> NgTheme.shapes.largeDp
        NgDialogVariant.CLASSIC_CONFIRMATION -> NgTheme.shapes.mediumDp
        NgDialogVariant.FORM_EDITOR -> NgTheme.shapes.dialogDp
        else -> NgTheme.shapes.extraLargeDp
    }
    NgDialogGlassShell(
        cornerRadius = cornerRadius.dp,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(
                start = metrics.horizontalPadding,
                top = metrics.topPadding,
                end = metrics.horizontalPadding,
                bottom = metrics.bottomPadding,
            ),
        ) {
            if (title != null) {
                Text(
                    text = title,
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(NgTheme.colors.onSurface),
                    fontSize = titleFontSize ?: metrics.titleSize,
                    lineHeight = titleLineHeight ?: metrics.titleLineHeight,
                    fontWeight = titleFontWeight,
                    textAlign = metrics.titleAlignment,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(metrics.titleSpacing))
            }
            content()
            Spacer(Modifier.height(metrics.actionSpacing))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(
                    if (variant == NgDialogVariant.SIMPLE_CONFIRMATION) 0.dp else 10.dp,
                    Alignment.End,
                ),
                verticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        }
    }
}

/** 提示／确认弹窗使用的纯文字操作，保留触控面积但不绘制大按钮容器。 */
@Composable
fun NgDialogTextActionButton(
    text: String,
    onClick: () -> Unit,
    danger: Boolean = false,
    enabled: Boolean = true,
    secondary: Boolean = false,
    modifier: Modifier = Modifier,
    contentColorOverride: Color? = null,
) {
    val snapshot = NgTheme.snapshot
    val preferred = Color(
        when {
            danger -> snapshot.colors.error
            secondary -> snapshot.colors.onSurfaceVariant
            else -> snapshot.colors.primary
        }
    )
    val resolved = if (contentColorOverride != null) {
        contentColorOverride
    } else if (danger && snapshot.isDark && !snapshot.isEInk) {
        val surface = ngDialogSurfaceColor()
        remember(preferred, surface) {
            Color(NgButtonTextPalette.resolveDanger(preferred.toArgb(), surface.toArgb(), isDark = true))
        }
    } else preferred
    val contentColor = resolved.let { if (enabled) it else it.copy(alpha = 0.45f) }
    TextButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        Text(
            text = text,
            color = contentColor,
            fontSize = 16.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
        )
    }
}

/**
 * 顶栏承载保存操作的紧凑输入弹窗。
 *
 * 用于变量等少字段编辑，不套用宽松表单和底部操作栏。
 */
@Composable
fun NgCompactEditorDialog(
    title: String,
    modifier: Modifier = Modifier,
    titleFontSize: TextUnit = 18.sp,
    titleLineHeight: TextUnit = 22.sp,
    titleFontWeight: FontWeight = FontWeight.Medium,
    titleAction: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) = NgDialogTheme {
    NgDialogGlassShell(
        cornerRadius = NgTheme.shapes.extraLargeDp.dp,
        modifier = modifier,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                    color = Color(NgTheme.colors.onSurface),
                    fontSize = titleFontSize,
                    lineHeight = titleLineHeight,
                    fontWeight = titleFontWeight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                titleAction()
            }
            Column(
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                content = content,
            )
        }
    }
}

/** 弹窗分区内的紧凑标题／当前值操作行。 */
@Composable
fun NgDialogValueRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.TextButton(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(0.dp),
        ) {
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                color = Color(if (selected) NgTheme.colors.primary else NgTheme.colors.onSurface),
                fontSize = 17.sp,
                lineHeight = 21.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                textAlign = TextAlign.Start,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (value.isNotEmpty()) {
                Text(
                    text = value,
                    modifier = Modifier.padding(start = 12.dp),
                    color = Color(NgTheme.colors.onSurfaceVariant),
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            trailingContent?.let {
                Spacer(Modifier.width(10.dp))
                it()
            }
        }
    }
}

@Composable
fun NgDialogDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(horizontal = 2.dp),
        thickness = 0.6.dp,
        color = Color(NgTheme.colors.outlineVariant).copy(alpha = 0.26f),
    )
}

private data class NgDialogMetrics(
    val horizontalPadding: androidx.compose.ui.unit.Dp,
    val topPadding: androidx.compose.ui.unit.Dp,
    val bottomPadding: androidx.compose.ui.unit.Dp,
    val titleSize: androidx.compose.ui.unit.TextUnit,
    val titleLineHeight: androidx.compose.ui.unit.TextUnit,
    val titleSpacing: androidx.compose.ui.unit.Dp,
    val actionSpacing: androidx.compose.ui.unit.Dp,
    val titleAlignment: TextAlign,
)

private fun dialogMetrics(variant: NgDialogVariant): NgDialogMetrics = when (variant) {
    NgDialogVariant.STANDARD -> NgDialogMetrics(
        horizontalPadding = 18.dp,
        topPadding = 16.dp,
        bottomPadding = 14.dp,
        titleSize = 20.sp,
        titleLineHeight = 24.sp,
        titleSpacing = 14.dp,
        actionSpacing = 14.dp,
        titleAlignment = TextAlign.Start,
    )

    NgDialogVariant.CONFIRMATION -> NgDialogMetrics(
        horizontalPadding = 18.dp,
        topPadding = 18.dp,
        bottomPadding = 16.dp,
        titleSize = 20.sp,
        titleLineHeight = 24.sp,
        titleSpacing = 14.dp,
        actionSpacing = 16.dp,
        titleAlignment = TextAlign.Center,
    )

    NgDialogVariant.SIMPLE_CONFIRMATION -> NgDialogMetrics(
        horizontalPadding = 12.dp,
        topPadding = 20.dp,
        bottomPadding = 6.dp,
        titleSize = 18.sp,
        titleLineHeight = 22.sp,
        titleSpacing = 0.dp,
        actionSpacing = 12.dp,
        titleAlignment = TextAlign.Center,
    )

    NgDialogVariant.COMPACT_CONFIRMATION -> NgDialogMetrics(
        horizontalPadding = 18.dp,
        topPadding = 16.dp,
        bottomPadding = 14.dp,
        titleSize = 18.sp,
        titleLineHeight = 22.sp,
        titleSpacing = 12.dp,
        actionSpacing = 14.dp,
        titleAlignment = TextAlign.Center,
    )

    NgDialogVariant.CLASSIC_CONFIRMATION -> NgDialogMetrics(
        horizontalPadding = 24.dp,
        topPadding = 18.dp,
        bottomPadding = 10.dp,
        titleSize = 20.sp,
        titleLineHeight = 26.sp,
        titleSpacing = 12.dp,
        actionSpacing = 6.dp,
        titleAlignment = TextAlign.Start,
    )

    NgDialogVariant.EDITOR -> NgDialogMetrics(
        horizontalPadding = 16.dp,
        topPadding = 18.dp,
        bottomPadding = 14.dp,
        titleSize = 20.sp,
        titleLineHeight = 26.sp,
        titleSpacing = 24.dp,
        actionSpacing = 18.dp,
        titleAlignment = TextAlign.Start,
    )

    NgDialogVariant.FORM_EDITOR -> NgDialogMetrics(
        horizontalPadding = 16.dp,
        topPadding = 16.dp,
        bottomPadding = 16.dp,
        titleSize = 24.sp,
        titleLineHeight = 30.sp,
        titleSpacing = 16.dp,
        actionSpacing = 16.dp,
        titleAlignment = TextAlign.Start,
    )

    NgDialogVariant.LONG_CONTENT -> NgDialogMetrics(
        horizontalPadding = 20.dp,
        topPadding = 18.dp,
        bottomPadding = 16.dp,
        titleSize = 20.sp,
        titleLineHeight = 24.sp,
        titleSpacing = 14.dp,
        actionSpacing = 16.dp,
        titleAlignment = TextAlign.Start,
    )
}
