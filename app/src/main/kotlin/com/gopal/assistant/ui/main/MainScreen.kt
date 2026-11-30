package com.gopal.assistant.ui.main

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import com.gopal.assistant.GopalApplication
import com.gopal.assistant.R
import com.gopal.assistant.Setup
import com.gopal.assistant.ui.theme.GopalTheme
import com.gopal.assistant.voice.AssistantUiState
import com.gopal.assistant.voice.PendingConfirmation
import com.gopal.assistant.voice.WakeModeStatus

@Composable
fun MainScreen(
  onItemClick: (NavKey) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val app = context.applicationContext as GopalApplication
  val viewModel: MainScreenViewModel = viewModel { MainScreenViewModel(app.runtime) }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  var micPermissionDenied by remember { mutableStateOf(false) }
  var pendingActionAfterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      results ->
      val micGranted =
        results[Manifest.permission.RECORD_AUDIO] == true ||
          ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
      if (micGranted) {
        micPermissionDenied = false
        pendingActionAfterPermission?.invoke()
      } else {
        micPermissionDenied = true
      }
      pendingActionAfterPermission = null
    }

  fun runWithMicPermission(action: () -> Unit) {
    val hasMic =
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    val needsNotif =
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
          PackageManager.PERMISSION_GRANTED

    if (hasMic && !needsNotif) {
      micPermissionDenied = false
      action()
    } else {
      pendingActionAfterPermission = action
      val toRequest = buildList {
        if (!hasMic) add(Manifest.permission.RECORD_AUDIO)
        if (needsNotif) add(Manifest.permission.POST_NOTIFICATIONS)
      }
      permissionLauncher.launch(toRequest.toTypedArray())
    }
  }

  MainScreenContent(
    state = uiState,
    micPermissionDenied = micPermissionDenied,
    onStartWakeMode = { runWithMicPermission(viewModel::onStartWakeMode) },
    onStopWakeMode = viewModel::onStopWakeMode,
    onAskNow = { runWithMicPermission(viewModel::onAskNow) },
    onStopSpeaking = viewModel::onStopSpeaking,
    onConfirmPending = viewModel::onConfirmPending,
    onCancelPending = viewModel::onCancelPending,
    onQuickQuery = viewModel::onQuickQuery,
    onOpenSetup = { onItemClick(Setup) },
    onOpenAppSettings = {
      val intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
          data = Uri.fromParts("package", context.packageName, null)
        }
      context.startActivity(intent)
    },
    modifier = modifier,
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MainScreenContent(
  state: AssistantUiState,
  micPermissionDenied: Boolean,
  onStartWakeMode: () -> Unit,
  onStopWakeMode: () -> Unit,
  onAskNow: () -> Unit,
  onStopSpeaking: () -> Unit,
  onConfirmPending: () -> Unit,
  onCancelPending: () -> Unit,
  onQuickQuery: (String) -> Unit,
  onOpenSetup: () -> Unit,
  onOpenAppSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      CenterAlignedTopAppBar(
        title = {
          Text(
            text = stringResource(R.string.app_name),
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
          )
        },
        actions = {
          TextButton(onClick = onOpenSetup, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(
              text = "Setup",
              color = Color.White,
              fontSize = 17.sp,
              fontWeight = FontWeight.SemiBold,
            )
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            titleContentColor = Color.White,
          ),
      )
    },
  ) { innerPadding ->
    Column(
      modifier =
        Modifier.padding(innerPadding)
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      StatusCard(state = state)

      state.pendingConfirmation?.let { pending ->
        ConfirmationCard(
          pending = pending,
          onConfirm = onConfirmPending,
          onCancel = onCancelPending,
        )
      }

      if (micPermissionDenied) {
        PermissionRecoveryCard(onOpenAppSettings = onOpenAppSettings)
      }

      if (state.isWakeModeActive) {
        Button(
          onClick = onStopWakeMode,
          modifier =
            Modifier.fillMaxWidth().heightIn(min = 80.dp).semantics {
              contentDescription = "Stop Wake Mode"
            },
          shape = RoundedCornerShape(20.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = Color(0xFFB3261E),
              contentColor = Color.White,
            ),
        ) {
          Text(
            text = "Stop Wake Mode",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      } else {
        Button(
          onClick = onStartWakeMode,
          modifier =
            Modifier.fillMaxWidth().heightIn(min = 84.dp).semantics {
              contentDescription = "Start Wake Mode to listen for Gopal"
            },
          shape = RoundedCornerShape(20.dp),
        ) {
          Text(
            text = "Start Wake Mode",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      if (state.status == WakeModeStatus.SPEAKING) {
        OutlinedButton(
          onClick = onStopSpeaking,
          modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp),
          shape = RoundedCornerShape(16.dp),
        ) {
          Text("Stop Speaking", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
      } else {
        OutlinedButton(
          onClick = onAskNow,
          enabled = state.status != WakeModeStatus.INITIALIZING,
          modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp),
          shape = RoundedCornerShape(16.dp),
        ) {
          Text(
            text = "Ask Command Now (Skip Wake Word)",
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      QuickActionsGrid(onQuickQuery = onQuickQuery)

      ConversationCard(state = state)

      if (state.ttsEngineInfo.isNotBlank()) {
        Text(
          text = "Voice: ${state.ttsEngineInfo} • Offline ASR + KWS",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun ConfirmationCard(
  pending: PendingConfirmation,
  onConfirm: () -> Unit,
  onCancel: () -> Unit,
) {
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3CD)),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Please Confirm",
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF111827),
      )
      Text(
        text = pending.summary,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        color = Color(0xFF111827),
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Button(
          onClick = onConfirm,
          modifier = Modifier.weight(1f).heightIn(min = 60.dp),
          shape = RoundedCornerShape(16.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = Color(0xFF0F7B3F),
              contentColor = Color.White,
            ),
        ) {
          Text("Confirm", fontSize = 19.sp, fontWeight = FontWeight.Bold)
        }
        Button(
          onClick = onCancel,
          modifier = Modifier.weight(1f).heightIn(min = 60.dp),
          shape = RoundedCornerShape(16.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = Color(0xFFB3261E),
              contentColor = Color.White,
            ),
        ) {
          Text("Cancel", fontSize = 19.sp, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

@Composable
private fun QuickActionsGrid(onQuickQuery: (String) -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      OutlinedButton(
        onClick = { onQuickQuery("what time is it") },
        modifier = Modifier.weight(1f).heightIn(min = 56.dp),
        shape = RoundedCornerShape(14.dp),
      ) {
        Text("Time", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
      }
      OutlinedButton(
        onClick = { onQuickQuery("read notifications") },
        modifier = Modifier.weight(1f).heightIn(min = 56.dp),
        shape = RoundedCornerShape(14.dp),
      ) {
        Text("Notifications", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
      }
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      OutlinedButton(
        onClick = { onQuickQuery("what is my battery level") },
        modifier = Modifier.weight(1f).heightIn(min = 56.dp),
        shape = RoundedCornerShape(14.dp),
      ) {
        Text("Battery", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
      }
      OutlinedButton(
        onClick = { onQuickQuery("emergency") },
        modifier = Modifier.weight(1f).heightIn(min = 56.dp),
        shape = RoundedCornerShape(14.dp),
      ) {
        Text("Emergency 112", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
      }
    }
  }
}

@Composable
private fun StatusCard(state: AssistantUiState) {
  val (headline, subtitle, containerColor) =
    when (state.status) {
      WakeModeStatus.OFF ->
        Triple(
          "Wake Mode is Off",
          "Tap Start Wake Mode, then say \"Gopal\" anytime.",
          MaterialTheme.colorScheme.surfaceVariant,
        )
      WakeModeStatus.INITIALIZING ->
        Triple(
          "Loading Offline Voice Models…",
          "Preparing Sherpa-ONNX wake word & speech recognition.",
          MaterialTheme.colorScheme.secondaryContainer,
        )
      WakeModeStatus.LISTENING_WAKE_WORD ->
        Triple(
          "Listening for \"Gopal\"",
          "Offline wake mode stays active even if you switch apps.",
          Color(0xFFD6F5E3),
        )
      WakeModeStatus.LISTENING_COMMAND ->
        Triple(
          "Listening for Your Command…",
          state.partialTranscript.ifBlank { "Speak clearly now…" },
          Color(0xFFD2E8FF),
        )
      WakeModeStatus.PROCESSING ->
        Triple(
          "Understanding Command…",
          state.lastHeardCommand,
          MaterialTheme.colorScheme.secondaryContainer,
        )
      WakeModeStatus.AWAITING_CONFIRMATION ->
        Triple(
          "Waiting for Confirmation",
          state.pendingConfirmation?.summary ?: "Say Yes or No, or tap a button below.",
          Color(0xFFFFF3CD),
        )
      WakeModeStatus.SPEAKING ->
        Triple(
          "GOPAL is Speaking",
          "Microphone paused to avoid hearing my own voice.",
          Color(0xFFFFF0C2),
        )
      WakeModeStatus.ERROR ->
        Triple(
          "Attention Needed",
          state.errorMessage ?: "Something went wrong with the microphone.",
          Color(0xFFFDE7E9),
        )
    }

  val isLightTint =
    state.status in
      setOf(
        WakeModeStatus.LISTENING_WAKE_WORD,
        WakeModeStatus.LISTENING_COMMAND,
        WakeModeStatus.AWAITING_CONFIRMATION,
        WakeModeStatus.SPEAKING,
        WakeModeStatus.ERROR,
      )
  val textColor = if (isLightTint) Color(0xFF111827) else MaterialTheme.colorScheme.onSurface

  Card(
    modifier =
      Modifier.fillMaxWidth().semantics {
        liveRegion = LiveRegionMode.Polite
        contentDescription = "$headline. $subtitle"
      },
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = containerColor),
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = headline,
          fontSize = 22.sp,
          fontWeight = FontWeight.Bold,
          color = textColor,
          modifier = Modifier.weight(1f),
        )
        if (state.status == WakeModeStatus.INITIALIZING) {
          CircularProgressIndicator(modifier = Modifier.padding(start = 12.dp))
        }
      }

      Text(
        text = subtitle,
        fontSize = 18.sp,
        lineHeight = 25.sp,
        color = textColor,
      )

      if (
        state.status == WakeModeStatus.LISTENING_WAKE_WORD ||
          state.status == WakeModeStatus.LISTENING_COMMAND
      ) {
        LinearProgressIndicator(
          progress = { state.micLevel.coerceIn(0.05f, 1f) },
          modifier = Modifier.fillMaxWidth().height(10.dp),
        )
      }

      if (state.wakeHitsCount > 0) {
        Text(
          text = "\"Gopal\" detected: ${state.wakeHitsCount} time(s)",
          fontSize = 14.sp,
          fontWeight = FontWeight.Medium,
          color = textColor.copy(alpha = 0.8f),
        )
      }
    }
  }
}

@Composable
private fun PermissionRecoveryCard(onOpenAppSettings: () -> Unit) {
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = Color(0xFFFDE7E9)),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = "Microphone Permission Needed",
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF601410),
      )
      Text(
        text = "GOPAL works completely offline and needs microphone access to hear \"Gopal\".",
        fontSize = 16.sp,
        color = Color(0xFF601410),
      )
      OutlinedButton(onClick = onOpenAppSettings, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("Open App Settings", fontSize = 16.sp)
      }
    }
  }
}

@Composable
private fun ConversationCard(state: AssistantUiState) {
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (state.lastHeardCommand.isBlank() && state.lastSpokenResponse.isBlank()) {
        Text(
          text = "Try saying after \"Gopal\":",
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text =
            "• \"What time is it?\"\n• \"Read my notifications\"\n• \"Open WhatsApp\" / \"Call Mom\"\n• \"Send message to Mom saying hello\"\n• \"Read my screen\" / \"Go back\"",
          fontSize = 17.sp,
          lineHeight = 26.sp,
        )
      } else {
        if (state.lastHeardCommand.isNotBlank()) {
          Text(
            text = "You said:",
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = "\"${state.lastHeardCommand}\"",
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium,
          )
        }
        if (state.lastSpokenResponse.isNotBlank()) {
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "GOPAL replied:",
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.secondary,
          )
          Text(
            text = state.lastSpokenResponse,
            fontSize = 20.sp,
            lineHeight = 28.sp,
          )
        }
      }
    }
  }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun MainScreenPreview() {
  GopalTheme {
    MainScreenContent(
      state =
        AssistantUiState(
          status = WakeModeStatus.LISTENING_WAKE_WORD,
          isWakeModeActive = true,
          isModelsReady = true,
          micLevel = 0.35f,
          wakeHitsCount = 2,
          lastHeardCommand = "What time is it?",
          lastSpokenResponse = "The time is 11:45 AM.",
        ),
      micPermissionDenied = false,
      onStartWakeMode = {},
      onStopWakeMode = {},
      onAskNow = {},
      onStopSpeaking = {},
      onConfirmPending = {},
      onCancelPending = {},
      onQuickQuery = {},
      onOpenSetup = {},
      onOpenAppSettings = {},
    )
  }
}
