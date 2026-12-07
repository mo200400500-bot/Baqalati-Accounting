package com.baqalati.accounting

import android.app.AlertDialog
import android.content.Context

/** Shows operation failures in a centered, dismissible dialog instead of a transient toast. */
fun showCenteredError(context: Context, message: String) {
    val cleanMessage = message.ifBlank { "حدث خطأ غير متوقع" }
    runCatching {
        AlertDialog.Builder(context)
            .setTitle("تنبيه")
            .setMessage(cleanMessage)
            .setPositiveButton("حسناً", null)
            .show()
    }
}

@androidx.compose.runtime.Composable
fun CenteredErrorDialog(message: String, onDismiss: () -> Unit) {
    if (message.isNotBlank()) androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { androidx.compose.material3.Text("تنبيه") },
        text = { androidx.compose.material3.Text(message) },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                androidx.compose.material3.Text("حسناً")
            }
        }
    )
}
