package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.agent.ScreenSnapshot
import com.example.data.prefs.ModelInfo
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun StatusDot(
    color: Color,
    pulse: Boolean = false,
    modifier: Modifier = Modifier
) {
    val alpha = if (pulse) {
        val transition = rememberInfiniteTransition(label = "status_pulse")
        val anim by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
            label = "dot_alpha"
        )
        anim
    } else 1f

    Box(
        modifier = modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = alpha))
    )
}

@Composable
fun VoiceEqualizerBars(
    active: Boolean,
    tint: Color = LocalSemanticColors.current.connected,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "voice_eq")
    val h1 by transition.animateFloat(
        initialValue = 5f,
        targetValue = if (active) 16f else 5f,
        animationSpec = infiniteRepeatable(tween(340), RepeatMode.Reverse),
        label = "bar1"
    )
    val h2 by transition.animateFloat(
        initialValue = 14f,
        targetValue = if (active) 6f else 5f,
        animationSpec = infiniteRepeatable(tween(260), RepeatMode.Reverse),
        label = "bar2"
    )
    val h3 by transition.animateFloat(
        initialValue = 7f,
        targetValue = if (active) 18f else 5f,
        animationSpec = infiniteRepeatable(tween(400), RepeatMode.Reverse),
        label = "bar3"
    )

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        EqBar(h1, tint)
        EqBar(h2, tint)
        EqBar(h3, tint)
    }
}

@Composable
private fun EqBar(heightDp: Float, tint: Color) {
    Box(
        modifier = Modifier
            .width(2.5.dp)
            .height(heightDp.dp)
            .clip(CircleShape)
            .background(tint)
    )
}

@Composable
fun RiskBadge(
    label: String,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val (bg, fg) = when (label.lowercase()) {
        "password" -> sem.dangerContainer to sem.danger
        "money", "security", "delete" -> sem.riskContainer to sem.risk
        "send", "change" -> sem.infoContainer to sem.info
        else -> sem.connectedContainer to sem.connected
    }
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(8.dp)
    ) {
        RiskBadgeContent(label = label, fg = fg)
    }
}

@Composable
private fun RiskBadgeContent(label: String, fg: Color) {
    Row(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Shield,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg
        )
    }
}

@Composable
fun SectionLabel(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 4.dp, bottom = 8.dp, top = 4.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenInspectorSheet(
    snapshot: ScreenSnapshot?,
    accessibilityEnabled: Boolean,
    onRefresh: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        ScreenInspectorContent(
            snapshot = snapshot,
            accessibilityEnabled = accessibilityEnabled,
            onRefresh = onRefresh,
            onOpenAccessibilitySettings = onOpenAccessibilitySettings
        )
    }
}

@Composable
private fun ScreenInspectorContent(
    snapshot: ScreenSnapshot?,
    accessibilityEnabled: Boolean,
    onRefresh: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenInspectorHeader(onRefresh = onRefresh)
        if (!accessibilityEnabled) {
            AccessibilityOffBanner(onOpenSettings = onOpenAccessibilitySettings)
        } else {
            ScreenTreePreviewBox(text = snapshot?.compressedText)
        }
    }
}

@Composable
private fun ScreenInspectorHeader(onRefresh: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Screen Tree Inspector",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Compressed Accessibility hierarchy seen by Agent Jenny",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        OutlinedButton(
            onClick = onRefresh,
            modifier = Modifier.testTag("inspector_refresh_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.Refresh,
                contentDescription = "Refresh screen tree",
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text("Scan")
        }
    }
}

@Composable
private fun AccessibilityOffBanner(onOpenSettings: () -> Unit) {
    val sem = LocalSemanticColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = sem.riskContainer,
        border = BorderStroke(1.dp, sem.risk.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        AccessibilityOffBannerBody(onOpenSettings = onOpenSettings)
    }
}

@Composable
private fun AccessibilityOffBannerBody(onOpenSettings: () -> Unit) {
    val sem = LocalSemanticColors.current
    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.AccessibilityNew,
                contentDescription = null,
                tint = sem.risk
            )
            Text(
                text = "Accessibility Service Off",
                style = MaterialTheme.typography.titleSmall,
                color = sem.risk
            )
        }
        Text(
            text = "Enable \"Agent Jenny Screen Control\" in Android Accessibility Settings to capture live window trees and perform tap/type/scroll actions.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Button(
            onClick = onOpenSettings,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier.testTag("inspector_enable_a11y_button")
        ) {
            Text("Open Accessibility Settings")
        }
    }
}

@Composable
private fun ScreenTreePreviewBox(text: String?) {
    val sem = LocalSemanticColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = sem.codeSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 140.dp, max = 380.dp)
    ) {
        Text(
            text = text ?: "Tap Scan to capture the current window.",
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(14.dp)
        )
    }
}

data class ModelPickerState(
    val providerName: String,
    val selectedModelId: String,
    val models: List<ModelInfo>,
    val isFetching: Boolean,
    val fetchError: String?
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelPickerSheet(
    providerName: String,
    selectedModelId: String,
    models: List<ModelInfo>,
    isFetching: Boolean,
    fetchError: String?,
    onSelectModel: (String) -> Unit,
    onFetchLiveModels: () -> Unit,
    onDismiss: () -> Unit
) {
    val state = ModelPickerState(
        providerName = providerName,
        selectedModelId = selectedModelId,
        models = models,
        isFetching = isFetching,
        fetchError = fetchError
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        ModelPickerContent(
            state = state,
            onSelectModel = onSelectModel,
            onFetchLiveModels = onFetchLiveModels,
            onDismiss = onDismiss
        )
    }
}

@Composable
private fun ModelPickerContent(
    state: ModelPickerState,
    onSelectModel: (String) -> Unit,
    onFetchLiveModels: () -> Unit,
    onDismiss: () -> Unit
) {
    val sem = LocalSemanticColors.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(state.models, query) {
        if (query.isBlank()) state.models
        else state.models.filter {
            it.id.contains(query, ignoreCase = true) ||
                it.displayName.contains(query, ignoreCase = true) ||
                it.group.contains(query, ignoreCase = true)
        }
    }
    val grouped = remember(filtered) { filtered.groupBy { it.group } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ModelPickerHeader(
            providerName = state.providerName,
            modelCount = state.models.size,
            isFetching = state.isFetching,
            onFetchLiveModels = onFetchLiveModels
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Filter models (e.g. hydrogen, flash, pro)…") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("model_picker_search")
        )
        state.fetchError?.let { err ->
            Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = sem.danger
            )
        }
        ModelPickerList(
            grouped = grouped,
            selectedModelId = state.selectedModelId,
            onPick = { modelId ->
                onSelectModel(modelId)
                onDismiss()
            }
        )
    }
}

@Composable
private fun ModelPickerHeader(
    providerName: String,
    modelCount: Int,
    isFetching: Boolean,
    onFetchLiveModels: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "$providerName Models",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$modelCount models available",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        OutlinedButton(
            onClick = onFetchLiveModels,
            enabled = !isFetching,
            modifier = Modifier.testTag("model_picker_fetch_button")
        ) {
            if (isFetching) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = "Fetch live models",
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(Modifier.width(6.dp))
            Text("Fetch live")
        }
    }
}

@Composable
private fun ModelPickerList(
    grouped: Map<String, List<ModelInfo>>,
    selectedModelId: String,
    onPick: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        grouped.forEach { (group, groupModels) ->
            ModelGroupSection(
                group = group,
                models = groupModels,
                selectedModelId = selectedModelId,
                onPick = onPick
            )
        }
    }
}

@Composable
private fun ModelGroupSection(
    group: String,
    models: List<ModelInfo>,
    selectedModelId: String,
    onPick: (String) -> Unit
) {
    SectionLabel(group)
    models.forEach { model ->
        ModelOptionCard(
            model = model,
            isSelected = model.id == selectedModelId,
            onClick = { onPick(model.id) }
        )
    }
}

@Composable
private fun ModelOptionCard(
    model: ModelInfo,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val sem = LocalSemanticColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) sem.connectedContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (isSelected) sem.connected.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        ModelOptionBody(model = model, isSelected = isSelected)
    }
}

@Composable
private fun ModelOptionBody(model: ModelInfo, isSelected: Boolean) {
    Column(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        ModelOptionHeader(model = model, isSelected = isSelected)
        Text(
            text = model.id,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (model.description.isNotBlank()) {
            Text(
                text = model.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ModelOptionHeader(model: ModelInfo, isSelected: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = model.displayName,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (model.badge.isNotBlank()) {
            ModelBadgePill(badge = model.badge, isSelected = isSelected)
        }
    }
}

@Composable
private fun ModelBadgePill(badge: String, isSelected: Boolean) {
    val sem = LocalSemanticColors.current
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (isSelected) sem.connected.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Text(
            text = badge.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = if (isSelected) sem.connected else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
