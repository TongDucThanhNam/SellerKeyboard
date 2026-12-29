package com.terasumi.sellerkeyboard.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.QuestionAnswer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.database.DatabaseHelper
import com.terasumi.sellerkeyboard.database.SellerReplyTemplateDao
import com.terasumi.sellerkeyboard.seller.SellerReplyTemplate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** Text being edited. Lists stay text until saving, so a comma can be typed. */
private data class TemplateForm(
    val template: SellerReplyTemplate,
    val isNew: Boolean,
    val tags: String = template.tags.joinToString(", "),
    val media: String = template.mediaUrls.joinToString(", "),
    val profiles: String = template.profileIds.joinToString(", ")
) {
    val isComplete get() = template.title.isNotBlank() && template.body.isNotBlank()

    fun toTemplate(nowMillis: Long) = template.copy(
        shortcut = template.shortcut?.trim()?.ifEmpty { null },
        replyPackId = template.replyPackId?.trim()?.ifEmpty { null },
        tags = tags.items(),
        mediaUrls = media.items(),
        profileIds = profiles.items(),
        updatedAtMillis = nowMillis
    )

    private fun String.items() = split(',').map(String::trim).filter(String::isNotEmpty).distinct()

    companion object {
        fun empty(): TemplateForm {
            val now = System.currentTimeMillis()
            return TemplateForm(
                SellerReplyTemplate(
                    id = UUID.randomUUID().toString(),
                    title = "",
                    body = "",
                    createdAtMillis = now,
                    updatedAtMillis = now
                ),
                isNew = true
            )
        }
    }
}

private enum class Removal { ARCHIVE, DELETE }

@Composable
fun ReplyTemplatesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val dao = remember(context) { SellerReplyTemplateDao(DatabaseHelper(context)) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var templates by remember { mutableStateOf<List<SellerReplyTemplate>?>(null) }
    var form by remember { mutableStateOf<TemplateForm?>(null) }
    var removing by remember { mutableStateOf<Pair<SellerReplyTemplate, Removal>?>(null) }
    val saveError = stringResource(R.string.template_save_error)

    fun change(action: () -> Boolean, onDone: () -> Unit = {}) {
        scope.launch {
            val isDone = withContext(Dispatchers.IO) { action() }
            templates = withContext(Dispatchers.IO) { dao.listActive(limit = MAX_TEMPLATES) }
            if (isDone) onDone() else snackbar.showSnackbar(saveError)
        }
    }

    LaunchedEffect(dao) {
        templates = withContext(Dispatchers.IO) { dao.listActive(limit = MAX_TEMPLATES) }
    }

    removing?.let { (template, removal) ->
        val isArchive = removal == Removal.ARCHIVE
        ConfirmDialog(
            title = stringResource(if (isArchive) R.string.template_archive_title else R.string.template_delete_title),
            message = stringResource(
                if (isArchive) R.string.template_archive_message else R.string.template_delete_message,
                template.title
            ),
            confirmLabel = stringResource(if (isArchive) R.string.template_archive else R.string.delete),
            onConfirm = { change({ if (isArchive) dao.archive(template.id) else dao.delete(template.id) }) },
            onDismiss = { removing = null }
        )
    }

    val listState = rememberLazyListState()
    FormSwitch(form) { editing ->
        if (editing != null) {
            TemplateFormScreen(
                original = editing,
                snackbar = snackbar,
                onLeave = { form = null },
                onSave = { changed ->
                    change({ dao.upsert(changed.toTemplate(System.currentTimeMillis())) }) { form = null }
                }
            )
            return@FormSwitch
        }
        AppScreen(
            title = stringResource(R.string.templates_title),
            onBack = onBack,
            snackbarHostState = snackbar,
            listState = listState,
            floatingActionButton = {
                AddButton(label = stringResource(R.string.template_add), onClick = { form = TemplateForm.empty() })
            }
        ) {
            val loaded = templates ?: return@AppScreen
            if (loaded.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Outlined.QuestionAnswer,
                        title = stringResource(R.string.template_empty_title),
                        message = stringResource(R.string.template_empty_message)
                    )
                }
            }
            items(loaded, key = SellerReplyTemplate::id) { template ->
                val copyTitle = stringResource(R.string.template_copy_of, template.title)
                TemplateRow(
                    template = template,
                    onEdit = { form = TemplateForm(template, isNew = false) },
                    onDuplicate = {
                        val now = System.currentTimeMillis()
                        val copy = template.copy(
                            id = UUID.randomUUID().toString(),
                            title = copyTitle,
                            favorite = false,
                            usageCount = 0,
                            createdAtMillis = now,
                            updatedAtMillis = now
                        )
                        change({ dao.upsert(copy) })
                    },
                    onRemove = { removing = template to it }
                )
            }
        }
    }
}

@Composable
private fun TemplateFormScreen(
    original: TemplateForm,
    snackbar: SnackbarHostState,
    onLeave: () -> Unit,
    onSave: (TemplateForm) -> Unit
) {
    var form by remember { mutableStateOf(original) }
    val leave = rememberFormExit(hasChanges = form != original, onLeave = onLeave)
    BackHandler(onBack = leave)
    AppScreen(
        title = stringResource(if (original.isNew) R.string.template_add else R.string.template_edit),
        onBack = leave,
        snackbarHostState = snackbar,
        actions = { SaveAction(isEnabled = form.isComplete, onClick = { onSave(form) }) }
    ) { templateForm(form, onChange = { form = it }) }
}

@Composable
private fun TemplateRow(
    template: SellerReplyTemplate,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onRemove: (Removal) -> Unit
) {
    var isMenuOpen by remember { mutableStateOf(false) }
    Group {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(R.string.template_edit), onClick = onEdit)
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (template.favorite) {
                        Icon(
                            Icons.Default.Star,
                            stringResource(R.string.template_favorite),
                            Modifier.size(16.dp),
                            MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        template.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    highlightBlanks(template.body, MaterialTheme.colorScheme.primary),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val uses = template.usageCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                val details = listOfNotNull(
                    template.shortcut?.let { "/" + it.removePrefix("/") },
                    template.category.takeIf { it != DEFAULT_CATEGORY },
                    if (uses > 0) pluralStringResource(R.plurals.template_uses, uses, uses) else null
                )
                if (details.isNotEmpty()) {
                    Text(
                        details.joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Box {
                IconButton(onClick = { isMenuOpen = true }) {
                    Icon(Icons.Default.MoreVert, stringResource(R.string.more_for, template.title))
                }
                DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
                    MenuItem(R.string.template_duplicate) { isMenuOpen = false; onDuplicate() }
                    MenuItem(R.string.template_archive) { isMenuOpen = false; onRemove(Removal.ARCHIVE) }
                    MenuItem(R.string.delete) { isMenuOpen = false; onRemove(Removal.DELETE) }
                }
            }
        }
    }
}

@Composable
private fun MenuItem(label: Int, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = onClick)
}

private fun LazyListScope.templateForm(form: TemplateForm, onChange: (TemplateForm) -> Unit) {
    val template = form.template
    fun change(updated: SellerReplyTemplate) = onChange(form.copy(template = updated))

    item("text") {
        MessageEditor(
            title = template.title,
            onTitleChange = { change(template.copy(title = it)) },
            body = template.body,
            onBodyChange = { change(template.copy(body = it)) }
        )
    }
    item("find") {
        Group {
            FormField(
                label = stringResource(R.string.template_shortcut),
                value = template.shortcut.orEmpty(),
                onChange = { change(template.copy(shortcut = it.ifEmpty { null })) },
                placeholder = "/ship",
                help = stringResource(R.string.template_shortcut_help)
            )
            FieldDivider()
            SwitchRow(stringResource(R.string.template_favorite), template.favorite, {
                change(template.copy(favorite = it))
            })
        }
    }
    item("more") {
        ExpandableGroup(
            title = stringResource(R.string.template_more),
            summary = stringResource(R.string.template_more_summary)
        ) {
            FormField(
                label = stringResource(R.string.template_category),
                value = template.category.takeIf { it != DEFAULT_CATEGORY }.orEmpty(),
                onChange = { change(template.copy(category = it.ifEmpty { DEFAULT_CATEGORY })) }
            )
            FieldDivider()
            FormField(
                label = stringResource(R.string.template_tags),
                value = form.tags,
                onChange = { onChange(form.copy(tags = it)) },
                help = stringResource(R.string.template_comma_help)
            )
            FieldDivider()
            FormField(
                label = stringResource(R.string.template_media),
                value = form.media,
                onChange = { onChange(form.copy(media = it)) },
                help = stringResource(R.string.template_comma_help)
            )
            FieldDivider()
            FormField(stringResource(R.string.pack_id), template.replyPackId.orEmpty(), {
                change(template.copy(replyPackId = it.ifEmpty { null }))
            })
            FieldDivider()
            FormField(
                label = stringResource(R.string.template_profiles),
                value = form.profiles,
                onChange = { onChange(form.copy(profiles = it)) },
                help = stringResource(R.string.template_comma_help)
            )
        }
    }
}

private const val MAX_TEMPLATES = 500

/** What replies without a group are stored with. */
private const val DEFAULT_CATEGORY = "General"
