package io.github.yzard.momento.app.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

val momentoMediaViewerContentPadding = PaddingValues(top = 104.dp, bottom = 104.dp)

data class MomentoPageTitleAction(
    val contentDescription: String,
    val icon: ImageVector,
    val testTag: String,
    val perform: () -> Unit,
)

@Composable
fun MomentoPageTitle(text: String, shadow: Shadow?, modifier: Modifier) {
    Text(
        text = text,
        modifier = modifier,
        color = MaterialTheme.colorScheme.onBackground,
        style = MaterialTheme.typography.headlineLarge.copy(shadow = shadow),
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun MomentoPageHeader(
    title: String,
    subtitle: String?,
    titleAction: MomentoPageTitleAction?,
    modifier: Modifier,
    leadingContent: (@Composable RowScope.() -> Unit)?,
    trailingContent: (@Composable RowScope.() -> Unit)?,
) {
    val colors = momentoGlassPanelColors()
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingContent != null) {
            leadingContent()
            Spacer(Modifier.width(4.dp))
        }
        val titleColumnModifier = if (titleAction != null) {
            Modifier
                .weight(1f)
                .height(MomentoFloatingSize.REGULAR.height)
                .testTag(titleAction.testTag)
                .clickable(role = Role.Button, onClick = titleAction.perform)
                .semantics { contentDescription = titleAction.contentDescription }
        } else {
            Modifier.weight(1f)
        }
        Column(
            modifier = titleColumnModifier,
            verticalArrangement = Arrangement.Center,
        ) {
            if (titleAction != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MomentoPageTitle(title, null, Modifier.weight(1f, fill = false))
                    Icon(
                        imageVector = titleAction.icon,
                        contentDescription = null,
                        tint = colors.content,
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else {
                MomentoPageTitle(title, null, Modifier.fillMaxWidth())
            }
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = colors.secondaryContent,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailingContent != null) {
            Spacer(Modifier.width(12.dp))
            trailingContent()
        }
    }
}

@Composable
fun MomentoDetailPageHeader(
    title: String,
    subtitle: String?,
    backContentDescription: String,
    enabled: Boolean,
    onBack: () -> Unit,
    modifier: Modifier,
) {
    MomentoGlassBar(modifier) {
        MomentoPageHeader(
            title = title,
            subtitle = subtitle,
            titleAction = null,
            modifier = Modifier,
            leadingContent = {
                MomentoFloatingIconButton(MomentoFloatingSize.REGULAR, Icons.AutoMirrored.Filled.ArrowBack, backContentDescription, onBack, enabled = enabled)
            },
            trailingContent = null,
        )
    }
}

@Composable
fun MomentoActionChip(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val colors = momentoGlassPanelColors()
    val base = Color.Transparent
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val targetContainer = momentoActionChipContainerColor(base, colors, pressed, enabled)
    val container by animateColorAsState(
        targetValue = targetContainer,
        animationSpec = momentoQuickTween(),
        label = "Momento action chip",
    )
    MomentoGlassSurface(
        modifier = modifier
            .height(56.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        shape = CircleShape,
        material = MomentoGlassMaterial.CHROME,
        fillOverride = container,
        elevated = false,
        backdrop = null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

internal fun momentoActionChipContainerColor(
    base: Color,
    colors: GlassPanelColors,
    pressed: Boolean,
    enabled: Boolean,
): Color {
    if (!enabled) return base.copy(alpha = base.alpha * 0.55f)
    if (!pressed) return base
    return colors.selected.compositeOver(base)
}
