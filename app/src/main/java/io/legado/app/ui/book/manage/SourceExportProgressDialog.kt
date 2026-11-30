package io.legado.app.ui.book.manage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.legado.app.R
import io.legado.app.ui.design.components.compose.NgFormActionButton
import io.legado.app.ui.design.components.compose.NgFormActionButtonAppearance
import io.legado.app.ui.design.components.compose.NgGlassDefaults
import io.legado.app.ui.design.components.compose.NgGlassSurface
import io.legado.app.ui.design.components.compose.NgMaterialRole
import io.legado.app.ui.design.theme.NgTheme

data class SourceExportProgressState(
    val title: String,
    val message: String,
    val processed: Int = 0,
    val total: Int = 0,
    val indeterminate: Boolean = false,
)

@Composable
fun SourceExportProgressDialog(
    state: SourceExportProgressState,
    onCancel: (() -> Unit)? = null,
) {
    val primary = Color(NgTheme.colors.primary)
    val primaryText = Color(NgTheme.colors.onSurface)
    val secondaryText = Color(NgTheme.colors.onSurfaceVariant)
    val fraction = if (!state.indeterminate && state.total > 0) {
        (state.processed.toFloat() / state.total.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        NgGlassSurface(
            modifier = Modifier
                .fillMaxWidth(0.86f),
            role = NgMaterialRole.CONTENT,
            shape = RoundedCornerShape(NgTheme.shapes.mediumDp.dp),
            liquidCornerRadius = NgTheme.shapes.mediumDp.dp,
            style = NgGlassDefaults.bookDetailStyle(
                containerColor = colorResource(R.color.ng_surface_card),
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = primary,
                        strokeWidth = 2.4.dp,
                    )
                    Text(
                        text = state.title,
                        color = primaryText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }

                Text(
                    text = state.message,
                    color = secondaryText,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                if (fraction != null) {
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = primary,
                        trackColor = primary.copy(alpha = 0.15f),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "已处理 ${state.processed} / ${state.total}",
                            color = secondaryText,
                            fontSize = 12.sp,
                        )
                        Text(
                            text = "${(fraction * 100f).toInt()}%",
                            color = primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = primary,
                        trackColor = primary.copy(alpha = 0.15f),
                    )
                }

                if (onCancel != null) {
                    Spacer(Modifier.height(2.dp))
                    NgFormActionButton(
                        text = stringResource(R.string.cancel),
                        onClick = onCancel,
                        modifier = Modifier.fillMaxWidth(),
                        appearance = NgFormActionButtonAppearance.SURFACE_CARD,
                    )
                }
            }
        }
    }
}
