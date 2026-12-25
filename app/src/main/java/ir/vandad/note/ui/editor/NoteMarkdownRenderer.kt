package ir.vandad.note.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swmansion.enriched.markdown.compose.CodeBlockLayout
import com.swmansion.enriched.markdown.compose.EnrichedMarkdownText
import com.swmansion.enriched.markdown.compose.MarkdownOptions
import com.swmansion.enriched.markdown.compose.MarkdownStyle
import com.swmansion.enriched.markdown.compose.markdownStyle
import com.swmansion.enriched.markdown.math.compose.inlineMath
import com.swmansion.enriched.markdown.math.compose.math
import ir.vandad.note.R
import ir.vandad.note.ui.theme.NoteTheme
import ir.vandad.note.ui.theme.rememberVazirmatnFontFamily

/** Obsidian/GitHub syntax that Enriched Markdown keeps off by default. */
internal val NoteMarkdownOptions = MarkdownOptions(
    admonitions = true,
    highlight = true,
    superscript = true,
    hardSoftBreaks = true,
)

/**
 * Colors, type and spacing of rendered markdown in the current app theme.
 * The library defaults are a light palette, so every text and table color is set here.
 */
@Composable
internal fun rememberNoteMarkdownStyle(): MarkdownStyle {
    val colorScheme = MaterialTheme.colorScheme
    val colors = NoteTheme.colors
    val noteFontFamily = rememberVazirmatnFontFamily() ?: FontFamily.Default
    return remember(colorScheme, colors, noteFontFamily) {
        markdownStyle {
            paragraph {
                fontFamily = noteFontFamily
                fontSize = 15.sp
                lineHeight = 27.sp
                color = colorScheme.onSurface
                marginTop = 2.dp
                marginBottom = 10.dp
            }
            h1 {
                fontFamily = noteFontFamily
                fontSize = 25.sp
                lineHeight = 36.sp
                fontWeight = FontWeight.Bold
                color = colorScheme.onSurface
                marginTop = 6.dp
                marginBottom = 10.dp
            }
            h2 {
                fontFamily = noteFontFamily
                fontSize = 21.sp
                lineHeight = 32.sp
                fontWeight = FontWeight.Bold
                color = colorScheme.onSurface
                marginTop = 6.dp
                marginBottom = 8.dp
            }
            h3 {
                fontFamily = noteFontFamily
                fontSize = 18.sp
                lineHeight = 29.sp
                fontWeight = FontWeight.SemiBold
                color = colorScheme.onSurface
                marginTop = 4.dp
                marginBottom = 8.dp
            }
            h4 {
                fontFamily = noteFontFamily
                fontSize = 16.sp
                lineHeight = 27.sp
                fontWeight = FontWeight.SemiBold
                color = colorScheme.onSurface
                marginBottom = 6.dp
            }
            h5 {
                fontFamily = noteFontFamily
                color = colorScheme.onSurface
            }
            h6 {
                fontFamily = noteFontFamily
                color = colors.muted
            }
            strong {
                color = colorScheme.onSurface
                fontWeight = FontWeight.Bold
            }
            emphasis {
                color = colorScheme.onSurface
            }
            link {
                color = colorScheme.primary
                textDecoration = TextDecoration.Underline
            }
            code {
                color = colorScheme.onSurface
                backgroundColor = colorScheme.surfaceContainerHigh
                borderColor = colors.border
            }
            codeBlock {
                fontFamily = FontFamily.Monospace
                fontSize = 13.sp
                lineHeight = 22.sp
                color = colorScheme.onSurface
                backgroundColor = colors.codeSurface
                borderColor = colors.border
                borderWidth = 1.dp
                cornerRadius = 10.dp
                padding = 12.dp
                marginBottom = 12.dp
            }
            blockquote {
                fontFamily = noteFontFamily
                fontSize = 15.sp
                lineHeight = 27.sp
                color = colorScheme.onSurfaceVariant
                borderColor = colorScheme.primary
                borderWidth = 3.dp
                gapWidth = 12.dp
                backgroundColor = colorScheme.surface
                cornerRadius = 8.dp
                padding = 10.dp
                marginBottom = 12.dp
            }
            list {
                fontFamily = noteFontFamily
                fontSize = 15.sp
                lineHeight = 27.sp
                color = colorScheme.onSurface
                bulletColor = colorScheme.primary
                markerColor = colorScheme.primary
                gapWidth = 10.dp
                marginStart = 18.dp
                marginBottom = 10.dp
            }
            taskList {
                checkedColor = colorScheme.primary
                checkmarkColor = colorScheme.background
                borderColor = colors.muted
                checkboxSize = 16.dp
                checkboxCornerRadius = 4.dp
                checkedTextColor = colors.muted
                checkedStrikethrough = true
            }
            table {
                fontFamily = noteFontFamily
                fontSize = 14.sp
                lineHeight = 23.sp
                color = colorScheme.onSurface
                headerTextColor = colorScheme.onSurface
                headerBackgroundColor = colorScheme.surfaceContainerHigh
                rowEvenBackgroundColor = colorScheme.surface
                rowOddBackgroundColor = colorScheme.background
                borderColor = colors.border
                borderWidth = 1.dp
                cornerRadius = 10.dp
                cellPaddingHorizontal = 12.dp
                cellPaddingVertical = 9.dp
                marginTop = 4.dp
                marginBottom = 14.dp
                alignment = Alignment.Start
            }
            thematicBreak {
                color = colors.border
                height = 1.dp
                marginTop = 12.dp
                marginBottom = 12.dp
            }
            inlineMath {
                color = colorScheme.onSurface
            }
            math {
                color = colorScheme.onSurface
                backgroundColor = colorScheme.surface
                fontSize = 20.sp
                padding = 14.dp
                marginTop = 4.dp
                marginBottom = 14.dp
                alignment = Alignment.CenterHorizontally
            }
            spoiler {
                color = colors.muted
            }
        }
    }
}

/**
 * One unfocused markdown block rendered natively: real RaTeX math and a GFM
 * table with a header row and cell borders. A transparent tap layer sits over
 * the rendered block so one tap returns the block to raw editing.
 */
@Composable
internal fun RenderedMarkdownBlock(
    markdown: String,
    kind: MarkdownBlockKind,
    style: MarkdownStyle,
    tag: String,
    onActivate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val editLabel = stringResource(R.string.editor_edit_block)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Transparent),
    ) {
        EnrichedMarkdownText(
            markdown = markdown,
            modifier = Modifier.fillMaxWidth(),
            style = style,
            options = NoteMarkdownOptions,
            selectable = false,
            codeBlockLayout = if (kind == MarkdownBlockKind.CODE) CodeBlockLayout.Scrollable else CodeBlockLayout.Wrapping,
            taskListToggleEnabled = false,
            includeLastBlockMargin = false,
        )
        // A tap on any part of the rendered block returns to raw editing.
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(8.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onActivate,
                )
                .semantics { contentDescription = editLabel }
                .testTag(tag),
        )
    }
}
