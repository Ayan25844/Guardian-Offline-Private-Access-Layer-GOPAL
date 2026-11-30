package com.gopal.assistant.ui.setup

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gopal.assistant.accessibility.GopalAccessibilityService
import com.gopal.assistant.notifications.GopalNotificationListenerService

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var refreshTick by remember { mutableIntStateOf(0) }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        refreshTick++
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      refreshTick++
    }

  // Re-evaluate permissions whenever resumed or permission dialog returns.
  val currentTick = refreshTick
  val hasMic =
    currentTick >= 0 &&
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
  val hasNotifPost =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
  val hasContacts =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
      PackageManager.PERMISSION_GRANTED
  val hasNotificationListener =
    GopalNotificationListenerService.isNotificationAccessEnabled(context)
  val hasAccessibility = GopalAccessibilityService.isEnabled(context)

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      CenterAlignedTopAppBar(
        title = { Text("GOPAL Setup", fontSize = 22.sp, fontWeight = FontWeight.Bold) },
        navigationIcon = {
          TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Back", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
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
          .padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      SetupItemCard(
        title = "1. Microphone & Wake Notification",
        description = "Needed to hear \"Gopal\" and run safely in the background.",
        isReady = hasMic && hasNotifPost,
        actionLabel = if (hasMic && hasNotifPost) "Granted" else "Allow Microphone",
        onAction = {
          val perms = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              add(Manifest.permission.POST_NOTIFICATIONS)
            }
          }
          permissionLauncher.launch(perms.toTypedArray())
        },
      )

      SetupItemCard(
        title = "2. Contacts Access",
        description = "Needed when you say \"Call Mom\" or \"Message Rahul\".",
        isReady = hasContacts,
        actionLabel = if (hasContacts) "Granted" else "Allow Contacts",
        onAction = { permissionLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS)) },
      )

      SetupItemCard(
        title = "3. Notification Reader",
        description = "Allows GOPAL to read your recent notifications aloud when asked.",
        isReady = hasNotificationListener,
        actionLabel = if (hasNotificationListener) "Enabled (Open Settings)" else "Enable in Settings",
        onAction = {
          runCatching {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
          }
        },
      )

      SetupItemCard(
        title = "4. Screen Helper (Accessibility)",
        description =
          "Allows \"Read my screen\", \"Go back\", and \"Go home\". On Vivo OriginOS, if blocked as Restricted Setting, open App Info > 3-dots > Allow restricted settings.",
        isReady = hasAccessibility,
        actionLabel = if (hasAccessibility) "Enabled (Open Settings)" else "Enable Accessibility",
        secondaryLabel = "Open GOPAL App Info",
        onAction = {
          runCatching {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
          }
        },
        onSecondaryAction = {
          val intent =
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
              data = Uri.fromParts("package", context.packageName, null)
            }
          context.startActivity(intent)
        },
      )
    }
  }
}

@Composable
private fun SetupItemCard(
  title: String,
  description: String,
  isReady: Boolean,
  actionLabel: String,
  onAction: () -> Unit,
  secondaryLabel: String? = null,
  onSecondaryAction: (() -> Unit)? = null,
) {
  val bg = if (isReady) Color(0xFFD6F5E3) else MaterialTheme.colorScheme.surfaceContainerLow
  val fg = if (isReady) Color(0xFF111827) else MaterialTheme.colorScheme.onSurface

  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = bg),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = title,
          fontSize = 19.sp,
          fontWeight = FontWeight.Bold,
          color = fg,
          modifier = Modifier.weight(1f),
        )
        Text(
          text = if (isReady) "READY" else "SETUP",
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold,
          color = if (isReady) Color(0xFF0B6E3A) else MaterialTheme.colorScheme.primary,
        )
      }

      Text(text = description, fontSize = 16.sp, lineHeight = 22.sp, color = fg)

      Button(
        onClick = onAction,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = RoundedCornerShape(14.dp),
      ) {
        Text(text = actionLabel, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
      }

      if (secondaryLabel != null && onSecondaryAction != null) {
        OutlinedButton(
          onClick = onSecondaryAction,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
          shape = RoundedCornerShape(14.dp),
        ) {
          Text(text = secondaryLabel, fontSize = 16.sp)
        }
      }
    }
  }
}
