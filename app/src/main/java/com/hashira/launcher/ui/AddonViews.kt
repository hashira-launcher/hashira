package com.hashira.launcher.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hashira.launcher.AddonView
import com.hashira.launcher.LauncherViewModel
import com.hashira.launcher.R
import com.hashira.launcher.addons.AddonPlace
import com.hashira.launcher.data.AddonDisplay
import kotlin.math.roundToInt

/** Reports where an indicator is (or null when it is gone), so a touch on it does not open the full list. */
internal typealias AddonBoundsReporter = (key: String, bounds: Rect?) -> Unit

@Composable
private fun StatusDot(color: Int, size: Dp) {
    Box(Modifier.size(size).clip(CircleShape).background(Color(color)))
}

/** Every dot and every emoji gets a slot of the same size, so the text of all indicators lines up whatever they show. */
private val MARK_SLOT = 22.dp

@Composable
private fun Mark(content: @Composable () -> Unit) {
    Box(Modifier.size(MARK_SLOT), contentAlignment = Alignment.Center) { content() }
}

/**
 * What an indicator looks like: a dot, an emoji or both, then the label and the value.
 * Which of them are drawn is the user's choice for each add-on. Every piece is centered in a row of the same height.
 */
@Composable
private fun AddonLook(a: AddonView, modifier: Modifier = Modifier) {
    val text = listOfNotNull(a.label.takeIf { a.showLabel }, a.text.takeIf { a.showValue }).joinToString(" · ")
    Row(modifier.heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
        if (a.showDot) Mark { StatusDot(a.color, 9.dp) }
        if (a.icon != null && a.showIcon) Mark { Text(a.icon, fontSize = 16.sp) }
        if (text.isNotEmpty()) {
            Text(
                text,
                // Without the dot, the color of the text is what shows the state
                color = if (a.showDot) Color.White.copy(alpha = 0.85f) else Color(a.color),
                fontSize = 14.sp,
                style = Legible
            )
        }
    }
}

@Composable
private fun rememberNoRipple() = remember { MutableInteractionSource() }

/** What a screen reader says for an indicator: its label, its value and whether it is OK. */
@Composable
private fun addonDescription(a: AddonView): String {
    val status = stringResource(
        when (a.ok) {
            true -> R.string.addon_ok
            false -> R.string.addon_bad
            null -> R.string.addon_unknown
        }
    )
    return if (a.text != null) "${a.label}: ${a.text}, $status" else "${a.label}, $status"
}

/** A group of indicators in a wrapping row. [boundsKey] names it for [AddonBoundsReporter]. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun ChipGroup(
    boundsKey: String,
    items: List<AddonView>,
    modifier: Modifier,
    vm: LauncherViewModel,
    onDetails: (String) -> Unit,
    onBounds: AddonBoundsReporter
) {
    if (items.isEmpty()) return
    DisposableEffect(boundsKey) { onDispose { onBounds(boundsKey, null) } }
    val noRipple = rememberNoRipple()
    FlowRow(
        modifier.onGloballyPositioned { onBounds(boundsKey, it.boundsInRoot()) },
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        val detailsLabel = stringResource(R.string.addon_details)
        items.forEach { a ->
            val description = addonDescription(a)
            AddonLook(
                a,
                Modifier
                    .semantics(mergeDescendants = true) { contentDescription = description }
                    .combinedClickable(
                        interactionSource = noRipple,
                        indication = null,
                        role = Role.Button,
                        onLongClickLabel = detailsLabel,
                        onLongClick = { onDetails(a.id) },
                        onClick = { vm.addonTap(a.id) }
                    )
                    .padding(vertical = 6.dp)
            )
        }
    }
}

/** Indicators under the header: the default ones and those placed top left, center or right. */
@Composable
internal fun AddonTopRows(
    addons: List<AddonView>,
    display: AddonDisplay,
    vm: LauncherViewModel,
    onDetails: (String) -> Unit,
    onBounds: AddonBoundsReporter
) {
    val shown = addons.filter { !it.paused }
    val default = shown.filter { it.place == AddonPlace.DEFAULT && display != AddonDisplay.DOTS }
    val left = shown.filter { it.place == AddonPlace.TOP_LEFT }
    val center = shown.filter { it.place == AddonPlace.TOP_CENTER }
    val right = shown.filter { it.place == AddonPlace.TOP_RIGHT }
    if (default.isEmpty() && left.isEmpty() && center.isEmpty() && right.isEmpty()) return
    Box(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        ChipGroup("top_default", default, Modifier.align(Alignment.TopStart), vm, onDetails, onBounds)
        ChipGroup("top_left", left, Modifier.align(Alignment.TopStart), vm, onDetails, onBounds)
        ChipGroup("top_center", center, Modifier.align(Alignment.TopCenter), vm, onDetails, onBounds)
        ChipGroup("top_right", right, Modifier.align(Alignment.TopEnd), vm, onDetails, onBounds)
    }
}

/** Indicators at the bottom (left, center, right), the row of dots, and the ones dragged to any place. */
@Composable
internal fun BoxScope.AddonOverlay(
    addons: List<AddonView>,
    display: AddonDisplay,
    insets: WindowInsets,
    edgeMargin: Dp,
    vm: LauncherViewModel,
    onDetails: (String) -> Unit,
    onBounds: AddonBoundsReporter
) {
    val shown = addons.filter { !it.paused }
    val dots = if (display == AddonDisplay.HEADER) emptyList() else shown.filter { it.place == AddonPlace.DEFAULT }
    val left = shown.filter { it.place == AddonPlace.BOTTOM_LEFT }
    val center = shown.filter { it.place == AddonPlace.BOTTOM_CENTER }
    val right = shown.filter { it.place == AddonPlace.BOTTOM_RIGHT }
    if (dots.isNotEmpty() || left.isNotEmpty() || center.isNotEmpty() || right.isNotEmpty()) {
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(insets)
                .padding(horizontal = edgeMargin, vertical = 4.dp)
        ) {
            // Chips sit above the dots when both are shown
            val above = if (dots.isEmpty()) 0.dp else 30.dp
            ChipGroup("bottom_left", left, Modifier.align(Alignment.BottomStart).padding(bottom = above), vm, onDetails, onBounds)
            ChipGroup("bottom_center", center, Modifier.align(Alignment.BottomCenter).padding(bottom = above), vm, onDetails, onBounds)
            ChipGroup("bottom_right", right, Modifier.align(Alignment.BottomEnd).padding(bottom = above), vm, onDetails, onBounds)
            AddonDots(dots, Modifier.align(Alignment.BottomCenter), vm, onDetails, onBounds)
        }
    }
    AddonFree(shown.filter { it.place == AddonPlace.FREE }, vm, onDetails, onBounds)
}

/** A discreet row of colored dots (or emojis), one per add-on. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AddonDots(items: List<AddonView>, modifier: Modifier, vm: LauncherViewModel, onDetails: (String) -> Unit, onBounds: AddonBoundsReporter) {
    if (items.isEmpty()) return
    DisposableEffect(Unit) { onDispose { onBounds("dots", null) } }
    val noRipple = rememberNoRipple()
    Row(
        modifier.onGloballyPositioned { onBounds("dots", it.boundsInRoot()) },
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val detailsLabel = stringResource(R.string.addon_details)
        items.forEach { a ->
            val description = addonDescription(a)
            Box(
                Modifier
                    .size(30.dp)
                    .semantics(mergeDescendants = true) { contentDescription = description }
                    .combinedClickable(
                        interactionSource = noRipple,
                        indication = null,
                        role = Role.Button,
                        onLongClickLabel = detailsLabel,
                        onLongClick = { onDetails(a.id) },
                        onClick = { vm.addonTap(a.id) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (a.icon != null && a.showIcon) Text(a.icon, fontSize = 16.sp) else StatusDot(a.color, 10.dp)
            }
        }
    }
}

/** Indicators the user placed by dragging them: they can be dropped anywhere and remember their place. */
@Composable
private fun AddonFree(items: List<AddonView>, vm: LauncherViewModel, onDetails: (String) -> Unit, onBounds: AddonBoundsReporter) {
    if (items.isEmpty()) return
    var area by remember { mutableStateOf(IntSize.Zero) }
    Box(Modifier.fillMaxSize().onSizeChanged { area = it }) {
        items.forEach { a -> FreeChip(a, area, vm, onDetails, onBounds) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FreeChip(a: AddonView, area: IntSize, vm: LauncherViewModel, onDetails: (String) -> Unit, onBounds: AddonBoundsReporter) {
    val key = "free_${a.id}"
    DisposableEffect(key) { onDispose { onBounds(key, null) } }
    val noRipple = rememberNoRipple()
    // The drag restarts from zero whenever the saved position changes
    var drag by remember(a.id, a.x, a.y) { mutableStateOf(Offset.Zero) }
    val description = addonDescription(a)
    val detailsLabel = stringResource(R.string.addon_details)
    AddonLook(
        a,
        Modifier
            .semantics(mergeDescendants = true) { contentDescription = description }
            .offset { IntOffset((a.x * area.width + drag.x).roundToInt(), (a.y * area.height + drag.y).roundToInt()) }
            .onGloballyPositioned { onBounds(key, it.boundsInRoot()) }
            .pointerInput(a.id, a.x, a.y, area) {
                detectDragGestures(
                    onDragEnd = {
                        if (area.width > 0 && area.height > 0) {
                            vm.setAddonPlace(
                                a.id,
                                AddonPlace.FREE,
                                a.x + drag.x / area.width,
                                a.y + drag.y / area.height
                            )
                        }
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        drag += amount
                    }
                )
            }
            .combinedClickable(
                interactionSource = noRipple,
                indication = null,
                role = Role.Button,
                onLongClickLabel = detailsLabel,
                onLongClick = { onDetails(a.id) },
                onClick = { vm.addonTap(a.id) }
            )
            .padding(6.dp)
    )
}
