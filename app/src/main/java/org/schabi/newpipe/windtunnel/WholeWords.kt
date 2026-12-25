package org.schabi.newpipe.windtunnel

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em

/** A heading. It is written smaller if one of its words is too long for a line and would have to be torn apart. */
@Composable
fun Heading(text: String, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) = Text(
    text,
    modifier,
    autoSize = WholeWords(style.fontSize),
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
    // the lines have to move closer together with the letters
    style = style.copy(lineHeight = (style.lineHeight.value / style.fontSize.value).em)
)

private class WholeWords(private val size: TextUnit) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        var part = 1f
        while (part > SMALLEST && performLayout(constraints, text, size * part).tearsWords(text.text)) part -= STEP
        return size * part
    }

    override fun equals(other: Any?) = other is WholeWords && other.size == size

    override fun hashCode() = size.hashCode()

    private companion object {
        const val SMALLEST = 0.6f
        const val STEP = 0.05f
    }
}

private fun TextLayoutResult.tearsWords(text: String) = (0 until lineCount - 1).any { line ->
    val end = getLineEnd(line)
    end in 1 until text.length && text[end - 1].isPartOfWord() && text[end].isPartOfWord()
}

/** The scripts from Thai onwards have no spaces between words, and may be broken nearly anywhere. */
private fun Char.isPartOfWord() = this == '_' || (isLetterOrDigit() && this < '฀')
