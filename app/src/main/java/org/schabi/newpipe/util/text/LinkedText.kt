package org.schabi.newpipe.util.text

import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.CharacterStyle
import android.text.style.ClickableSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.URLSpan
import android.text.style.UnderlineSpan
import android.text.util.Linkify
import android.util.Patterns
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import org.schabi.newpipe.windtunnel.WindTunnel

/**
 * Text with links in it, as [TextLinkifier] makes them. A tap follows a link, a long press does
 * whatever [LongPressClickableSpan] says, usually copying it.
 */
@Composable
fun LinkedText(
    text: CharSequence,
    modifier: Modifier = Modifier,
    style: TextStyle = WindTunnel.Label,
    color: Color = WindTunnel.Milk,
    maxLines: Int = Int.MAX_VALUE,
    textAlign: TextAlign? = null,
    onTextLayout: (TextLayoutResult) -> Unit = {}
) {
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    val shown = remember(text, view) { text.toAnnotated { it.onClick(view) } }
    val layout = remember { arrayOfNulls<TextLayoutResult>(1) }
    val held = (text as? Spanned)?.getSpans(0, text.length, LongPressClickableSpan::class.java).orEmpty()
    val hold = if (held.isEmpty()) {
        Modifier
    } else {
        Modifier.pointerInput(text) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val offset = layout[0]?.getOffsetForPosition(down.position) ?: return@awaitEachGesture
                val link = held.firstOrNull { offset in (text as Spanned).getSpanStart(it) until text.getSpanEnd(it) } ?: return@awaitEachGesture
                var done = false
                try {
                    withTimeout(viewConfiguration.longPressTimeoutMillis) {
                        waitForUpOrCancellation(PointerEventPass.Initial)
                        done = true
                    }
                } catch (_: androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException) {
                    // still held
                }
                if (!done) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    link.onLongClick(view)
                    // nothing else may react to this touch
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                }
            }
        }
    }
    Text(
        shown,
        modifier.then(hold),
        color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        textAlign = textAlign,
        style = style,
        onTextLayout = {
            layout[0] = it
            onTextLayout(it)
        }
    )
}

/** Takes in any text and makes plain web addresses in it clickable. The links that are there already stay. */
fun CharSequence.withWebLinks(): CharSequence = SpannableString(this).also { text ->
    // names of files look like addresses as well
    Linkify.addLinks(text, Patterns.WEB_URL, null, { found, start, _ -> found.startsWith("http", start) }, null)
}

/** The same text for Compose, with its links in the colours of the app. */
fun CharSequence.toAnnotated(onClick: (ClickableSpan) -> Unit): AnnotatedString {
    if (this !is Spanned) return AnnotatedString(toString())
    val builder = AnnotatedString.Builder(toString())
    for (span in getSpans(0, length, CharacterStyle::class.java)) {
        val start = getSpanStart(span)
        val end = getSpanEnd(span)
        if (start >= end) continue
        val style = when (span) {
            is URLSpan -> {
                builder.addLink(LinkAnnotation.Clickable(span.url, LINK) { onClick(span) }, start, end)
                null
            }

            is ClickableSpan -> {
                builder.addLink(LinkAnnotation.Clickable("link", LINK) { onClick(span) }, start, end)
                null
            }

            is StyleSpan -> SpanStyle(
                fontWeight = FontWeight.Bold.takeIf { span.style and Typeface.BOLD != 0 },
                fontStyle = FontStyle.Italic.takeIf { span.style and Typeface.ITALIC != 0 }
            )

            is UnderlineSpan -> SpanStyle(textDecoration = TextDecoration.Underline)

            is StrikethroughSpan -> SpanStyle(textDecoration = TextDecoration.LineThrough)

            is RelativeSizeSpan -> SpanStyle(fontSize = span.sizeChange.em)

            is ForegroundColorSpan -> SpanStyle(color = Color(span.foregroundColor))

            else -> null
        }
        if (style != null) builder.addStyle(style, start, end)
    }
    return builder.toAnnotatedString()
}

private val LINK get() = TextLinkStyles(SpanStyle(color = WindTunnel.Mint), pressedStyle = SpanStyle(color = WindTunnel.Mint, background = WindTunnel.Mint.copy(alpha = 0.2f)))
