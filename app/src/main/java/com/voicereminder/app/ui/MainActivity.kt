package com.voicereminder.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voicereminder.app.ui.theme.VoiceReminderTheme
import com.voicereminder.app.voice.OffScreenRecordingService

class MainActivity : ComponentActivity() {

    private val viewModel: ReminderViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.RECORD_AUDIO] == true) {
            viewModel.toggleVoiceCapture()
        }
    }

    private val modelImportLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        viewModel.importModelFiles(uris)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        requestStartupPermissionsIfNeeded()

        setContent {
            VoiceReminderTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(Unit) {
                    viewModel.messages.collect { msg ->
                        when (msg) {
                            is UiMessage.Info -> {
                                snackbarHostState.showSnackbar(
                                    message = msg.text,
                                    duration = SnackbarDuration.Short
                                )
                            }
                            is UiMessage.DeletedWithUndo -> {
                                val res = snackbarHostState.showSnackbar(
                                    message = "Removed \"${msg.reminder.title}\"",
                                    actionLabel = "Undo",
                                    duration = SnackbarDuration.Long
                                )
                                if (res == SnackbarResult.ActionPerformed) {
                                    viewModel.undoDelete(msg.reminder)
                                }
                            }
                        }
                    }
                }

                MainScreen(
                    uiState = uiState,
                    snackbarHostState = snackbarHostState,
                    onMicClick = { handleMicButtonClick() },
                    onAddManual = viewModel::addManualReminder,
                    onUpdateReminder = viewModel::updateExistingReminder,
                    onSaveVoiceDraft = viewModel::saveReviewedDraft,
                    onDismissVoiceDraft = viewModel::dismissReviewDraft,
                    onToggleComplete = viewModel::toggleCompleted,
                    onDeleteReminder = viewModel::deleteWithUndo,
                    onAddDictionaryRule = viewModel::addDictionaryRule,
                    onRemoveDictionaryRule = viewModel::removeDictionaryRule,
                    onTestSentence = viewModel::testTextCommand,
                    onImportModelsClick = {
                        modelImportLauncher.launch(arrayOf("*/*"))
                    },
                    onOpenExactAlarmSettings = { openExactAlarmSettings() },
                    onOpenBatterySettings = { openBatteryOptimizationSettings() },
                    onOpenAccessibilitySettings = {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    onTriggerOffScreenServiceTest = {
                        if (hasAudioPermission()) {
                            OffScreenRecordingService.start(this)
                        } else {
                            requestStartupPermissionsIfNeeded()
                        }
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshDiagnostics()
    }

    private fun handleMicButtonClick() {
        if (hasAudioPermission()) {
            viewModel.toggleVoiceCapture()
        } else {
            val perms = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            permissionLauncher.launch(perms.toTypedArray())
        }
    }

    private fun hasAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestStartupPermissionsIfNeeded() {
        val missing = buildList {
            if (!hasAudioPermission()) add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    private fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            startActivity(
                Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:$packageName")
                )
            )
        }
    }

    @SuppressLint("BatteryLife")
    private fun openBatteryOptimizationSettings() {
        startActivity(
            Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:$packageName")
            )
        )
    }
}
