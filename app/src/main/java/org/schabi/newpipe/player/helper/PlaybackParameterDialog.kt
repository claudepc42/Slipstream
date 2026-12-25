package org.schabi.newpipe.player.helper

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.fragment.app.DialogFragment
import androidx.preference.PreferenceManager
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import org.schabi.newpipe.R
import org.schabi.newpipe.download.DownloadSheets
import org.schabi.newpipe.util.SliderStrategy
import org.schabi.newpipe.windtunnel.TunnelButton
import org.schabi.newpipe.windtunnel.TunnelChip
import org.schabi.newpipe.windtunnel.TunnelSlider
import org.schabi.newpipe.windtunnel.TunnelToggle
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindowSheet
import org.schabi.newpipe.windtunnel.sheetView

/** How fast and how high a video is played. What is changed can be heard at once. */
class PlaybackParameterDialog : DialogFragment() {
    private var callback: Callback? = null
    private lateinit var state: PlaybackParameterState

    fun interface Callback {
        fun onPlaybackParameterChanged(playbackTempo: Float, playbackPitch: Float, playbackSkipSilence: Boolean)
    }

    override fun onAttach(context: Context) {
        super.onAttach(context)
        if (context is Callback) {
            callback = context
        } else if (callback == null) {
            dismiss()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_FRAME, R.style.WindTunnelSheetTheme)
        val initial = requireArguments()
        state = PlaybackParameterState(requireContext(), initial.toParameters(), (savedInstanceState ?: initial).toParameters()) {
            callback?.onPlaybackParameterChanged(it.tempo.toFloat(), it.pitch.toFloat(), it.skipSilence)
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View = sheetView { PlaybackParameterSheet(state) { dismiss() } }

    override fun onStart() {
        super.onStart()
        DownloadSheets.fillScreen(dialog)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putAll(state.now.toBundle())
    }

    companion object {
        private const val TEMPO = "tempo"
        private const val PITCH = "pitch"
        private const val SKIP_SILENCE = "skip_silence"

        private fun PlaybackParameters.toBundle() = Bundle().also {
            it.putDouble(TEMPO, tempo)
            it.putDouble(PITCH, pitch)
            it.putBoolean(SKIP_SILENCE, skipSilence)
        }

        private fun Bundle.toParameters() = PlaybackParameters(getDouble(TEMPO, 1.0), getDouble(PITCH, 1.0), getBoolean(SKIP_SILENCE))

        @JvmStatic
        fun newInstance(playbackTempo: Double, playbackPitch: Double, playbackSkipSilence: Boolean, callback: Callback) = PlaybackParameterDialog().also {
            it.callback = callback
            it.arguments = PlaybackParameters(playbackTempo, playbackPitch, playbackSkipSilence).toBundle()
        }
    }
}

/** @param pitch 1 is what it was recorded with, 2 is an octave higher */
internal data class PlaybackParameters(val tempo: Double = 1.0, val pitch: Double = 1.0, val skipSilence: Boolean = false)

/** Keeps speed and pitch together, unless they are to be changed separately. */
@Stable
internal class PlaybackParameterState(private val context: Context, private val initial: PlaybackParameters, start: PlaybackParameters, private val onChange: (PlaybackParameters) -> Unit) {
    private val prefs = PreferenceManager.getDefaultSharedPreferences(context)
    var tempo by mutableDoubleStateOf(start.tempo.coerceIn(LEAST, MOST))
        private set
    var pitch by mutableDoubleStateOf(start.pitch.coerceIn(LEAST, MOST))
        private set
    var skipSilence by mutableStateOf(start.skipSilence)
        private set

    /** The pitch goes in steps of a piano instead of percent. */
    var bySemitones by mutableStateOf(prefs.getBoolean(key(R.string.playback_adjust_by_semitones_key), false))
        private set
    var areSeparate by mutableStateOf(prefs.getBoolean(key(R.string.playback_unhook_key), true))
        private set

    /** How much the buttons beside the sliders change. */
    var step by mutableDoubleStateOf(prefs.getFloat(key(R.string.adjustment_step_key), 0.25f).toDouble())
        private set
    val now get() = PlaybackParameters(tempo, pitch, skipSilence)

    init {
        if (!areSeparate) bringTogether()
        if (bySemitones && validPitch(pitch) != pitch) changePitch(pitch)
    }

    private fun key(@StringRes id: Int) = context.getString(id)

    fun changeTempo(value: Double) {
        tempo = value.coerceIn(LEAST, MOST)
        if (!areSeparate) pitch = validPitch(value)
        onChange(now)
    }

    fun changePitch(value: Double) {
        pitch = validPitch(value)
        if (!areSeparate) tempo = value.coerceIn(LEAST, MOST)
        onChange(now)
    }

    private fun validPitch(value: Double): Double {
        val valid = value.coerceIn(LEAST, MOST)
        return if (bySemitones) PlayerSemitoneHelper.semitonesToPercent(PlayerSemitoneHelper.percentToSemitones(valid)) else valid
    }

    fun skipSilence(skip: Boolean) {
        skipSilence = skip
        onChange(now)
    }

    fun changeBySemitones(semitones: Boolean) {
        prefs.edit { putBoolean(key(R.string.playback_adjust_by_semitones_key), semitones) }
        bySemitones = semitones
        if (semitones) {
            // it could be between two of them
            if (validPitch(pitch) != pitch) changePitch(pitch)
        } else if (!areSeparate) {
            bringTogether()
        }
    }

    fun separate(separate: Boolean) {
        prefs.edit { putBoolean(key(R.string.playback_unhook_key), separate) }
        areSeparate = separate
        if (!separate) bringTogether()
    }

    /** To the lower one of both. */
    private fun bringTogether() {
        if (tempo == pitch) return
        val both = min(tempo, pitch)
        tempo = both
        pitch = validPitch(both)
        onChange(now)
    }

    fun chooseStep(value: Double) {
        prefs.edit { putFloat(key(R.string.adjustment_step_key), value.toFloat()) }
        step = value
    }

    fun set(parameters: PlaybackParameters) {
        tempo = parameters.tempo
        pitch = validPitch(parameters.pitch)
        skipSilence = parameters.skipSilence
        onChange(now)
    }

    fun undo() = set(initial)

    companion object {
        // Minimum allowable range in ExoPlayer
        const val LEAST = 0.1
        const val MOST = 3.0
        val STEPS = listOf(0.01, 0.05, 0.1, 0.25, 1.0)
        val USUAL = listOf(0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0)
    }
}

private const val SLIDER_STEPS = 10_000

/** Finer around the normal speed, which is in the middle. */
private val SLIDER = SliderStrategy.Quadratic(PlaybackParameterState.LEAST, PlaybackParameterState.MOST, 1.0, SLIDER_STEPS)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlaybackParameterSheet(state: PlaybackParameterState, onDismiss: () -> Unit) = WindowSheet(onDismiss, stringResource(R.string.playback_speed_control)) {
    Column(Modifier.padding(horizontal = 24.dp), Arrangement.spacedBy(4.dp)) {
        Amount(stringResource(R.string.playback_tempo), PlayerHelper.formatSpeed(state.tempo))
        Stepped(state.tempo, state.step, stringResource(R.string.playback_tempo), state::changeTempo)
        FlowRow(Modifier.padding(top = 4.dp), Arrangement.spacedBy(7.dp), Arrangement.spacedBy(7.dp)) {
            for (speed in PlaybackParameterState.USUAL) TunnelChip(PlayerHelper.formatSpeed(speed), abs(state.tempo - speed) < 0.004, { state.changeTempo(speed) }, sidePadding = 13.dp)
        }

        Row(Modifier.fillMaxWidth().padding(top = 18.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Amount(stringResource(R.string.playback_pitch), if (state.bySemitones) PlayerSemitoneHelper.formatPitchSemitones(state.pitch) else PlayerHelper.formatPitch(state.pitch), Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                TunnelChip(stringResource(R.string.percent), !state.bySemitones, { state.changeBySemitones(false) }, sidePadding = 13.dp)
                TunnelChip(stringResource(R.string.semitone), state.bySemitones, { state.changeBySemitones(true) }, sidePadding = 13.dp)
            }
        }
        if (state.bySemitones) {
            val semitones = PlayerSemitoneHelper.percentToSemitones(state.pitch)
            fun change(to: Int) = state.changePitch(PlayerSemitoneHelper.semitonesToPercent(to))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TunnelChip("−1", false, { change(semitones - 1) }, sidePadding = 13.dp)
                TunnelSlider(semitones.toFloat(), { change(it.roundToInt()) }, -12f..12f, Modifier.weight(1f).named(stringResource(R.string.playback_pitch)), steps = 23)
                TunnelChip("+1", false, { change(semitones + 1) }, sidePadding = 13.dp)
            }
        } else {
            Stepped(state.pitch, state.step, stringResource(R.string.playback_pitch), state::changePitch)
        }

        Row(Modifier.fillMaxWidth().padding(top = 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(stringResource(R.string.playback_step), color = WindTunnel.Milk.copy(alpha = 0.7f), style = WindTunnel.Label)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                for (step in PlaybackParameterState.STEPS) TunnelChip(PlayerHelper.formatPitch(step), abs(state.step - step) < 0.0001, { state.chooseStep(step) }, sidePadding = 12.dp)
            }
        }
        Option(stringResource(R.string.unhook_checkbox), state.areSeparate, Modifier.padding(top = 10.dp), state::separate)
        Option(stringResource(R.string.skip_silence_checkbox), state.skipSilence, onChange = state::skipSilence)

        TunnelButton(stringResource(R.string.ok), onDismiss, Modifier.fillMaxWidth().padding(top = 8.dp))
        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp)) {
            TunnelButton(stringResource(R.string.playback_reset), { state.set(PlaybackParameters()) }, Modifier.weight(1f), primary = false)
            TunnelButton(
                stringResource(R.string.cancel),
                {
                    state.undo()
                    onDismiss()
                },
                Modifier.weight(1f),
                primary = false
            )
        }
    }
}

@Composable
private fun Amount(name: String, value: String, modifier: Modifier = Modifier) = Column(modifier) {
    Text(name, color = WindTunnel.Milk.copy(alpha = 0.7f), style = WindTunnel.Label)
    Text(value, style = WindTunnel.Clock.copy(fontSize = 34.sp, lineHeight = 38.sp))
}

/** A slider between two buttons for small steps. */
@Composable
private fun Stepped(value: Double, step: Double, name: String, onChange: (Double) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    val amount = PlayerHelper.formatPitch(step)
    TunnelChip("−$amount", false, { onChange(value - step) }, sidePadding = 11.dp)
    TunnelSlider(SLIDER.progressOf(value).toFloat(), { onChange(SLIDER.valueOf(it.roundToInt())) }, 0f..SLIDER_STEPS.toFloat(), Modifier.weight(1f).named(name))
    TunnelChip("+$amount", false, { onChange(value + step) }, sidePadding = 11.dp)
}

private fun Modifier.named(name: String) = semantics { contentDescription = name }

@Composable
private fun Option(name: String, on: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) = Row(
    modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).padding(vertical = 12.dp),
    Arrangement.spacedBy(16.dp),
    Alignment.CenterVertically
) {
    Text(name, Modifier.weight(1f), style = WindTunnel.MenuItem)
    TunnelToggle(on)
}
