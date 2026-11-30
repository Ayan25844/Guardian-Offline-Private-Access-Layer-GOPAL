package com.gopal.assistant.voice

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.gopal.assistant.accessibility.GopalAccessibilityService
import com.gopal.assistant.actions.AppLauncher
import com.gopal.assistant.actions.ContactsResolver
import com.gopal.assistant.actions.PhoneActionExecutor
import com.gopal.assistant.intent.AssistantIntent
import com.gopal.assistant.intent.IntentParser
import com.gopal.assistant.notifications.GopalNotificationListenerService
import com.gopal.assistant.notifications.NotificationStore
import com.gopal.assistant.tts.TextToSpeechManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * App-scoped coordinator bridging GopalWakeService, Sherpa-ONNX, IntentParser,
 * confirmation state, safe Android actions, Accessibility/Notification readers, and TTS.
 */
class AssistantRuntime(
  context: Context,
  private val nowProvider: () -> Long = { SystemClock.elapsedRealtime() },
) {

  private val appContext = context.applicationContext
  private val runtimeScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  val ttsManager = TextToSpeechManager(appContext)
  private val appLauncher = AppLauncher(appContext)
  private val contactsResolver = ContactsResolver(appContext)
  private val phoneExecutor = PhoneActionExecutor(appContext)

  private val _uiState = MutableStateFlow(AssistantUiState())
  val uiState: StateFlow<AssistantUiState> = _uiState.asStateFlow()

  @Volatile
  private var lastHandledTranscript: String = ""

  @Volatile
  private var lastHandledAtMs: Long = 0L

  fun updateState(transform: (AssistantUiState) -> AssistantUiState) {
    _uiState.update(transform)
  }

  fun syncTtsLabel(label: String) {
    _uiState.update { it.copy(ttsEngineInfo = label) }
  }

  fun startWakeMode() {
    val intent =
      Intent(appContext, GopalWakeService::class.java).apply {
        action = GopalWakeService.ACTION_START_WAKE_MODE
      }
    ContextCompat.startForegroundService(appContext, intent)
  }

  fun stopWakeMode() {
    val intent =
      Intent(appContext, GopalWakeService::class.java).apply {
        action = GopalWakeService.ACTION_STOP_WAKE_MODE
      }
    appContext.startService(intent)
  }

  fun triggerManualCommand() {
    val intent =
      Intent(appContext, GopalWakeService::class.java).apply {
        action = GopalWakeService.ACTION_TRIGGER_COMMAND
      }
    if (_uiState.value.isWakeModeActive) {
      appContext.startService(intent)
    } else {
      ContextCompat.startForegroundService(appContext, intent)
    }
  }

  fun stopSpeaking() {
    ttsManager.stop()
  }

  fun confirmPendingFromUi() {
    val pending = _uiState.value.pendingConfirmation ?: return
    _uiState.update {
      it.copy(
        pendingConfirmation = null,
        status =
          if (it.isWakeModeActive) WakeModeStatus.LISTENING_WAKE_WORD else WakeModeStatus.OFF,
      )
    }
    val response = executeConfirmedAction(pending.action)
    _uiState.update { it.copy(lastSpokenResponse = response) }
    runtimeScope.launch { ttsManager.speakAndAwait(response) }
  }

  fun cancelPendingFromUi() {
    if (_uiState.value.pendingConfirmation == null) return
    val response = "Okay, cancelled."
    _uiState.update {
      it.copy(
        pendingConfirmation = null,
        lastSpokenResponse = response,
        status =
          if (it.isWakeModeActive) WakeModeStatus.LISTENING_WAKE_WORD else WakeModeStatus.OFF,
      )
    }
    runtimeScope.launch { ttsManager.speakAndAwait(response) }
  }

  fun runQuickQuery(transcript: String) {
    val outcome = processTranscript(transcript)
    _uiState.update {
      it.copy(
        lastHeardCommand = transcript,
        lastSpokenResponse = outcome.spokenResponse,
      )
    }
    runtimeScope.launch { ttsManager.speakAndAwait(outcome.spokenResponse) }
  }

  data class ExecutionOutcome(
    val spokenResponse: String,
    val shouldStopWakeMode: Boolean = false,
    val awaitingConfirmation: Boolean = false,
    val ignoredAsDuplicate: Boolean = false,
  )

  fun processTranscript(transcript: String): ExecutionOutcome {
    val now = nowProvider()
    val currentPending = expireStaleConfirmation(now)
    val isAwaiting = currentPending != null

    val normalizedKey = IntentParser.normalize(transcript)
    if (
      !isAwaiting &&
        normalizedKey.isNotEmpty() &&
        normalizedKey == lastHandledTranscript &&
        now - lastHandledAtMs < DUPLICATE_WINDOW_MS
    ) {
      return ExecutionOutcome(
        spokenResponse = "",
        ignoredAsDuplicate = true,
      )
    }

    val intent = IntentParser.parse(transcript, awaitingConfirmation = isAwaiting)

    if (isAwaiting && intent !is AssistantIntent.ConfirmPending && intent !is AssistantIntent.CancelPending) {
      if (intent is AssistantIntent.Unknown) {
        return ExecutionOutcome(
          spokenResponse = "Please say Yes to confirm, or No to cancel.",
          awaitingConfirmation = true,
        )
      }
      // Clear superseded confirmation when user issues a clear new command.
      _uiState.update { it.copy(pendingConfirmation = null) }
    }

    if (intent !is AssistantIntent.Unknown && intent !is AssistantIntent.ConfirmPending) {
      lastHandledTranscript = normalizedKey
      lastHandledAtMs = now
    }

    return when (intent) {
      AssistantIntent.ConfirmPending -> {
        val pending = _uiState.value.pendingConfirmation
        if (pending == null) {
          ExecutionOutcome("There is nothing waiting to confirm.")
        } else {
          _uiState.update { it.copy(pendingConfirmation = null) }
          ExecutionOutcome(executeConfirmedAction(pending.action))
        }
      }
      AssistantIntent.CancelPending -> {
        _uiState.update { it.copy(pendingConfirmation = null) }
        ExecutionOutcome("Okay, cancelled.")
      }
      AssistantIntent.ReadTime -> {
        val timeText = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
        ExecutionOutcome("The time is $timeText.")
      }
      AssistantIntent.ReadDate -> {
        val dateText = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault()).format(Date())
        ExecutionOutcome("Today is $dateText.")
      }
      AssistantIntent.ReadBattery -> {
        val bm = appContext.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val charging = bm.isCharging
        val suffix = if (charging) " and charging" else ""
        val msg =
          if (pct in 0..100) "Your battery is at $pct percent$suffix."
          else "I could not read the battery level right now."
        ExecutionOutcome(msg)
      }
      AssistantIntent.Help ->
        ExecutionOutcome(
          "You can say Gopal, then ask for the time, date, battery, read notifications, read my screen, open an app, call someone, or prepare a message."
        )
      AssistantIntent.RepeatLast -> {
        val previous = _uiState.value.lastSpokenResponse
        val msg =
          if (previous.isNotBlank()) previous
          else "I have not said anything yet. Ask me for the time or battery."
        ExecutionOutcome(msg)
      }
      AssistantIntent.Greeting ->
        ExecutionOutcome("Hello! I am Gopal. How can I help you?")
      AssistantIntent.StopWakeMode ->
        ExecutionOutcome("Okay, turning off wake mode.", shouldStopWakeMode = true)
      AssistantIntent.ReadNotifications -> handleReadNotifications()
      AssistantIntent.ReadScreen -> handleReadScreen()
      AssistantIntent.GoBack -> handleAccessibilityBack()
      AssistantIntent.GoHome -> handleAccessibilityHome()
      AssistantIntent.ScrollDown -> handleScroll(forward = true)
      AssistantIntent.ScrollUp -> handleScroll(forward = false)
      AssistantIntent.EmergencyHelp -> {
        val action = PendingAction.OpenDialer(displayName = "Emergency 112", phoneNumber = "112")
        queueConfirmation(
          now = now,
          summary = "Open phone dialer for Emergency 112",
          spokenPrompt =
            "Do you want me to open the dialer for emergency number 1 1 2? Say Yes or tap Confirm.",
          action = action,
        )
      }
      is AssistantIntent.OpenApp -> handleOpenApp(intent.appQuery)
      is AssistantIntent.DialNumber -> {
        val action =
          PendingAction.OpenDialer(displayName = intent.digits, phoneNumber = intent.digits)
        queueConfirmation(
          now = now,
          summary = "Open dialer for ${intent.digits}",
          spokenPrompt =
            "Do you want me to open the dialer for ${intent.digits.toCharArray().joinToString(" ")}? Say Yes or tap Confirm.",
          action = action,
        )
      }
      is AssistantIntent.CallContact -> handleCallContact(intent.contactQuery, now)
      is AssistantIntent.PrepareSms -> handlePrepareSms(intent.recipientQuery, intent.messageBody, now)
      is AssistantIntent.Unknown -> {
        val heard = intent.rawText.trim()
        if (heard.isBlank()) {
          ExecutionOutcome("I did not catch that. Please try again.")
        } else {
          ExecutionOutcome(
            "I heard $heard. Try asking for the time, battery, notifications, opening an app, or calling someone."
          )
        }
      }
    }
  }

  private fun expireStaleConfirmation(nowMs: Long): PendingConfirmation? {
    val existing = _uiState.value.pendingConfirmation ?: return null
    if (nowMs - existing.createdAtMs > CONFIRMATION_TIMEOUT_MS) {
      _uiState.update { it.copy(pendingConfirmation = null) }
      return null
    }
    return existing
  }

  private fun queueConfirmation(
    now: Long,
    summary: String,
    spokenPrompt: String,
    action: PendingAction,
  ): ExecutionOutcome {
    _uiState.update {
      it.copy(
        pendingConfirmation = PendingConfirmation(summary = summary, action = action, createdAtMs = now),
        status = WakeModeStatus.AWAITING_CONFIRMATION,
      )
    }
    return ExecutionOutcome(
      spokenResponse = spokenPrompt,
      awaitingConfirmation = true,
    )
  }

  private fun executeConfirmedAction(action: PendingAction): String =
    when (action) {
      is PendingAction.OpenDialer -> {
        val ok = phoneExecutor.openDialer(action.phoneNumber)
        if (ok) "Opening the dialer for ${action.displayName}."
        else "I could not open the phone dialer."
      }
      is PendingAction.PrepareSmsDraft -> {
        val ok = phoneExecutor.prepareSmsDraft(action.phoneNumber, action.messageBody)
        if (ok) "Opening Messages draft for ${action.displayName}."
        else "I could not open the Messages app."
      }
    }

  private fun handleOpenApp(query: String): ExecutionOutcome {
    val candidate = appLauncher.findApp(query)
      ?: return ExecutionOutcome("I could not find an app named $query on this phone.")
    val launched = appLauncher.launchApp(candidate)
    return if (launched) ExecutionOutcome("Opening ${candidate.label}.")
    else ExecutionOutcome("I could not open ${candidate.label}.")
  }

  private fun handleCallContact(query: String, now: Long): ExecutionOutcome {
    return when (val lookup = contactsResolver.resolve(query)) {
      ContactsResolver.LookupResult.PermissionMissing ->
        ExecutionOutcome(
          "Contacts permission is needed to look up $query. Open Setup in Gopal to allow contacts, or say Dial followed by the phone number."
        )
      ContactsResolver.LookupResult.NotFound ->
        ExecutionOutcome("I could not find a contact named $query.")
      is ContactsResolver.LookupResult.Ambiguous -> {
        val names = lookup.candidates.joinToString(", ") { it.displayName }
        ExecutionOutcome("I found multiple contacts: $names. Please say the full name.")
      }
      is ContactsResolver.LookupResult.Resolved -> {
        val contact = lookup.contact
        queueConfirmation(
          now = now,
          summary = "Open dialer for ${contact.displayName} (${contact.phoneNumber})",
          spokenPrompt =
            "Do you want me to open the dialer for ${contact.displayName}? Say Yes or tap Confirm.",
          action = PendingAction.OpenDialer(contact.displayName, contact.phoneNumber),
        )
      }
    }
  }

  private fun handlePrepareSms(recipientQuery: String, messageBody: String, now: Long): ExecutionOutcome {
    return when (val lookup = contactsResolver.resolve(recipientQuery)) {
      ContactsResolver.LookupResult.PermissionMissing ->
        ExecutionOutcome(
          "Contacts permission is needed to find $recipientQuery. Please allow contacts in Setup."
        )
      ContactsResolver.LookupResult.NotFound ->
        ExecutionOutcome("I could not find a contact named $recipientQuery.")
      is ContactsResolver.LookupResult.Ambiguous -> {
        val names = lookup.candidates.joinToString(", ") { it.displayName }
        ExecutionOutcome("I found multiple contacts: $names. Please say the full name.")
      }
      is ContactsResolver.LookupResult.Resolved -> {
        val contact = lookup.contact
        val summary =
          if (messageBody.isBlank()) "Prepare SMS draft to ${contact.displayName}"
          else "Prepare SMS to ${contact.displayName}: \"$messageBody\""
        val prompt =
          if (messageBody.isBlank()) {
            "Ready to open a message draft for ${contact.displayName}. Say Yes or tap Confirm."
          } else {
            "Ready to prepare a message to ${contact.displayName} saying: $messageBody. Say Yes or tap Confirm."
          }
        queueConfirmation(
          now = now,
          summary = summary,
          spokenPrompt = prompt,
          action =
            PendingAction.PrepareSmsDraft(
              displayName = contact.displayName,
              phoneNumber = contact.phoneNumber,
              messageBody = messageBody,
            ),
        )
      }
    }
  }

  private fun handleReadNotifications(): ExecutionOutcome {
    if (!GopalNotificationListenerService.isNotificationAccessEnabled(appContext)) {
      return ExecutionOutcome(
        "Notification access is not turned on yet. Open Setup in Gopal to allow Notification Reader."
      )
    }
    return ExecutionOutcome(NotificationStore.formatSpokenSummary())
  }

  private fun handleReadScreen(): ExecutionOutcome {
    if (!GopalAccessibilityService.isEnabled(appContext)) {
      return ExecutionOutcome(
        "Screen helper is not enabled yet. Open Setup in Gopal to turn on Accessibility."
      )
    }
    val text = GopalAccessibilityService.readScreenText(appContext)
    return if (text.isNullOrBlank()) {
      ExecutionOutcome("I could not find readable text on the current screen.")
    } else {
      ExecutionOutcome("On the screen: $text")
    }
  }

  private fun handleAccessibilityBack(): ExecutionOutcome {
    if (!GopalAccessibilityService.isEnabled(appContext)) {
      return ExecutionOutcome("Screen helper is not enabled yet. Open Setup in Gopal to turn on Accessibility.")
    }
    val ok = GopalAccessibilityService.performBack()
    return if (ok) ExecutionOutcome("Going back.")
    else ExecutionOutcome("Could not go back right now.")
  }

  private fun handleAccessibilityHome(): ExecutionOutcome {
    if (!GopalAccessibilityService.isEnabled(appContext)) {
      return ExecutionOutcome("Screen helper is not enabled yet. Open Setup in Gopal to turn on Accessibility.")
    }
    val ok = GopalAccessibilityService.performHome()
    return if (ok) ExecutionOutcome("Going home.")
    else ExecutionOutcome("Could not go to the home screen.")
  }

  private fun handleScroll(forward: Boolean): ExecutionOutcome {
    if (!GopalAccessibilityService.isEnabled(appContext)) {
      return ExecutionOutcome("Screen helper is not enabled yet. Open Setup in Gopal to turn on Accessibility.")
    }
    val ok = GopalAccessibilityService.scroll(forward)
    return if (ok) ExecutionOutcome(if (forward) "Scrolled down." else "Scrolled up.")
    else ExecutionOutcome("Nothing scrollable found on the screen.")
  }

  companion object {
    private const val DUPLICATE_WINDOW_MS = 1_800L
    private const val CONFIRMATION_TIMEOUT_MS = 30_000L
  }
}
