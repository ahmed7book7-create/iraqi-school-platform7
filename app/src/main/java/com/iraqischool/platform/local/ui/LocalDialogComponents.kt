package com.iraqischool.platform.local.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * Dialog renderer hook that defaults to Material 3 [AlertDialog] in production.
 * Allows Robolectric UI tests to host the exact same dialog composables inline
 * without triggering the upstream Compose/Robolectric OutlinedTextField-in-AlertDialog
 * idling deadlock.
 */
internal val LocalAlertDialogRenderer: ProvidableCompositionLocal<
  @Composable (
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
  ) -> Unit,
> = staticCompositionLocalOf {
  { onDismissRequest, title, text, confirmButton, dismissButton ->
    AlertDialog(
      onDismissRequest = onDismissRequest,
      title = title,
      text = text,
      confirmButton = confirmButton,
      dismissButton = dismissButton,
    )
  }
}

@Composable
internal fun SafeAlertDialogFrame(
  onDismissRequest: () -> Unit,
  title: @Composable () -> Unit,
  text: @Composable () -> Unit,
  confirmButton: @Composable () -> Unit,
  dismissButton: @Composable () -> Unit,
) {
  LocalAlertDialogRenderer.current(onDismissRequest, title, text, confirmButton, dismissButton)
}

/**
 * Shared Material 3 dialog save button that enforces [isSaving] busy state,
 * blocks duplicate taps, and keeps a minimum 48.dp touch target.
 */
@Composable
fun SafeDialogSaveButton(
  label: String,
  isSaving: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  savingLabel: String = "جارٍ الحفظ...",
) {
  Button(
    onClick = onClick,
    enabled = enabled && !isSaving,
    modifier = modifier.heightIn(min = 48.dp),
  ) {
    if (isSaving) {
      CircularProgressIndicator(
        modifier = Modifier
          .size(16.dp)
          .testTag("dialog_save_progress"),
        strokeWidth = 2.dp,
        color = MaterialTheme.colorScheme.onPrimary,
      )
      Spacer(Modifier.width(8.dp))
      Text(savingLabel)
    } else {
      Text(label)
    }
  }
}

@Composable
fun SafeDialogCancelButton(
  isSaving: Boolean,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  label: String = "إلغاء",
) {
  TextButton(
    onClick = { if (!isSaving) onDismiss() },
    enabled = !isSaving,
    modifier = modifier.heightIn(min = 48.dp),
  ) {
    Text(label)
  }
}

@Composable
fun SafeDialogErrorBanner(
  message: String?,
  modifier: Modifier = Modifier,
  testTag: String = "dialog_error_message",
) {
  if (message.isNullOrBlank()) return
  Surface(
    color = MaterialTheme.colorScheme.errorContainer,
    shape = MaterialTheme.shapes.small,
    modifier = modifier
      .fillMaxWidth()
      .testTag(testTag),
  ) {
    Text(
      text = message,
      color = MaterialTheme.colorScheme.onErrorContainer,
      style = MaterialTheme.typography.bodySmall,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
    )
  }
}
