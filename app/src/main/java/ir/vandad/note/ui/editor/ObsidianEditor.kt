package ir.vandad.note.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swmansion.enriched.markdown.math.LatexMathPlugin
import ir.vandad.note.ui.theme.NoteTheme
import ir.vandad.note.ui.voice.VoicePlaybackFactory

private data class ActiveBlock(
    val start: Int,
    val end: Int,
    val token: Int,
    val kind: MarkdownBlockKind,
)

/**
 * Obsidian-like live preview editor.
 *
 * The note is split into top-level markdown blocks. Every block that is not
 * being edited is drawn by Enriched Markdown: real RaTeX formulas and GFM
 * tables. The block that has focus shows its raw markdown in a text field.
 * When focus leaves that block (tap an outer area or another block), it turns
 * back into rendered content. Only editing changes the text; rendering never
 * writes to the markdown source.
 */
@Composable
fun ObsidianEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    focusRequest: EditorFocusRequest? = null,
    externalRevision: Int = 0,
    loadImage: suspend (String) -> ImageBitmap? = { null },
    onImageClick: (NoteImageBlock, ImageBitmap) -> Unit = { _, _ -> },
    loadVoice: suspend (String) -> NoteVoiceData? = { null },
    voicePlaybackFactory: VoicePlaybackFactory? = null,
    onVoiceRename: (NoteVoiceBlock, String) -> Unit = { _, _ -> },
    onVoiceReplace: (NoteVoiceBlock) -> Unit = {},
    onVoiceDelete: (NoteVoiceBlock) -> Unit = {},
) {
    val focusManager = LocalFocusManager.current
    val markdownStyle = rememberNoteMarkdownStyle()
    val text = value.text

    var active by remember { mutableStateOf<ActiveBlock?>(null) }
    var tokenCounter by remember { mutableIntStateOf(0) }

    fun nextToken(): Int {
        tokenCounter += 1
        return tokenCounter
    }

    val safeActive = active?.takeIf { it.start in 0..text.length }?.let { block ->
        val start = block.start.coerceIn(0, text.length)
        val end = block.end.coerceIn(start, text.length)
        block.copy(start = start, end = end)
    }

    val beforeText = if (safeActive != null) text.substring(0, safeActive.start) else text
    val beforeBlocks = remember(beforeText) { splitMarkdownBlocks(beforeText) }
    val afterStart = safeActive?.end ?: text.length
    val afterText = text.substring(afterStart)
    val afterBlocks = remember(afterText, afterStart) {
        splitMarkdownBlocks(afterText).map { block ->
            block.copy(
                start = block.start + afterStart,
                end = block.end + afterStart,
            )
        }
    }

    fun activateRenderedBlock(block: MarkdownBlock) {
        active = ActiveBlock(block.start, block.end, nextToken(), block.kind)
        // Put the caret at the end of the block, so typing continues the raw text.
        onValueChange(TextFieldValue(text, TextRange(block.end)))
    }

    // A toolbar shortcut or a search jump asks for a block to become editable.
    LaunchedEffect(focusRequest) {
        val request = focusRequest ?: return@LaunchedEffect
        val currentText = value.text
        val blocks = splitMarkdownBlocks(currentText)
        val block = blocks.getOrNull(blockIndexForOffset(blocks, request.offset, currentText.length))
        if (block == null) {
            if (currentText.isEmpty()) {
                active = ActiveBlock(0, 0, nextToken(), MarkdownBlockKind.PARAGRAPH)
            }
            return@LaunchedEffect
        }
        val offset = request.offset.coerceIn(block.start, block.end)
        val selection = value.selection
        if (selection.min < block.start || selection.max > block.end) {
            val cursor = TextRange(offset)
            onValueChange(TextFieldValue(currentText, cursor))
        }
        active = ActiveBlock(block.start, block.end, nextToken(), block.kind)
    }

    // Live dictation (and other external edits) change the text under the active block.
    // Re-locate that block's boundaries without replacing the field, so focus and the
    // keyboard stay intact and the caret keeps its place inside the new text.
    LaunchedEffect(externalRevision) {
        if (externalRevision == 0) return@LaunchedEffect
        val currentActive = active ?: return@LaunchedEffect
        if (safeActive == null) return@LaunchedEffect
        val currentText = value.text
        val blocks = splitMarkdownBlocks(currentText)
        val caret = value.selection.max.coerceIn(0, currentText.length)
        val index = blockIndexForOffset(blocks, caret, currentText.length)
        val block = blocks.getOrNull(index) ?: return@LaunchedEffect
        active = currentActive.copy(start = block.start, end = block.end, kind = block.kind)
    }

    LatexMathPlugin {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 220.dp)
                .testTag("editor-live-root")
                .pointerInput(safeActive?.token) {
                    detectTapGestures(
                        onTap = {
                            if (active != null) {
                                active = null
                                focusManager.clearFocus()
                            }
                        },
                    )
                },
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                beforeBlocks.forEachIndexed { index, block ->
                    key("block-${block.start}-${block.end}") {
                        RenderedBlock(
                            block = block,
                            style = markdownStyle,
                            tag = "note-block-$index",
                            loadImage = loadImage,
                            onImageClick = onImageClick,
                            loadVoice = loadVoice,
                            voicePlaybackFactory = voicePlaybackFactory,
                            onVoiceRename = onVoiceRename,
                            onVoiceReplace = onVoiceReplace,
                            onVoiceDelete = onVoiceDelete,
                            onActivate = { activateRenderedBlock(block) },
                        )
                    }
                }

                if (safeActive != null) {
                    key("active-${safeActive.token}") {
                        ActiveBlockField(
                            block = safeActive,
                            fullValue = value,
                            placeholder = if (beforeBlocks.isEmpty() && afterBlocks.isEmpty()) placeholder else null,
                            onValueChange = onValueChange,
                            onLocalChange = { updated, local ->
                                if (active?.token == updated.token) {
                                    active = updated.copy(end = updated.start + local.text.length)
                                }
                            },
                            onFocusLost = { token ->
                                if (active?.token == token) active = null
                            },
                        )
                    }
                }

                if (safeActive == null && beforeBlocks.isEmpty() && afterBlocks.isEmpty()) {
                    EmptyBlockPlaceholder(
                        placeholder = placeholder,
                        onClick = {
                            active = ActiveBlock(0, 0, nextToken(), MarkdownBlockKind.PARAGRAPH)
                            onValueChange(TextFieldValue(text, TextRange(0)))
                        },
                    )
                }

                val renderedOffset = beforeBlocks.size + if (safeActive != null) 1 else 0
                afterBlocks.forEachIndexed { index, block ->
                    key("block-${block.start}-${block.end}") {
                        RenderedBlock(
                            block = block,
                            style = markdownStyle,
                            tag = "note-block-${renderedOffset + index}",
                            loadImage = loadImage,
                            onImageClick = onImageClick,
                            loadVoice = loadVoice,
                            voicePlaybackFactory = voicePlaybackFactory,
                            onVoiceRename = onVoiceRename,
                            onVoiceReplace = onVoiceReplace,
                            onVoiceDelete = onVoiceDelete,
                            onActivate = { activateRenderedBlock(block) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RenderedBlock(
    block: MarkdownBlock,
    style: com.swmansion.enriched.markdown.compose.MarkdownStyle,
    tag: String,
    loadImage: suspend (String) -> ImageBitmap?,
    onImageClick: (NoteImageBlock, ImageBitmap) -> Unit,
    loadVoice: suspend (String) -> NoteVoiceData?,
    voicePlaybackFactory: VoicePlaybackFactory?,
    onVoiceRename: (NoteVoiceBlock, String) -> Unit,
    onVoiceReplace: (NoteVoiceBlock) -> Unit,
    onVoiceDelete: (NoteVoiceBlock) -> Unit,
    onActivate: () -> Unit,
) {
    val image = if (block.kind == MarkdownBlockKind.PARAGRAPH) parseNoteImageBlock(block.raw) else null
    val voice = if (block.kind == MarkdownBlockKind.PARAGRAPH && image == null) {
        parseNoteVoiceBlock(block.raw)
    } else {
        null
    }
    when {
        image != null -> NoteImageBlockView(
            image = image,
            tag = tag,
            loadImage = loadImage,
            onOpenImage = onImageClick,
            onEdit = onActivate,
        )

        voice != null -> NoteVoiceBlockView(
            voice = voice,
            tag = tag,
            loadVoice = loadVoice,
            playbackFactory = voicePlaybackFactory,
            onEdit = onActivate,
            onRename = { label -> onVoiceRename(voice, label) },
            onReplace = { onVoiceReplace(voice) },
            onDelete = { onVoiceDelete(voice) },
        )

        else -> RenderedMarkdownBlock(
            markdown = block.raw,
            kind = block.kind,
            style = style,
            tag = tag,
            onActivate = onActivate,
        )
    }
}

@Composable
private fun EmptyBlockPlaceholder(
    placeholder: String,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 180.dp)
            .clickable(onClick = onClick)
            .testTag("editor-empty-placeholder"),
    ) {
        Text(
            text = placeholder,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 15.sp,
                lineHeight = 27.sp,
            ),
            color = colors.muted,
        )
    }
}

@Composable
private fun ActiveBlockField(
    block: ActiveBlock,
    fullValue: TextFieldValue,
    placeholder: String?,
    onValueChange: (TextFieldValue) -> Unit,
    onLocalChange: (ActiveBlock, TextFieldValue) -> Unit,
    onFocusLost: (Int) -> Unit,
) {
    val fullText = fullValue.text
    val start = block.start.coerceIn(0, fullText.length)
    val end = block.end.coerceIn(start, fullText.length)
    val raw = fullText.substring(start, end)

    val selection = fullValue.selection
    val selectionInside = selection.min in start..end && selection.max in start..end
    val localSelection = if (selectionInside) {
        TextRange((selection.min - start).coerceIn(0, raw.length), (selection.max - start).coerceIn(0, raw.length))
    } else {
        TextRange(raw.length)
    }
    val localComposition = fullValue.composition
        ?.takeIf { it.min in start..end && it.max in start..end }
        ?.let { TextRange((it.min - start).coerceIn(0, raw.length), (it.max - start).coerceIn(0, raw.length)) }
    val localValue = TextFieldValue(raw, localSelection, localComposition)

    val focusRequester = remember(block.token) { FocusRequester() }
    var hasFocused by remember(block.token) { mutableStateOf(false) }
    LaunchedEffect(block.token) { focusRequester.requestFocus() }

    val colorScheme = MaterialTheme.colorScheme
    val direction = when (block.kind) {
        MarkdownBlockKind.CODE, MarkdownBlockKind.MATH, MarkdownBlockKind.RULE -> TextDirection.Ltr
        else -> lineTextDirection(raw, fallback = LineDirection.RTL)
    }
    val layoutDirection = if (direction == TextDirection.Ltr) LayoutDirection.Ltr else LayoutDirection.Rtl
    val baseStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 27.sp)
    val textStyle = when (block.kind) {
        MarkdownBlockKind.HEADING -> baseStyle.copy(fontSize = 18.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold)
        MarkdownBlockKind.CODE, MarkdownBlockKind.MATH, MarkdownBlockKind.TABLE, MarkdownBlockKind.RULE ->
            baseStyle.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 23.sp)
        else -> baseStyle
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.55f)),
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                if (raw.isEmpty() && placeholder != null) {
                    Text(
                        text = placeholder,
                        style = textStyle,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
                BasicTextField(
                    value = localValue,
                    onValueChange = { local ->
                        val newFullText = fullText.substring(0, start) + local.text + fullText.substring(end)
                        val newMin = (start + local.selection.min).coerceIn(0, newFullText.length)
                        val newMax = (start + local.selection.max).coerceIn(0, newFullText.length)
                        val newComposition = local.composition?.let {
                            TextRange(
                                (start + it.min).coerceIn(0, newFullText.length),
                                (start + it.max).coerceIn(0, newFullText.length),
                            )
                        }
                        onLocalChange(block.copy(end = start + local.text.length), local)
                        onValueChange(TextFieldValue(newFullText, TextRange(newMin, newMax), newComposition))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = if (placeholder != null) 180.dp else 28.dp)
                        .focusRequester(focusRequester)
                        .onFocusChanged { state ->
                            if (state.isFocused) {
                                hasFocused = true
                            } else if (hasFocused) {
                                hasFocused = false
                                onFocusLost(block.token)
                            }
                        }
                        .testTag("editor-active-block"),
                    textStyle = textStyle.copy(
                        color = colorScheme.onSurface,
                        textAlign = TextAlign.Start,
                        textDirection = direction,
                    ),
                    cursorBrush = SolidColor(colorScheme.primary),
                )
            }
        }
    }
}
