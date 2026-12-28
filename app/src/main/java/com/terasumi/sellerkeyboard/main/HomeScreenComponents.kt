package com.terasumi.sellerkeyboard.main

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.backend.RestorePlan
import com.terasumi.sellerkeyboard.ui.theme.spacing

@Composable
fun CloudBackupCard(
    signedInEmail: String,
    email: String,
    password: String,
    isBusy: Boolean,
    isCloudAvailable: Boolean,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onRegister: () -> Unit,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    onBackupNow: () -> Unit,
    onRestore: () -> Unit
) {
    val isSignedIn = signedInEmail.isNotBlank()
    val canSubmitAuth = !isBusy && isCloudAvailable && email.isNotBlank() && password.isNotBlank()
    val canUseBackup = !isBusy && isCloudAvailable && isSignedIn

    Surface(
        modifier = Modifier.widthIn(max = CONTENT_WIDTH).fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(MaterialTheme.spacing.medium),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudUpload,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(8.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.cloud_backup_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (isSignedIn) {
                            stringResource(R.string.cloud_backup_signed_in, signedInEmail)
                        } else {
                            stringResource(R.string.cloud_backup_signed_out)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isSignedIn) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)
                ) {
                    Button(
                        onClick = onBackupNow,
                        enabled = canUseBackup,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cloud_backup_now")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudUpload,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(MaterialTheme.spacing.xSmall))
                        Text(text = stringResource(R.string.cloud_backup_now))
                    }
                    FilledTonalButton(
                        onClick = onRestore,
                        enabled = canUseBackup,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cloud_restore")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudDownload,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(MaterialTheme.spacing.xSmall))
                        Text(text = stringResource(R.string.cloud_backup_restore))
                    }
                }
                TextButton(
                    onClick = onLogout,
                    enabled = !isBusy && isCloudAvailable,
                    modifier = Modifier
                        .align(Alignment.End)
                        .testTag("cloud_logout")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(MaterialTheme.spacing.xSmall))
                    Text(text = stringResource(R.string.cloud_backup_logout))
                }
            } else {
                OutlinedTextField(
                    value = email,
                    onValueChange = onEmailChange,
                    enabled = !isBusy && isCloudAvailable,
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.cloud_backup_email)) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cloud_email")
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = onPasswordChange,
                    enabled = !isBusy && isCloudAvailable,
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.cloud_backup_password)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cloud_password")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small)
                ) {
                    OutlinedButton(
                        onClick = onRegister,
                        enabled = canSubmitAuth,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cloud_register")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Login,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(MaterialTheme.spacing.xSmall))
                        Text(text = stringResource(R.string.cloud_backup_register))
                    }
                    Button(
                        onClick = onLogin,
                        enabled = canSubmitAuth,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cloud_login")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Login,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(MaterialTheme.spacing.xSmall))
                        Text(text = stringResource(R.string.cloud_backup_login))
                    }
                }
            }
        }
    }
}

@Composable
fun RestoreBackupDialog(
    restorePlan: RestorePlan,
    isBusy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {
            if (!isBusy) {
                onDismiss()
            }
        },
        title = {
            Text(text = stringResource(R.string.cloud_restore_title))
        },
        text = {
            Text(
                text = stringResource(
                    R.string.cloud_restore_message,
                    pluralStringResource(
                        R.plurals.cloud_restore_insert_count,
                        restorePlan.snippetsToInsert.size,
                        restorePlan.snippetsToInsert.size
                    ),
                    pluralStringResource(
                        R.plurals.cloud_restore_skip_count,
                        restorePlan.skippedExactMatches,
                        restorePlan.skippedExactMatches
                    )
                )
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("cloud_restore_confirm")
            ) {
                Text(text = stringResource(R.string.cloud_restore_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy
            ) {
                Text(text = stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun SnippetSectionHeader(snippetCount: Int) {
    Row(
        modifier = Modifier.widthIn(max = CONTENT_WIDTH).fillMaxWidth().padding(end = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GroupTitle(stringResource(R.string.snippet_list), Modifier.weight(1f))
        if (snippetCount > 0) {
            Text(
                text = pluralStringResource(R.plurals.snippet_total_count, snippetCount, snippetCount),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** What shows behind a card while it is swiped away. */
@Composable
fun SwipeBackground(isDeleting: Boolean) {
    val background by animateColorAsState(
        if (isDeleting) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant,
        label = "swipeBackground"
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(background, RoundedCornerShape(20.dp))
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        Icon(
            imageVector = Icons.Default.Delete,
            contentDescription = null,
            tint = if (isDeleting) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}
