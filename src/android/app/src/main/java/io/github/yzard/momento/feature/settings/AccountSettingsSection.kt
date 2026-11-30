package io.github.yzard.momento.feature.settings

import android.view.autofill.AutofillManager
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.yzard.momento.app.designsystem.MomentoAlertDialog
import io.github.yzard.momento.core.data.AccountRepository
import io.github.yzard.momento.core.model.User
import io.github.yzard.momento.feature.auth.PasswordChangeFields
import io.github.yzard.momento.feature.auth.validateNewPassword
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

@Composable
internal fun AccountSettingsSection(
    repository: AccountRepository,
    user: User?,
    origin: String?,
    serverVersion: String?,
    logout: () -> Unit,
) {
    var passwordDialog by remember { mutableStateOf(false) }
    var logoutDialog by remember { mutableStateOf(false) }

    Column {
        ListItem(
            headlineContent = { Text(user?.username ?: "Account") },
            supportingContent = {
                Column {
                    Text(origin ?: "No server selected")
                    serverVersion?.let { Text("Server version $it") }
                }
            },
            trailingContent = {
                SettingsTrailingActions {
                    TextButton(onClick = { passwordDialog = true }) { Text("Change password") }
                    TextButton(onClick = { logoutDialog = true }) {
                        Icon(Icons.AutoMirrored.Filled.Logout, null)
                        Text("Sign out")
                    }
                }
            },
            leadingContent = { Icon(Icons.Default.AccountCircle, null) },
        )
    }

    if (passwordDialog) PasswordDialog(repository) { passwordDialog = false }
    if (logoutDialog) {
        MomentoAlertDialog(
            onDismissRequest = { logoutDialog = false },
            title = "Sign out?",
            text = { Text("Are you sure you want to sign out?") },
            confirmLabel = "Sign out",
            confirmDestructive = false,
            confirmEnabled = true,
            confirm = {
                logoutDialog = false
                logout()
            },
            dismissLabel = "Cancel",
            dismissEnabled = true,
            dismiss = { logoutDialog = false },
        )
    }
}

@Composable
private fun PasswordDialog(repository: AccountRepository, dismiss: () -> Unit) {
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    MomentoAlertDialog(
        onDismissRequest = { if (!submitting) dismiss() },
        title = "Change password",
        text = {
            PasswordChangeFields(
                currentPassword = currentPassword,
                newPassword = newPassword,
                confirmation = confirmation,
                changeCurrentPassword = { currentPassword = it },
                changeNewPassword = { newPassword = it },
                changeConfirmation = { confirmation = it },
                enabled = !submitting,
                errorMessage = error,
                modifier = Modifier,
            )
        },
        confirmLabel = if (submitting) "Saving" else "Save",
        confirmDestructive = false,
        confirmEnabled = !submitting,
        confirm = {
            if (submitting) return@MomentoAlertDialog
            val validation = validateNewPassword(newPassword, confirmation)
            if (validation != null) {
                error = validation
                return@MomentoAlertDialog
            }
            scope.launch {
                submitting = true
                try {
                    repository.changePassword(currentPassword, newPassword)
                    context.getSystemService(AutofillManager::class.java)?.commit()
                    dismiss()
                } catch (_: HttpException) {
                    error = "Could not change password"
                } catch (_: IOException) {
                    error = "Could not reach the server"
                } finally {
                    submitting = false
                }
            }
        },
        dismissLabel = "Cancel",
        dismissEnabled = !submitting,
        dismiss = dismiss,
    )
}
