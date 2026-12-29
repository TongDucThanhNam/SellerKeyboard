package com.terasumi.sellerkeyboard.main

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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

    companion object {
        fun empty() = ProfileForm(
            profile = KeyboardProfile(
                id = UUID.randomUUID().toString(),
                name = "",
                toolbarOrder = KeyboardPreferences.DEFAULT_TOOLBAR_ORDER,
                numberRow = true,
                themeOverride = KeyboardThemeMode.SYSTEM,
                heightOverride = KeyboardHeightPreset.STANDARD
            ),
            packageName = "",
            originalPackage = null
        )
    }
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

    val listState = rememberLazyListState()
    FormSwitch(form) { editing ->
        if (editing != null) {
            ProfileFormScreen(
                original = editing,
                onLeave = { form = null },
                onSave = { changed ->
                    val target = changed.packageName.trim()
                    changed.originalPackage?.takeIf { it != target }?.let(store::removeBinding)
                    store.saveProfile(changed.profile.copy(name = changed.profile.name.trim()))
                    store.bind(target, changed.profile.id)
                    bound = load()
                    form = null
                }
            )
            return@FormSwitch
        }
        AppScreen(
            title = stringResource(R.string.profiles_title),
            onBack = onBack,
            listState = listState,
            floatingActionButton = {
                AddButton(label = stringResource(R.string.profile_add), onClick = { form = ProfileForm.empty() })
            }
        ) {
            if (bound.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Outlined.Apps,
                        title = stringResource(R.string.profile_empty_title),
                        message = stringResource(R.string.profile_empty_message)
                    )
                }
            }
            items(bound, key = { it.first.packageName }) { (binding, profile) ->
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
private fun ProfileFormScreen(original: ProfileForm, onLeave: () -> Unit, onSave: (ProfileForm) -> Unit) {
    var form by remember { mutableStateOf(original) }
    val leave = rememberFormExit(hasChanges = form != original, onLeave = onLeave)
    BackHandler(onBack = leave)
    AppScreen(
        title = stringResource(if (original.originalPackage == null) R.string.profile_add else R.string.profile_edit),
        onBack = leave,
        actions = { SaveAction(isEnabled = form.isComplete, onClick = { onSave(form) }) }
    ) { profileForm(form, onChange = { form = it }) }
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

private fun LazyListScope.profileForm(form: ProfileForm, onChange: (ProfileForm) -> Unit) {
    val profile = form.profile
    fun change(updated: KeyboardProfile) = onChange(form.copy(profile = updated))

    item("app") {
        Group(title = stringResource(R.string.profile_app)) {
            AppChoice(form, onChange)
            FormField(
                label = stringResource(R.string.profile_name),
                value = profile.name,
                onChange = { change(profile.copy(name = it)) }
            )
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
            FieldDivider()
            FormField(
                label = stringResource(R.string.profile_reply_pack),
                value = profile.preferredReplyPackId.orEmpty(),
                onChange = { change(profile.copy(preferredReplyPackId = it.trim().ifEmpty { null })) }
            )
        }
    }
    item("tools") {
        Group(title = stringResource(R.string.settings_toolbar)) {
            ToolbarOrder(profile.toolbarOrder.filter { it in profile.enabledSellerTools }) { order ->
                change(profile.copy(toolbarOrder = order, enabledSellerTools = order.toSet()))
            }
        }
    }
}

/** The usual chat apps by name. The package name only shows for any other. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppChoice(form: ProfileForm, onChange: (ProfileForm) -> Unit) {
    val profile = form.profile
    val isKnown = KNOWN_APPS.any { it.second == form.packageName }
    var isOther by rememberSaveable { mutableStateOf(form.packageName.isNotBlank() && !isKnown) }
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        KNOWN_APPS.forEach { (name, packageName) ->
            ChoiceChip(name, isSelected = !isOther && form.packageName == packageName) {
                isOther = false
                val isUnnamed = profile.name.isBlank() || KNOWN_APPS.any { it.first == profile.name }
                onChange(
                    form.copy(
                        packageName = packageName,
                        profile = if (isUnnamed) profile.copy(name = name) else profile
                    )
                )
            }
        }
        ChoiceChip(stringResource(R.string.profile_other_app), isSelected = isOther) {
            isOther = true
            if (isKnown) onChange(form.copy(packageName = ""))
        }
    }
    AnimatedVisibility(isOther) {
        Column {
            FormField(
                label = stringResource(R.string.profile_package),
                value = form.packageName,
                onChange = { onChange(form.copy(packageName = it)) },
                placeholder = "com.zing.zalo",
                help = stringResource(R.string.profile_package_help)
            )
            FieldDivider()
        }
    }
}

@Composable
private fun ChoiceChip(label: String, isSelected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    FilterChip(
        selected = isSelected,
        onClick = onClick,
        label = { Text(label) },
        shape = CircleShape,
        border = null,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = colors.surfaceContainerHighest,
            labelColor = colors.onSurface,
            selectedContainerColor = colors.primary,
            selectedLabelColor = colors.onPrimary
        )
    )
}

private val KNOWN_APPS = listOf(
    "Zalo" to "com.zing.zalo",
    "Messenger" to "com.facebook.orca",
    "Facebook" to "com.facebook.katana",
    "Shopee" to "com.shopee.vn"
)
