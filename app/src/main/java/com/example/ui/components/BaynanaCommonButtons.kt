package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.audio.AppSoundEffect
import com.example.core.audio.LocalSoundEffects

/**
 * Unified circular outlined Cancel button matching neighboring confirm buttons in height, shape, and padding.
 */
@Composable
fun CircularCancelButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    borderColor: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.72f),
    contentColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val playSound = LocalSoundEffects.current
    OutlinedButton(
        onClick = {
            playSound(AppSoundEffect.TAP)
            onClick()
        },
        enabled = enabled,
        shape = CircleShape,
        border = BorderStroke(1.3.dp, borderColor),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        modifier = modifier
            .padding(horizontal = 4.dp)
            .defaultMinSize(minWidth = 104.dp, minHeight = 44.dp)
    ) {
        Text(
            text = text,
            maxLines = 2,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Unified circular filled Confirm button matching CircularCancelButton in height, minimum width, and padding.
 */
@Composable
fun CircularConfirmButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors()
) {
    val playSound = LocalSoundEffects.current
    Button(
        onClick = {
            playSound(AppSoundEffect.TAP)
            onClick()
        },
        enabled = enabled,
        shape = CircleShape,
        colors = colors,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        modifier = modifier
            .padding(horizontal = 4.dp)
            .defaultMinSize(minWidth = 104.dp, minHeight = 44.dp)
    ) {
        Text(
            text = text,
            maxLines = 2,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun EqualWidthDialogActionRow(
    cancelText: String,
    confirmText: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    confirmEnabled: Boolean = true,
    confirmColors: ButtonColors = ButtonDefaults.buttonColors(),
    cancelTag: String? = null,
    confirmTag: String? = null
) {
    val playSound = LocalSoundEffects.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth()
    ) {
        OutlinedButton(
            onClick = {
                playSound(AppSoundEffect.TAP)
                onCancel()
            },
            shape = CircleShape,
            border = BorderStroke(1.3.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.72f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 44.dp)
                .then(if (cancelTag != null) Modifier.testTag(cancelTag) else Modifier)
        ) {
            Text(
                text = cancelText,
                maxLines = 2,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                overflow = TextOverflow.Ellipsis
            )
        }
        Button(
            onClick = {
                playSound(AppSoundEffect.TAP)
                onConfirm()
            },
            enabled = confirmEnabled,
            shape = CircleShape,
            colors = confirmColors,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 44.dp)
                .then(if (confirmTag != null) Modifier.testTag(confirmTag) else Modifier)
        ) {
            Text(
                text = confirmText,
                maxLines = 2,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * RTL- and LTR-safe custom tab row with smooth animated underline indicator.
 */
@Composable
fun BaynanaTabRow(
    selectedTabIndex: Int,
    titles: List<String>,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
    icons: List<ImageVector?> = emptyList(),
    tabTestTags: List<String> = emptyList(),
    applyTopStatusBarInset: Boolean = true
) {
    val playSound = LocalSoundEffects.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (applyTopStatusBarInset) {
                        Modifier.windowInsetsPadding(
                            WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top)
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            val count = titles.size.coerceAtLeast(1)
            val safeIndex = selectedTabIndex.coerceIn(0, count - 1)
            val tabWidth = maxWidth / count
            val indicatorOffset by animateDpAsState(
                targetValue = tabWidth * safeIndex,
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                label = "baynana_tab_indicator_offset"
            )

            Row(modifier = Modifier.fillMaxWidth()) {
                titles.forEachIndexed { idx, title ->
                    val selected = idx == safeIndex
                    val icon = icons.getOrNull(idx)
                    val tagModifier = tabTestTags.getOrNull(idx)?.let { Modifier.testTag(it) } ?: Modifier
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .then(tagModifier)
                            .clickable(role = Role.Tab) {
                                playSound(AppSoundEffect.TAB_SWITCH)
                                onSelectTab(idx)
                            }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        ) {
                            if (icon != null) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                            }
                            Text(
                                text = title,
                                maxLines = 2,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                overflow = TextOverflow.Ellipsis,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.align(Alignment.BottomCenter),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = indicatorOffset)
                    .width(tabWidth)
                    .height(3.dp)
                    .padding(horizontal = 16.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}

