package com.voicereminder.app.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.voicereminder.app.data.ReminderEntity
import com.voicereminder.app.data.RepeatInterval
import com.voicereminder.app.voice.ModelStatus
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    uiState: ReminderUiState,
    snackbarHostState: SnackbarHostState,
    onMicClick: () -> Unit,
    onAddManual: (String, Long, RepeatInterval) -> Unit,
    onUpdateReminder: (ReminderEntity, String, Long, RepeatInterval) -> Unit,
    onSaveVoiceDraft: (String, Long, RepeatInterval, String, String) -> Unit,
    onDismissVoiceDraft: () -> Unit,
    onToggleComplete: (ReminderEntity) -> Unit,
    onDeleteReminder: (ReminderEntity) -> Unit,
    onAddDictionaryRule: (String, String) -> Unit,
    onRemoveDictionaryRule: (String) -> Unit,
    onTestSentence: (String) -> Unit,
    onImportModelsClick: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onTriggerOffScreenServiceTest: () -> Unit
) {
    var showManualDialog by remember { mutableStateOf(false) }
    var editingReminder by remember { mutableStateOf<ReminderEntity?>(null) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showCompleted by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "VoiceReminder",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        val isOfflineReady = uiState.modelStatus?.isReady == true
                        Text(
                            text = if (isOfflineReady) "100% Offline Ready" else "Model Setup Needed",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOfflineReady) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showSettingsDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings and Offline Setup"
                        )
                    }
                }
            )
        },
        bottomBar = {
            VoiceBottomBar(
                isListening = uiState.isListening,
                isTranscribing = uiState.isTranscribing,
                amplitude = uiState.micAmplitude,
                onMicClick = onMicClick,
                onAddClick = { showManualDialog = true }
            )
        }
    ) { innerPadding ->
        val hasAnyTask = uiState.overdue.isNotEmpty() ||
            uiState.today.isNotEmpty() ||
            uiState.upcoming.isNotEmpty() ||
            uiState.completed.isNotEmpty()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (!uiState.canScheduleExactAlarms || uiState.modelStatus?.isReady == false) {
                SetupBanner(
                    missingModel = uiState.modelStatus?.isReady == false,
                    missingExactAlarm = !uiState.canScheduleExactAlarms,
                    onOpenSetup = { showSettingsDialog = true }
                )
            }

            if (!hasAnyTask) {
                EmptyTasksState(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (uiState.overdue.isNotEmpty()) {
                        item(key = "header_overdue") {
                            SectionHeader(
                                title = "Overdue",
                                count = uiState.overdue.size,
                                isUrgent = true
                            )
                        }
                        items(uiState.overdue, key = { it.id }) { item ->
                            SwipeableTaskCard(
                                reminder = item,
                                isOverdue = true,
                                onToggleComplete = { onToggleComplete(item) },
                                onEdit = { editingReminder = item },
                                onDelete = { onDeleteReminder(item) }
                            )
                        }
                    }

                    if (uiState.today.isNotEmpty()) {
                        item(key = "header_today") {
                            SectionHeader(title = "Today", count = uiState.today.size)
                        }
                        items(uiState.today, key = { it.id }) { item ->
                            SwipeableTaskCard(
                                reminder = item,
                                isOverdue = false,
                                onToggleComplete = { onToggleComplete(item) },
                                onEdit = { editingReminder = item },
                                onDelete = { onDeleteReminder(item) }
                            )
                        }
                    }

                    if (uiState.upcoming.isNotEmpty()) {
                        item(key = "header_upcoming") {
                            SectionHeader(title = "Upcoming", count = uiState.upcoming.size)
                        }
                        items(uiState.upcoming, key = { it.id }) { item ->
                            SwipeableTaskCard(
                                reminder = item,
                                isOverdue = false,
                                onToggleComplete = { onToggleComplete(item) },
                                onEdit = { editingReminder = item },
                                onDelete = { onDeleteReminder(item) }
                            )
                        }
                    }

                    if (uiState.completed.isNotEmpty()) {
                        item(key = "header_completed") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showCompleted = !showCompleted }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Completed (${uiState.completed.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Icon(
                                    imageVector = if (showCompleted) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = "Toggle completed",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (showCompleted) {
                            items(uiState.completed, key = { it.id }) { item ->
                                SwipeableTaskCard(
                                    reminder = item,
                                    isOverdue = false,
                                    onToggleComplete = { onToggleComplete(item) },
                                    onEdit = { editingReminder = item },
                                    onDelete = { onDeleteReminder(item) }
                                )
                            }
                        }
                    }

                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }

    if (showManualDialog) {
        TaskEditorDialog(
            dialogTitle = "New Reminder",
            initialTitle = "",
            initialTimeMillis = System.currentTimeMillis() + 3_600_000L,
            initialRepeat = RepeatInterval.NONE,
            onDismiss = { showManualDialog = false },
            onSave = { title, time, repeat ->
                onAddManual(title, time, repeat)
                showManualDialog = false
            }
        )
    }

    editingReminder?.let { current ->
        TaskEditorDialog(
            dialogTitle = "Edit Reminder",
            initialTitle = current.title,
            initialTimeMillis = current.scheduledAtMillis,
            initialRepeat = current.repeatEnum(),
            onDismiss = { editingReminder = null },
            onSave = { title, time, repeat ->
                onUpdateReminder(current, title, time, repeat)
                editingReminder = null
            }
        )
    }

    uiState.reviewDraft?.let { draft ->
        VoiceReviewSheet(
            draft = draft,
            onDismiss = onDismissVoiceDraft,
            onSave = { title, time, repeat ->
                onSaveVoiceDraft(
                    title,
                    time,
                    repeat,
                    draft.rawTranscript,
                    draft.correctedSentence
                )
            }
        )
    }

    if (showSettingsDialog) {
        SetupAndDictionaryDialog(
            modelStatus = uiState.modelStatus,
            canExactAlarm = uiState.canScheduleExactAlarms,
            dictionary = uiState.dictionary,
            onAddDictionaryRule = onAddDictionaryRule,
            onRemoveDictionaryRule = onRemoveDictionaryRule,
            onTestSentence = { sentence ->
                showSettingsDialog = false
                onTestSentence(sentence)
            },
            onImportModelsClick = onImportModelsClick,
            onOpenExactAlarmSettings = onOpenExactAlarmSettings,
            onOpenBatterySettings = onOpenBatterySettings,
            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
            onTriggerOffScreenServiceTest = {
                showSettingsDialog = false
                onTriggerOffScreenServiceTest()
            },
            onDismiss = { showSettingsDialog = false }
        )
    }
}

@Composable
private fun SetupBanner(
    missingModel: Boolean,
    missingExactAlarm: Boolean,
    onOpenSetup: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        onClick = onOpenSetup
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (missingModel) "Offline voice model needed" else "Exact alarm permission needed",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    text = if (missingModel && missingExactAlarm) {
                        "Tap to import Whisper ONNX files and enable exact alarms"
                    } else if (missingModel) {
                        "Tap to import Whisper ONNX files (works 100% offline)"
                    } else {
                        "Tap to allow exact reminders in Android Settings"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, count: Int, isUrgent: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp, start = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (isUrgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
            shape = CircleShape,
            color = if (isUrgent) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        ) {
            Text(
                text = count.toString(),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                color = if (isUrgent) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableTaskCard(
    reminder: ReminderEntity,
    isOverdue: Boolean,
    onToggleComplete: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart || value == SwipeToDismissBoxValue.StartToEnd) {
                onDelete()
                true
            } else {
                false
            }
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete",
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    ) {
        TaskCard(
            reminder = reminder,
            isOverdue = isOverdue,
            onToggleComplete = onToggleComplete,
            onEdit = onEdit,
            onDelete = onDelete
        )
    }
}

@Composable
private fun TaskCard(
    reminder: ReminderEntity,
    isOverdue: Boolean,
    onToggleComplete: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (isOverdue) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onToggleComplete,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = if (reminder.isCompleted) {
                        Icons.Rounded.CheckCircle
                    } else {
                        Icons.Rounded.RadioButtonUnchecked
                    },
                    contentDescription = "Toggle done",
                    tint = if (reminder.isCompleted) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onEdit),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = reminder.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (reminder.isCompleted) TextDecoration.LineThrough else null,
                    color = if (reminder.isCompleted) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AccessTime,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = if (isOverdue) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = formatTimestamp(reminder.scheduledAtMillis),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isOverdue) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }

                    if (reminder.repeatEnum() != RepeatInterval.NONE) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Repeat,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = reminder.repeatEnum().label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }

                if (reminder.rawTranscript.isNotBlank() &&
                    reminder.correctedTranscript.isNotBlank() &&
                    !reminder.rawTranscript.equals(reminder.correctedTranscript, ignoreCase = true)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = "Auto-corrected sentence",
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Fixed: \"${reminder.correctedTranscript}\"",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            IconButton(
                onClick = onEdit,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit task",
                    modifier = Modifier.size(19.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Remove task",
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun VoiceBottomBar(
    isListening: Boolean,
    isTranscribing: Boolean,
    amplitude: Float,
    onMicClick: () -> Unit,
    onAddClick: () -> Unit
) {
    val pulseScale by animateFloatAsState(
        targetValue = if (isListening) 1f + (amplitude * 0.22f) else 1f,
        label = "micPulse"
    )

    Surface(
        tonalElevation = 4.dp,
        shadowElevation = 8.dp,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedVisibility(visible = isListening || isTranscribing) {
                Row(
                    modifier = Modifier.padding(bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isTranscribing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Fixing sentence & extracting time…",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Listening offline… tap to stop",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Spacer(modifier = Modifier.size(48.dp))

                FilledIconButton(
                    onClick = onMicClick,
                    modifier = Modifier
                        .size(64.dp)
                        .scale(pulseScale),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isListening) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = if (isListening) "Stop recording" else "Speak reminder",
                        modifier = Modifier.size(30.dp)
                    )
                }

                FilledIconButton(
                    onClick = onAddClick,
                    modifier = Modifier.size(48.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add task manually",
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyTasksState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            modifier = Modifier.size(72.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "No reminders yet",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Tap the mic and say something like:\n\"Remind me tomorrow at 7:30 AM to take medicine\"",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VoiceReviewSheet(
    draft: VoiceReviewDraft,
    onDismiss: () -> Unit,
    onSave: (String, Long, RepeatInterval) -> Unit
) {
    val context = LocalContext.current
    var title by remember(draft) { mutableStateOf(draft.taskTitle) }
    var scheduledMillis by remember(draft) { mutableLongStateOf(draft.scheduledAtMillis) }
    var repeat by remember(draft) { mutableStateOf(draft.repeatInterval) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Confirm Voice Task",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Heard: \"${draft.rawTranscript}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Fixed: \"${draft.correctedSentence}\"",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Task") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            OutlinedButton(
                onClick = { pickDateTime(context, scheduledMillis) { scheduledMillis = it } },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.AccessTime, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (draft.hasExplicitTime) {
                        formatTimestamp(scheduledMillis)
                    } else {
                        "${formatTimestamp(scheduledMillis)} (default — tap to set)"
                    }
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RepeatInterval.entries.forEach { option ->
                    FilterChip(
                        selected = repeat == option,
                        onClick = { repeat = option },
                        label = { Text(option.label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { onSave(title, scheduledMillis, repeat) },
                    enabled = title.isNotBlank()
                ) {
                    Text("Save Reminder")
                }
            }
        }
    }
}

@Composable
private fun TaskEditorDialog(
    dialogTitle: String,
    initialTitle: String,
    initialTimeMillis: Long,
    initialRepeat: RepeatInterval,
    onDismiss: () -> Unit,
    onSave: (String, Long, RepeatInterval) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf(initialTitle) }
    var timeMillis by remember { mutableLongStateOf(initialTimeMillis) }
    var repeat by remember { mutableStateOf(initialRepeat) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Task title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = { pickDateTime(context, timeMillis) { timeMillis = it } },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.AccessTime, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(formatTimestamp(timeMillis))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RepeatInterval.entries.forEach { option ->
                        FilterChip(
                            selected = repeat == option,
                            onClick = { repeat = option },
                            label = { Text(option.label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, timeMillis, repeat) },
                enabled = title.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun SetupAndDictionaryDialog(
    modelStatus: ModelStatus?,
    canExactAlarm: Boolean,
    dictionary: Map<String, String>,
    onAddDictionaryRule: (String, String) -> Unit,
    onRemoveDictionaryRule: (String) -> Unit,
    onTestSentence: (String) -> Unit,
    onImportModelsClick: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onTriggerOffScreenServiceTest: () -> Unit,
    onDismiss: () -> Unit
) {
    var wrongWord by remember { mutableStateOf("") }
    var rightWord by remember { mutableStateOf("") }
    var testText by remember { mutableStateOf("remind to call mom two morrow at seven thirty p m") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Offline Setup & Sentence Fixer") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "1. Offline Voice Model (Whisper + Silero VAD)",
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    text = if (modelStatus?.isReady == true) {
                        "Loaded: ${modelStatus.encoderName}, ${modelStatus.decoderName}" +
                            if (modelStatus.hasSileroVad) " + Silero VAD" else ""
                    } else {
                        "Select your Whisper ONNX files (encoder, decoder, tokens.txt, and optional silero_vad.onnx) from phone storage."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilledTonalButton(
                    onClick = onImportModelsClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Import Offline Model Files")
                }

                Text(
                    text = "2. Off-Screen & Alarm Reliability",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenExactAlarmSettings,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (canExactAlarm) "Alarms OK" else "Allow Alarms")
                    }
                    OutlinedButton(
                        onClick = onOpenBatterySettings,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Battery")
                    }
                }
                OutlinedButton(
                    onClick = onOpenAccessibilitySettings,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Enable Volume-Down Off-Screen Trigger")
                }
                OutlinedButton(
                    onClick = onTriggerOffScreenServiceTest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Test Off-Screen Background Capture")
                }

                Text(
                    text = "3. Personal Dictionary (Auto-Fix Missed Words)",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = wrongWord,
                        onValueChange = { wrongWord = it },
                        label = { Text("Heard") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = rightWord,
                        onValueChange = { rightWord = it },
                        label = { Text("Fix to") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Button(
                    onClick = {
                        onAddDictionaryRule(wrongWord, rightWord)
                        wrongWord = ""
                        rightWord = ""
                    },
                    enabled = wrongWord.isNotBlank() && rightWord.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Add Auto-Fix Rule")
                }

                dictionary.forEach { (heard, fixed) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "\"$heard\" → \"$fixed\"",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { onRemoveDictionaryRule(heard) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete rule",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Text(
                    text = "4. Test Sentence Fixer & Time Parser",
                    style = MaterialTheme.typography.labelLarge
                )
                OutlinedTextField(
                    value = testText,
                    onValueChange = { testText = it },
                    label = { Text("Simulated broken speech") },
                    modifier = Modifier.fillMaxWidth()
                )
                FilledTonalButton(
                    onClick = { onTestSentence(testText) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Run Fixer & Preview Task")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

private fun pickDateTime(
    context: Context,
    initialMillis: Long,
    onPicked: (Long) -> Unit
) {
    val zone = ZoneId.systemDefault()
    val current = Instant.ofEpochMilli(initialMillis).atZone(zone).toLocalDateTime()

    DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            TimePickerDialog(
                context,
                { _, hourOfDay, minute ->
                    val chosen = LocalDateTime.of(year, month + 1, dayOfMonth, hourOfDay, minute)
                    onPicked(chosen.atZone(zone).toInstant().toEpochMilli())
                },
                current.hour,
                current.minute,
                false
            ).show()
        },
        current.year,
        current.monthValue - 1,
        current.dayOfMonth
    ).show()
}

private fun formatTimestamp(millis: Long): String {
    val dt = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    return dt.format(DateTimeFormatter.ofPattern("EEE, MMM d • h:mm a"))
}
