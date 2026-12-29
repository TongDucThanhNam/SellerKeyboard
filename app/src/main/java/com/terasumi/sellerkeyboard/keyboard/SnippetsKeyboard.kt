package com.terasumi.sellerkeyboard.keyboard

import android.os.Trace
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.terasumi.sellerkeyboard.R
import com.terasumi.sellerkeyboard.clipboard.ClipboardEntityParser
import com.terasumi.sellerkeyboard.keyboard.theme.KeyboardColors
import com.terasumi.sellerkeyboard.keyboard.theme.LightKeyboardColors
import com.terasumi.sellerkeyboard.seller.ReplySortMode
import com.terasumi.sellerkeyboard.seller.SellerReplyTemplate
import com.terasumi.sellerkeyboard.seller.SellerSearchNormalizer
import com.terasumi.sellerkeyboard.seller.SellerTopicClassifier
import com.terasumi.sellerkeyboard.seller.TemplatePart
import com.terasumi.sellerkeyboard.seller.TemplateRenderResult
import com.terasumi.sellerkeyboard.seller.TemplateRenderer
import com.terasumi.sellerkeyboard.seller.TemplateVariableMapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A reply to open at once. It replaces the shortcut that was typed for it. */
internal data class ReplyToFill(val template: SellerReplyTemplate, val replacesShortcut: Boolean)

@Composable
fun SnippetsKeyboard(
    myColor: KeyboardColors,
    isLandscape: Boolean,
    activeProfileId: String = "global",
    preferredReplyPackId: String? = null,
    customerMessage: String? = null,
    onOpenTool: (String) -> Unit = {},
    onAction: (KeyboardAction) -> Unit
) = SnippetsKeyboard(
    library = rememberReplyLibrary(),
    myColor = myColor,
    isLandscape = isLandscape,
    activeProfileId = activeProfileId,
    preferredReplyPackId = preferredReplyPackId,
    customerMessage = customerMessage,
    replyToFill = null,
    pictureTarget = PictureTarget(acceptsPictures = false, insert = { false }),
    onAddReply = {},
    onOpenTool = onOpenTool,
    onAction = onAction
)

@Composable
internal fun SnippetsKeyboard(
    library: ReplyLibrary,
    myColor: KeyboardColors,
    isLandscape: Boolean,
    activeProfileId: String,
    preferredReplyPackId: String?,
    customerMessage: String?,
    replyToFill: ReplyToFill?,
    pictureTarget: PictureTarget,
    onAddReply: () -> Unit,
    onOpenTool: (String) -> Unit,
    onAction: (KeyboardAction) -> Unit
) {
    val dao = library.dao
    val owner = ReplyLibrary.Owner(activeProfileId, preferredReplyPackId)
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf(ReplySortMode.SMART) }
    var showsSorting by remember { mutableStateOf(false) }
    /** Null until they have been read. */
    var replies by remember {
        mutableStateOf(if (customerMessage == null) library.lastShown(owner) else null)
    }
    var opened by remember(replyToFill) { mutableStateOf(replyToFill) }

    suspend fun refresh() {
        val found = withContext(Dispatchers.IO) {
            dao.listActive(
                query = query,
                sortMode = sortMode,
                profileId = activeProfileId,
                preferredReplyPackId = preferredReplyPackId
            ).let { found ->
                if (customerMessage == null) found else SellerTopicClassifier.answersFirst(found, customerMessage)
            }
        }
        replies = found
        if (query.isEmpty() && customerMessage == null && sortMode == ReplySortMode.SMART) {
            library.remember(owner, found)
        }
    }
    LaunchedEffect(query, sortMode, activeProfileId, preferredReplyPackId, customerMessage) { refresh() }

    opened?.let { reply ->
        ReplyReview(
            template = reply.template,
            pictureTarget = pictureTarget,
            isLandscape = isLandscape,
            onBack = { opened = null },
            onInsert = { text ->
                Trace.beginSection("SellerKeyboard.templateInsertion")
                try {
                    onAction(KeyboardAction.InsertTemplate(text, reply.replacesShortcut))
                    // The pictures are still to come; the typed shortcut is gone by now.
                    val staysOpen = pictureTarget.acceptsPictures && reply.template.storedPictures().isNotEmpty()
                    opened = if (staysOpen) reply.copy(replacesShortcut = false) else null
                    scope.launch(Dispatchers.IO) { dao.markUsed(reply.template.id) }
                } finally {
                    Trace.endSection()
                }
            }
        )
        return
    }

    val commands = matchingCommands(query)
    val open: (SellerReplyTemplate) -> Unit = {
        isSearching = false
        opened = ReplyToFill(it, replacesShortcut = false)
    }
    if (isSearching) {
        Column(Modifier.fillMaxSize()) {
            if (!isLandscape) SearchMatches(replies, commands, onOpen = open, onOpenTool = onOpenTool)
            InImeTextEntry(
                label = stringResource(R.string.replies_search),
                value = { query },
                onValueChange = { query = it },
                onDone = { isSearching = false },
                showsNumberRow = false
            )
        }
        return
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.height(40.dp), verticalAlignment = Alignment.CenterVertically) {
            InImeTextField(
                value = query,
                label = stringResource(R.string.replies_search),
                accessibilityLabel = stringResource(R.string.replies_search_description),
                onClick = { isSearching = true },
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Search
            )
            ToolbarButton(
                icon = Icons.AutoMirrored.Filled.Sort,
                description = stringResource(R.string.replies_sort),
                colors = myColor,
                onClick = { showsSorting = !showsSorting },
                modifier = Modifier.width(44.dp),
                isSelected = showsSorting
            )
        }
        if (showsSorting) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(ReplySortMode.entries, key = { it.name }) { mode ->
                    PanelChip(stringResource(mode.label), { sortMode = mode }, isSelected = sortMode == mode)
                }
                item {
                    PanelChip(
                        text = stringResource(R.string.replies_reset_ranking),
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) { dao.resetUsageSignals() }
                                refresh()
                            }
                        }
                    )
                }
            }
        }
        val found = replies ?: return@Column
        if (found.isEmpty() && commands.isEmpty()) {
            NoReplies(query, onClearQuery = { query = "" }, onAddReply = onAddReply)
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(commands, key = { "command:${it.toolId}" }) { command ->
                val name = stringResource(command.label)
                PanelChip(stringResource(R.string.replies_open_tool, name), { onOpenTool(command.toolId) })
            }
            items(found, key = SellerReplyTemplate::id) { reply ->
                ReplyCard(
                    reply = reply,
                    onOpen = { open(reply) },
                    onToggleFavorite = {
                        val isFavorite = !reply.favorite
                        replies = found.map { if (it.id == reply.id) it.copy(favorite = isFavorite) else it }
                        scope.launch(Dispatchers.IO) { dao.setFavorite(reply.id, isFavorite) }
                    }
                )
            }
        }
    }
}

/** The best matches while typing, so that most searches end without closing the keys. */
@Composable
private fun SearchMatches(
    replies: List<SellerReplyTemplate>?,
    commands: List<SellerCommand>,
    onOpen: (SellerReplyTemplate) -> Unit,
    onOpenTool: (String) -> Unit
) {
    Box(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
        if (replies != null && replies.isEmpty() && commands.isEmpty()) {
            Text(
                text = stringResource(R.string.replies_no_match),
                color = LocalInImeTyping.current.style.colors.hintColor,
                style = MaterialTheme.typography.bodyMedium
            )
            return@Box
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(replies.orEmpty().take(MAX_MATCHES), key = SellerReplyTemplate::id) { reply ->
                PanelChip(
                    text = reply.title,
                    onClick = { onOpen(reply) },
                    description = stringResource(R.string.replies_reply_description, reply.title)
                )
            }
            items(commands, key = { "command:${it.toolId}" }) { command ->
                PanelChip(stringResource(command.label), { onOpenTool(command.toolId) })
            }
        }
    }
}

@Composable
private fun NoReplies(query: String, onClearQuery: () -> Unit, onAddReply: () -> Unit) {
    val isSearch = query.isNotBlank()
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
    ) {
        Text(
            text = stringResource(if (isSearch) R.string.replies_no_match else R.string.replies_none),
            color = LocalInImeTyping.current.style.colors.hintColor,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        if (isSearch) {
            PanelChip(stringResource(R.string.replies_show_all), onClearQuery)
        } else {
            PanelChip(stringResource(R.string.replies_add), onAddReply)
        }
    }
}

@Composable
private fun ReplyCard(reply: SellerReplyTemplate, onOpen: () -> Unit, onToggleFavorite: () -> Unit) {
    val typing = LocalInImeTyping.current
    val colors = typing.style.colors
    val description = stringResource(R.string.replies_reply_description, reply.title)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.spaceBarBackground)
            .semantics { contentDescription = description }
            .clickable {
                typing.onKeyDown()
                onOpen()
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(start = 12.dp, top = 7.dp, bottom = 7.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = reply.title,
                    color = colors.iconColor,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!reply.shortcut.isNullOrBlank()) {
                    Text(reply.shortcut, color = colors.hintColor, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
            Text(
                text = replyText(reply.body.replace('\n', ' '), emptyMap()),
                color = colors.hintColor,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        ToolbarButton(
            icon = if (reply.favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
            description = stringResource(
                if (reply.favorite) R.string.replies_remove_favorite else R.string.replies_add_favorite,
                reply.title
            ),
            colors = colors,
            onClick = onToggleFavorite,
            modifier = Modifier.size(44.dp)
        )
    }
}

/** The reply as it will be inserted, with its blanks to fill in one after the other. */
@Composable
private fun ReplyReview(
    template: SellerReplyTemplate,
    pictureTarget: PictureTarget,
    isLandscape: Boolean,
    onBack: () -> Unit,
    onInsert: (String) -> Unit
) {
    val colors = LocalInImeTyping.current.style.colors
    val blanks = remember(template.body) { TemplateRenderer.variables(template.body).toList() }
    val pictures = remember(template) { template.storedPictures() }
    val values = remember(template.id) { mutableStateMapOf<String, String>() }
    var edited by remember(template.id) { mutableStateOf<String?>(null) }
    val nextBlank = blanks.firstOrNull { values[it].isNullOrBlank() }

    edited?.let { blank ->
        val moveOn = { edited = blanks.firstOrNull { values[it].isNullOrBlank() } }
        BlankEntry(
            blank = blank,
            value = { values[blank].orEmpty() },
            onValueChange = { values[blank] = it },
            onDone = {
                // An empty blank is left alone, or there would be no way out of it.
                if (values[blank].isNullOrBlank()) edited = null else moveOn()
            },
            onUse = {
                values[blank] = it
                moveOn()
            }
        )
        return
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.height(36.dp), verticalAlignment = Alignment.CenterVertically) {
            ToolbarButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                description = stringResource(R.string.panel_back),
                colors = colors,
                onClick = onBack,
                modifier = Modifier.width(40.dp)
            )
            Text(
                text = template.title,
                color = colors.iconColor,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isLandscape && pictures.isNotEmpty()) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReplyPreview(replyText(template.body, values), Modifier.weight(1f).fillMaxHeight())
                ReplyPictures(pictures, pictureTarget, Modifier.weight(0.6f))
            }
        } else {
            ReplyPreview(replyText(template.body, values), Modifier.weight(1f))
            if (pictures.isNotEmpty()) ReplyPictures(pictures, pictureTarget)
        }
        val fields: @Composable (Modifier) -> Unit = { modifier ->
            LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(blanks) { blank ->
                    val value = values[blank].orEmpty()
                    val name = blankName(blank)
                    PanelChip(if (value.isBlank()) name else "$name: $value", { edited = blank })
                }
            }
        }
        val action: @Composable (Modifier) -> Unit = { modifier ->
            Button(
                onClick = {
                    when (val result = TemplateRenderer.render(template.body, values)) {
                        is TemplateRenderResult.Ready -> onInsert(result.text)
                        is TemplateRenderResult.Unresolved -> edited = nextBlank
                    }
                },
                modifier = modifier.height(42.dp)
            ) {
                Text(
                    text = if (nextBlank == null) {
                        stringResource(R.string.replies_insert)
                    } else {
                        stringResource(R.string.replies_fill, blankName(nextBlank))
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (isLandscape) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                fields(Modifier.weight(1f))
                action(Modifier)
            }
        } else {
            if (blanks.isNotEmpty()) fields(Modifier)
            action(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ReplyPreview(text: AnnotatedString, modifier: Modifier) {
    val colors = LocalInImeTyping.current.style.colors
    Text(
        text = text,
        color = colors.iconColor,
        style = MaterialTheme.typography.bodyMedium,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.spaceBarBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

/** Types one blank. Matching parts of copied messages are one tap away. */
@Composable
private fun BlankEntry(
    blank: String,
    value: () -> String,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
    onUse: (String) -> Unit
) {
    val suggestions = copiedValues(blank)
    Column(Modifier.fillMaxSize()) {
        if (suggestions.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.height(44.dp).padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(suggestions) { suggestion ->
                    PanelChip(
                        text = suggestion,
                        onClick = { onUse(suggestion) },
                        description = stringResource(R.string.replies_use_value, suggestion)
                    )
                }
            }
        }
        InImeTextEntry(
            label = blankName(blank),
            value = value,
            onValueChange = onValueChange,
            onDone = onDone,
            showsNumberRow = suggestions.isEmpty() && LocalInImeTyping.current.hasNumberRow
        )
    }
}

@Composable
private fun copiedValues(blank: String): List<String> {
    val context = LocalContext.current
    val repository = remember(context) { context.clipboardRepository() }
    val clips by repository.observeRecent().collectAsState()
    return remember(clips, blank) {
        val variable = TemplateVariableMapper.variableOf(blank) ?: return@remember emptyList()
        val parser = ClipboardEntityParser()
        clips.flatMap { parser.parse(it.text) }
            .filter { TemplateVariableMapper.suggestedVariable(it) == variable }
            .map { it.value.trim() }
            .distinct()
            .take(MAX_SUGGESTIONS)
    }
}

/** The text of a reply. Blanks stand out until they have a value. */
@Composable
private fun replyText(body: String, values: Map<String, String>): AnnotatedString {
    val color = LocalInImeTyping.current.style.colors.keyActionBackground
    val parts = remember(body) { TemplateRenderer.parts(body) }
    val names = parts.filterIsInstance<TemplatePart.Blank>().associate { it.name to blankName(it.name) }
    return buildAnnotatedString {
        parts.forEach { part ->
            when (part) {
                is TemplatePart.Text -> append(part.text)
                is TemplatePart.Blank -> {
                    val value = values[part.name]
                    if (value.isNullOrBlank()) {
                        withStyle(SpanStyle(color = color, fontWeight = FontWeight.SemiBold)) {
                            append("[${names[part.name]}]")
                        }
                    } else {
                        append(value)
                    }
                }
            }
        }
    }
}

/** Blanks can have any name. These are the ones that the app itself knows. */
@Composable
private fun blankName(blank: String): String {
    val label = when (blank) {
        "customer_name" -> R.string.blank_customer_name
        "order_id" -> R.string.blank_order_id
        "tracking_code" -> R.string.blank_tracking_code
        "product_name" -> R.string.blank_product_name
        "product_url" -> R.string.blank_product_url
        "price" -> R.string.blank_price
        "discount_code" -> R.string.blank_discount_code
        "shop_name" -> R.string.blank_shop_name
        "shipping_date" -> R.string.blank_shipping_date
        else -> return blank.replace('_', ' ')
    }
    return stringResource(label)
}

private val ReplySortMode.label: Int
    get() = when (this) {
        ReplySortMode.SMART -> R.string.replies_sort_smart
        ReplySortMode.RECENT -> R.string.replies_sort_recent
        ReplySortMode.ALPHABETICAL -> R.string.replies_sort_alphabetical
        ReplySortMode.CATEGORY -> R.string.replies_sort_category
    }

private data class SellerCommand(val toolId: String, @param:StringRes val label: Int)

private val SELLER_COMMANDS = listOf(
    SellerCommand("products", R.string.tool_products),
    SellerCommand("clipboard", R.string.tool_clipboard),
    SellerCommand("calculator", R.string.tool_calculator),
    SellerCommand("translate", R.string.tool_translate),
    SellerCommand("voice", R.string.tool_voice),
    SellerCommand("emoji", R.string.tool_emoji),
    SellerCommand("settings", R.string.tool_settings)
)

@Composable
private fun matchingCommands(query: String): List<SellerCommand> {
    val resources = LocalResources.current
    return remember(query, resources) {
        if (query.isBlank()) return@remember emptyList()
        val needle = SellerSearchNormalizer.normalize(query)
        SELLER_COMMANDS.filter { needle in SellerSearchNormalizer.normalize(resources.getString(it.label)) }
    }
}

private const val MAX_MATCHES = 8
private const val MAX_SUGGESTIONS = 4

@Preview
@Composable
fun SnippetKeyboardPreview() {
    SnippetsKeyboard(LightKeyboardColors, false, onAction = {})
}
