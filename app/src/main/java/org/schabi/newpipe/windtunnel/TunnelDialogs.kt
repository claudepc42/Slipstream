package org.schabi.newpipe.windtunnel

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import java.util.function.BiConsumer
import java.util.function.Consumer
import org.schabi.newpipe.R
import org.schabi.newpipe.util.text.LinkedText

/**
 * Questions and choices for code that is not written with Compose. They slide up from the bottom,
 * over whatever the activity shows.
 */
object TunnelDialogs {
    /** Something to pick from a list. */
    @JvmStatic
    @JvmOverloads
    fun choose(context: Context, title: String, subtitle: String?, choices: List<Choice>, onCancel: Runnable? = null) = show(context, title, subtitle, onCancel) { close -> SheetChoices(choices, close) }

    /**
     * Something to pick from a list, just this once or from now on.
     *
     * @param option what the switch for the latter is called
     * @param onPicked gets the place in the list, and whether that is to be remembered
     */
    @JvmStatic
    fun chooseOnceOrAlways(context: Context, title: String, choices: List<Choice>, option: String, onPicked: BiConsumer<Int, Boolean>, onCancel: Runnable) = show(context, title, null, onCancel) { close ->
        var always by remember { mutableStateOf(false) }
        SheetChoices(choices.mapIndexed { index, choice -> Choice(choice.label, choice.icon, choice.checked) { onPicked.accept(index, always) } }, close)
        Row(
            Modifier.fillMaxWidth().toggleable(always, role = Role.Switch) { always = it }.padding(horizontal = 24.dp, vertical = 16.dp),
            Arrangement.spacedBy(16.dp),
            Alignment.CenterVertically
        ) {
            Text(option, Modifier.weight(1f), WindTunnel.Milk.copy(alpha = 0.8f), style = WindTunnel.Label)
            TunnelToggle(always)
        }
    }

    /**
     * A question with a clear answer.
     *
     * @param others further answers, below the first one
     */
    @JvmStatic
    @JvmOverloads
    fun ask(context: Context, title: String, text: CharSequence?, answer: String, onAnswer: Runnable, others: List<Choice> = emptyList(), onCancel: Runnable? = null) = show(context, title, null, onCancel) { close ->
        Question(text, listOf(Choice(answer) { onAnswer.run() }) + others, context.getString(R.string.cancel), close)
    }

    /** Something to know, without anything to decide. */
    @JvmStatic
    fun tell(context: Context, title: String, text: CharSequence?) = show(context, title, null, null) { close -> Question(text, listOf(Choice(context.getString(R.string.ok)) {}), null, close) }

    /**
     * Some of several things.
     *
     * @param onDone gets a value for each of [names]
     */
    @JvmStatic
    fun chooseSeveral(context: Context, title: String, names: List<String>, chosen: BooleanArray, answer: String, onDone: Consumer<BooleanArray>) = show(context, title, null, null) { close ->
        val on = remember { mutableStateListOf(*chosen.toTypedArray()) }
        names.forEachIndexed { index, name ->
            Row(
                Modifier.fillMaxWidth().toggleable(on[index], role = Role.Checkbox) { on[index] = it }.heightIn(min = 52.dp).padding(horizontal = 24.dp, vertical = 8.dp),
                Arrangement.spacedBy(16.dp),
                Alignment.CenterVertically
            ) {
                Text(name, Modifier.weight(1f), style = WindTunnel.MenuItem)
                TunnelToggle(on[index])
            }
        }
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp)) { Answers(listOf(Choice(answer) { onDone.accept(on.toBooleanArray()) }), context.getString(R.string.cancel), close) }
    }

    /** Like [ask], with a switch that changes what the answer does. */
    @JvmStatic
    fun askWithOption(context: Context, title: String, text: CharSequence?, option: String, answer: String, onAnswer: Consumer<Boolean>) = show(context, title, null, null) { close ->
        var on by remember { mutableStateOf(false) }
        Column(Modifier.padding(horizontal = 24.dp), Arrangement.spacedBy(14.dp)) {
            if (text != null) LinkedText(text, color = WindTunnel.Milk.copy(alpha = 0.86f))
            Row(
                Modifier.fillMaxWidth().toggleable(on, role = Role.Switch) { on = it }.padding(vertical = 12.dp),
                Arrangement.spacedBy(16.dp),
                Alignment.CenterVertically
            ) {
                Text(option, Modifier.weight(1f), style = WindTunnel.MenuItem)
                TunnelToggle(on)
            }
            Answers(listOf(Choice(answer) { onAnswer.accept(on) }), context.getString(R.string.cancel), close)
        }
    }

    /** A name or something else to type. */
    @JvmStatic
    @JvmOverloads
    fun enterText(context: Context, title: String, label: String, initial: String, answer: String, onAnswer: Consumer<String>, type: KeyboardType = KeyboardType.Text) = show(context, title, null, null) { close ->
        var text by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
        val done = {
            close()
            onAnswer.accept(text.text)
        }
        Column(Modifier.imePadding().padding(horizontal = 24.dp), Arrangement.spacedBy(16.dp)) {
            TunnelTextField(text, { text = it }, label, onDone = done, type = type, grabFocus = true)
            Answers(listOf(Choice(answer) { onAnswer.accept(text.text) }), context.getString(R.string.cancel), close)
        }
    }

    /** An address on the web to type. */
    @JvmStatic
    fun enterUrl(context: Context, title: String, label: String, answer: String, onAnswer: Consumer<String>) = enterText(context, title, label, "", answer, onAnswer, KeyboardType.Uri)

    private fun show(context: Context, title: String, subtitle: String?, onCancel: Runnable?, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
        val activity = context.activity() ?: return
        if (activity.isFinishing || activity.isDestroyed) return
        val decor = activity.window.decorView as ViewGroup
        val view = ComposeView(activity)
        view.setContent {
            WindTunnelTheme {
                // what is picked may well open the next sheet, so this one has to be gone by then
                var answered by remember { mutableStateOf(false) }
                TunnelSheet(
                    {
                        decor.removeView(view)
                        if (!answered) onCancel?.run()
                    },
                    title,
                    subtitle
                ) {
                    content {
                        answered = true
                        decor.removeView(view)
                    }
                }
            }
        }
        decor.addView(view)
    }

    private tailrec fun Context.activity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.activity()
        else -> null
    }
}

@Composable
internal fun Question(text: CharSequence?, answers: List<Choice>, cancel: String?, close: () -> Unit) {
    Column(Modifier.padding(horizontal = 24.dp), Arrangement.spacedBy(20.dp)) {
        if (!text.isNullOrEmpty()) LinkedText(text, color = WindTunnel.Milk.copy(alpha = 0.86f))
        Answers(answers, cancel, close)
    }
}

@Composable
private fun Answers(answers: List<Choice>, cancel: String?, close: () -> Unit) {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        answers.forEachIndexed { index, answer ->
            TunnelButton(
                answer.label,
                {
                    close()
                    answer.onPick()
                },
                Modifier.fillMaxWidth(),
                primary = index == 0,
                icon = answer.icon
            )
        }
        if (cancel != null) TunnelButton(cancel, close, Modifier.fillMaxWidth(), primary = false)
    }
}

/** A line to type into. */
@Composable
fun TunnelTextField(
    value: TextFieldValue,
    onChange: (TextFieldValue) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    onDone: (() -> Unit)? = null,
    type: KeyboardType = KeyboardType.Text,
    grabFocus: Boolean = false,
    lines: Int = 1
) {
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    if (grabFocus) LaunchedEffect(Unit) { focus.requestFocus() }
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = if (lines > 1) (24 * lines + 28).dp else 54.dp)
            .background(WindTunnel.Well, RoundedCornerShape(27.dp))
            .border(if (focused) 1.6.dp else 1.dp, if (focused) WindTunnel.Coral else WindTunnel.Milk.copy(alpha = 0.35f), RoundedCornerShape(27.dp))
            .padding(horizontal = 20.dp, vertical = 14.dp),
        if (lines > 1) Alignment.TopStart else Alignment.CenterStart
    ) {
        if (value.text.isEmpty()) Text(label, color = WindTunnel.Milk.copy(alpha = 0.5f), style = WindTunnel.MenuItem)
        BasicTextField(
            value,
            onChange,
            Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label },
            textStyle = WindTunnel.MenuItem.copy(color = WindTunnel.Milk),
            keyboardOptions = KeyboardOptions(
                capitalization = if (type == KeyboardType.Text) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
                keyboardType = type,
                imeAction = if (lines > 1) ImeAction.Default else ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
            singleLine = lines == 1,
            cursorBrush = SolidColor(WindTunnel.Coral)
        )
    }
}
