package com.terasumi.sellerkeyboard.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.database.DatabaseHelper
import com.terasumi.sellerkeyboard.database.SellerReplyTemplateDao
import com.terasumi.sellerkeyboard.seller.ReplyPack
import com.terasumi.sellerkeyboard.seller.ReplyPackCodec
import com.terasumi.sellerkeyboard.seller.ReplyPackImportResult
import com.terasumi.sellerkeyboard.seller.SellerReplyTemplate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface PackStatus {
    data object None : PackStatus
    data class Exported(val count: Int) : PackStatus
    data class ReadyToImport(val templates: List<SellerReplyTemplate>) : PackStatus
    data class Imported(val count: Int) : PackStatus
    data class Unreadable(val reason: String) : PackStatus
}

/** Moves replies between phones as text. Nothing changes until the checked import is confirmed. */
@Composable
fun ReplyPackScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val dao = remember(context) { SellerReplyTemplateDao(DatabaseHelper(context)) }
    val scope = rememberCoroutineScope()
    var payload by remember { mutableStateOf("") }
    var packId by remember { mutableStateOf("") }
    var packName by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<PackStatus>(PackStatus.None) }

    fun export() {
        scope.launch {
            val id = packId.trim().ifEmpty { null }
            val templates = withContext(Dispatchers.IO) { dao.listActive(limit = 500) }
                .filter { id == null || it.replyPackId == id }
            payload = ReplyPackCodec.export(
                templates = templates,
                nowMillis = System.currentTimeMillis(),
                pack = id?.let { ReplyPack(id = it, name = packName.trim().ifEmpty { it }) }
            )
            status = PackStatus.Exported(templates.size)
        }
    }

    fun check() {
        status = when (val result = ReplyPackCodec.validateAndDecode(payload)) {
            is ReplyPackImportResult.Valid -> {
                packId = result.pack?.id.orEmpty()
                packName = result.pack?.name.orEmpty()
                PackStatus.ReadyToImport(result.templates)
            }
            is ReplyPackImportResult.Invalid -> PackStatus.Unreadable(result.reason)
        }
    }

    fun import(templates: List<SellerReplyTemplate>) {
        scope.launch {
            status = PackStatus.Imported(withContext(Dispatchers.IO) { templates.count(dao::upsert) })
        }
    }

    AppScreen(title = stringResource(R.string.pack_title), onBack = onBack) {
        item("export") {
            Group(title = stringResource(R.string.pack_export)) {
                GroupContent {
                    Text(stringResource(R.string.pack_export_help), style = MaterialTheme.typography.bodyMedium)
                }
                FormField(stringResource(R.string.pack_id), packId, { packId = it })
                FieldDivider()
                if (packId.isNotBlank()) {
                    FormField(stringResource(R.string.pack_name), packName, { packName = it })
                    FieldDivider()
                }
                GroupContent {
                    OutlinedButton(onClick = ::export) { Text(stringResource(R.string.pack_export_action)) }
                }
            }
        }
        item("import") {
            Group(title = stringResource(R.string.pack_content)) {
                FormField(
                    label = stringResource(R.string.pack_payload),
                    value = payload,
                    onChange = {
                        payload = it
                        status = PackStatus.None
                    },
                    modifier = Modifier.heightIn(max = 240.dp),
                    minLines = 4
                )
                GroupContent {
                    PackStatusText(status)
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                        val ready = status as? PackStatus.ReadyToImport
                        OutlinedButton(enabled = payload.isNotBlank(), onClick = ::check) {
                            Text(stringResource(R.string.pack_check))
                        }
                        Button(enabled = !ready?.templates.isNullOrEmpty(), onClick = { ready?.let { import(it.templates) } }) {
                            Text(stringResource(R.string.pack_import))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PackStatusText(status: PackStatus) {
    val text = when (status) {
        PackStatus.None -> stringResource(R.string.pack_import_help)
        is PackStatus.Exported -> pluralStringResource(R.plurals.pack_exported, status.count, status.count)
        is PackStatus.ReadyToImport ->
            pluralStringResource(R.plurals.pack_ready, status.templates.size, status.templates.size)
        is PackStatus.Imported -> pluralStringResource(R.plurals.pack_imported, status.count, status.count)
        is PackStatus.Unreadable -> stringResource(R.string.pack_unreadable, status.reason)
    }
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (status is PackStatus.Unreadable) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    )
}
