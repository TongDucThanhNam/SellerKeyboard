package com.terasumi.sellerkeyboard.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.profile.AppProfileBinding
import com.terasumi.sellerkeyboard.profile.AppProfileStore
import com.terasumi.sellerkeyboard.profile.KeyboardProfile
import com.terasumi.sellerkeyboard.profile.SharedPreferencesAppProfileStore
import com.terasumi.sellerkeyboard.settings.KeyboardHeightPreset
import com.terasumi.sellerkeyboard.settings.KeyboardPreferences
import com.terasumi.sellerkeyboard.settings.KeyboardThemeMode
import java.util.UUID

private data class ProfileForm(
    val profile: KeyboardProfile,
    val packageName: String,
    /** The app this profile belonged to when editing began, or null for a new profile. */
    val originalPackage: String?
) {
    val isComplete get() = profile.name.isNotBlank() && '.' in packageName.trim().trim('.')
}

/** Keyboards that differ per app. No permission to list installed apps is asked for. */
@Composable
fun AppProfilesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store: AppProfileStore = remember(context) { SharedPreferencesAppProfileStore(context) }
    fun load() = store.profiles().associateBy(KeyboardProfile::id).let { profiles ->
        store.bindings().mapNotNull { binding -> profiles[binding.profileId]?.let { binding to it } }
    }

    var bound by remember { mutableStateOf(load()) }
    var form by remember { mutableStateOf<ProfileForm?>(null) }
    var deleting by remember { mutableStateOf<Pair<AppProfileBinding, KeyboardProfile>?>(null) }

    fun remove(binding: AppProfileBinding) {
        store.removeBinding(binding.packageName)
        if (store.bindings().none { it.profileId == binding.profileId }) store.deleteProfile(binding.profileId)
    }

    BackHandler(enabled = form != null) { form = null }
    deleting?.let { (binding, profile) ->
        ConfirmDialog(
            title = stringResource(R.string.profile_delete_title),
            message = stringResource(R.string.profile_delete_message, profile.name),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                remove(binding)
                bound = load()
            },
            onDismiss = { deleting = null }
        )
    }

    val editing = form
    AppScreen(
        title = stringResource(
            when {
                editing == null -> R.string.profiles_title
                editing.originalPackage == null -> R.string.profile_add
                else -> R.string.profile_edit
            }
        ),
        onBack = { if (form != null) form = null else onBack() },
        floatingActionButton = {
            if (editing == null) {
                AddButton(
                label = stringResource(R.string.profile_add),
                onClick = {
                        val blank = KeyboardProfile(
                            id = UUID.randomUUID().toString(),
                            name = "",
                            toolbarOrder = KeyboardPreferences.DEFAULT_TOOLBAR_ORDER,
                            numberRow = true,
                            themeOverride = KeyboardThemeMode.SYSTEM,
                            heightOverride = KeyboardHeightPreset.STANDARD
                        )
                        form = ProfileForm(blank, packageName = "", originalPackage = null)
                    }
                )
            }
        }
    ) {
        when {
            editing != null -> profileForm(
                form = editing,
                onChange = { form = it },
                onSave = {
                    val target = editing.packageName.trim()
                    editing.originalPackage?.takeIf { it != target }?.let(store::removeBinding)
                    store.saveProfile(editing.profile.copy(name = editing.profile.name.trim()))
                    store.bind(target, editing.profile.id)
                    bound = load()
                    form = null
                }
            )
            bound.isEmpty() -> item {
                EmptyState(
                    icon = Icons.Outlined.Apps,
                    title = stringResource(R.string.profile_empty_title),
                    message = stringResource(R.string.profile_empty_message)
                )
            }
            else -> items(bound, key = { it.first.packageName }) { (binding, profile) ->
                ProfileRow(
                    binding = binding,
                    profile = profile,
                    onEdit = { form = ProfileForm(profile, binding.packageName, binding.packageName) },
                    onDelete = { deleting = binding to profile }
                )
            }
        }
    }
}

@Composable
private fun ProfileRow(
    binding: AppProfileBinding,
    profile: KeyboardProfile,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Group {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(R.string.profile_edit), onClick = onEdit)
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(profile.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    KNOWN_APPS.firstOrNull { it.second == binding.packageName }?.first ?: binding.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.Delete, stringResource(R.string.delete_named, profile.name))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.profileForm(
    form: ProfileForm,
    onChange: (ProfileForm) -> Unit,
    onSave: () -> Unit
) {
    val profile = form.profile
    fun change(updated: KeyboardProfile) = onChange(form.copy(profile = updated))

    item("app") {
        Group {
            GroupContent {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KNOWN_APPS.forEach { (name, packageName) ->
                        FilterChip(
                            selected = form.packageName == packageName,
                            onClick = {
                                val isUnnamed = profile.name.isBlank() || KNOWN_APPS.any { it.first == profile.name }
                                onChange(
                                    form.copy(
                                        packageName = packageName,
                                        profile = if (isUnnamed) profile.copy(name = name) else profile
                                    )
                                )
                            },
                            label = { Text(name) }
                        )
                    }
                }
                FormField(
                    label = stringResource(R.string.profile_package),
                    value = form.packageName,
                    onChange = { onChange(form.copy(packageName = it)) },
                    help = stringResource(R.string.profile_package_help)
                )
                FormField(
                    label = stringResource(R.string.profile_name),
                    value = profile.name,
                    onChange = { change(profile.copy(name = it)) }
                )
            }
        }
    }
    item("look") {
        Group(title = stringResource(R.string.profile_keyboard)) {
            ChoiceRow(
                stringResource(R.string.settings_language),
                languageChoices(),
                profile.languageMode
            ) { change(profile.copy(languageMode = it)) }
            ChoiceRow(
                stringResource(R.string.settings_theme),
                themeChoices(),
                profile.themeOverride
            ) { change(profile.copy(themeOverride = it)) }
            ChoiceRow(
                stringResource(R.string.settings_height),
                heightChoices(),
                profile.heightOverride
            ) { change(profile.copy(heightOverride = it)) }
            SwitchRow(stringResource(R.string.settings_number_row), profile.numberRow ?: true, {
                change(profile.copy(numberRow = it))
            })
            SwitchRow(
                title = stringResource(R.string.profile_private),
                summary = stringResource(R.string.profile_private_summary),
                isOn = profile.isPrivate,
                onChange = { change(profile.copy(isPrivate = it)) }
            )
            GroupContent {
                FormField(
                    label = stringResource(R.string.profile_reply_pack),
                    value = profile.preferredReplyPackId.orEmpty(),
                    onChange = { change(profile.copy(preferredReplyPackId = it.trim().ifEmpty { null })) }
                )
            }
        }
    }
    item("tools") {
        Group(title = stringResource(R.string.settings_toolbar)) {
            ToolbarOrder(profile.toolbarOrder.filter { it in profile.enabledSellerTools }) { order ->
                change(profile.copy(toolbarOrder = order, enabledSellerTools = order.toSet()))
            }
        }
    }
    item("save") { SaveButton(isEnabled = form.isComplete, onClick = onSave) }
}

private val KNOWN_APPS = listOf(
    "Zalo" to "com.zing.zalo",
    "Messenger" to "com.facebook.orca",
    "Facebook" to "com.facebook.katana",
    "Shopee" to "com.shopee.vn"
)
