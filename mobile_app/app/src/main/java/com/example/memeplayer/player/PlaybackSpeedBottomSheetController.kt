package com.example.memeplayer.player

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.memeplayer.R
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

class PlaybackSpeedBottomSheetController(
    private val activity: AppCompatActivity,
    private val triggerButton: MaterialButton,
    initialSpeed: Float,
    initialPreservePitch: Boolean = true,
    private val onApplySpeed: (Float) -> Unit,
    private val onTogglePreservePitch: (Boolean) -> Unit = {},
    private val onUserInteraction: () -> Unit,
) {
    private var currentSpeed = initialSpeed.coerceIn(MIN_SPEED, MAX_SPEED)
    private var preservePitch = initialPreservePitch
    private var isSyncingPitchSwitch = false
    private var dialog: BottomSheetDialog? = null
    private var speedValueText: TextView? = null
    private var speedSeekBar: SeekBar? = null
    private var presetGridContainer: LinearLayout? = null
    private val presetButtons = mutableListOf<MaterialButton>()
    private var preservePitchSwitch: SwitchMaterial? = null

    fun bind() {
        triggerButton.setOnClickListener {
            onUserInteraction()
            showBottomSheet()
        }
        syncUi()
    }

    fun updateSpeed(newSpeed: Float) {
        currentSpeed = newSpeed.coerceIn(MIN_SPEED, MAX_SPEED)
        syncUi()
    }

    fun updatePreservePitch(enabled: Boolean) {
        preservePitch = enabled
        syncUi()
    }

    private fun showBottomSheet() {
        val sheet = dialog ?: createDialog().also { dialog = it }
        syncUi()
        sheet.show()
    }

    private fun createDialog(): BottomSheetDialog {
        val dialog = BottomSheetDialog(activity, R.style.BottomSheetDialog)
        val view = LayoutInflater.from(activity)
            .inflate(R.layout.sheet_playback_speed, null, false)

        speedValueText = view.findViewById(R.id.text_speed_sheet_value)
        speedSeekBar = view.findViewById(R.id.seek_speed_sheet)
        presetGridContainer = view.findViewById(R.id.chip_group_speed_presets)
        preservePitchSwitch = view.findViewById(R.id.switch_preserve_pitch)

        val slowerButton = view.findViewById<MaterialButton>(R.id.button_speed_sheet_slower)
        val resetButton = view.findViewById<MaterialButton>(R.id.button_speed_sheet_reset)
        val fasterButton = view.findViewById<MaterialButton>(R.id.button_speed_sheet_faster)

        populatePresetGrid()
        stylePitchSwitch()

        speedSeekBar?.max = 100
        speedSeekBar?.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                onUserInteraction()
                applySpeed(progressToSpeed(progress))
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                onUserInteraction()
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        preservePitchSwitch?.setOnCheckedChangeListener { _, isChecked ->
            if (isSyncingPitchSwitch) return@setOnCheckedChangeListener
            onUserInteraction()
            preservePitch = isChecked
            onTogglePreservePitch(isChecked)
        }

        slowerButton.setOnClickListener {
            onUserInteraction()
            applySpeed(currentSpeed - 0.25f)
        }
        resetButton.setOnClickListener {
            onUserInteraction()
            applySpeed(1.0f)
        }
        fasterButton.setOnClickListener {
            onUserInteraction()
            applySpeed(currentSpeed + 0.25f)
        }

        dialog.setContentView(view)
        return dialog
    }

    private fun stylePitchSwitch() {
        val sw = preservePitchSwitch ?: return
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val thumbColors = intArrayOf(
            ContextCompat.getColor(activity, R.color.primary_container),
            ContextCompat.getColor(activity, R.color.on_surface)
        )
        val trackColors = intArrayOf(
            ContextCompat.getColor(activity, R.color.on_primary_container),
            ContextCompat.getColor(activity, R.color.outline_variant)
        )
        sw.thumbTintList = ColorStateList(states, thumbColors)
        sw.trackTintList = ColorStateList(states, trackColors)
    }

    private fun populatePresetGrid() {
        val container = presetGridContainer ?: return
        container.removeAllViews()
        presetButtons.clear()

        val density = activity.resources.displayMetrics.density
        val colGapPx = (6 * density).roundToInt()
        val rowGapPx = (8 * density).roundToInt()
        val btnHeightPx = (38 * density).roundToInt()
        val cornerPx = (10 * density)

        val rows = PRESET_SPEEDS.chunked(5)
        rows.forEachIndexed { rowIdx, rowPresets ->
            val rowLayout = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (rowIdx > 0) topMargin = rowGapPx
                }
            }
            rowPresets.forEachIndexed { colIdx, preset ->
                val btn = MaterialButton(
                    activity,
                    null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle
                ).apply {
                    layoutParams = LinearLayout.LayoutParams(0, btnHeightPx, 1f).apply {
                        if (colIdx > 0) marginStart = colGapPx
                    }
                    text = formatSpeedLabel(preset)
                    textSize = 12f
                    isAllCaps = false
                    maxLines = 1
                    minWidth = 0
                    minimumWidth = 0
                    insetTop = 0
                    insetBottom = 0
                    setPadding(4, 0, 4, 0)
                    cornerRadius = cornerPx.roundToInt()
                    tag = preset
                    setOnClickListener {
                        onUserInteraction()
                        applySpeed(preset)
                    }
                }
                presetButtons.add(btn)
                rowLayout.addView(btn)
            }
            container.addView(rowLayout)
        }
    }

    private fun applySpeed(newSpeed: Float) {
        val resolvedSpeed = newSpeed.coerceIn(MIN_SPEED, MAX_SPEED)
        if (abs(resolvedSpeed - currentSpeed) < 0.001f) {
            syncUi()
            return
        }
        currentSpeed = resolvedSpeed
        onApplySpeed(currentSpeed)
        syncUi()
    }

    private fun syncUi() {
        val label = formatSpeedLabel(currentSpeed)
        triggerButton.text = label
        speedValueText?.text = label
        speedSeekBar?.progress = speedToProgress(currentSpeed)
        preservePitchSwitch?.let { toggle ->
            if (toggle.isChecked != preservePitch) {
                isSyncingPitchSwitch = true
                toggle.isChecked = preservePitch
                isSyncingPitchSwitch = false
            }
        }
        syncPresetSelection()
    }

    private fun syncPresetSelection() {
        val selectedBg = ColorStateList.valueOf(ContextCompat.getColor(activity, R.color.primary))
        val selectedStroke = ColorStateList.valueOf(ContextCompat.getColor(activity, R.color.primary_fixed))
        val selectedText = ContextCompat.getColor(activity, R.color.on_primary)

        val idleBg = ColorStateList.valueOf(ContextCompat.getColor(activity, R.color.player_pill_fill))
        val idleStroke = ColorStateList.valueOf(ContextCompat.getColor(activity, R.color.player_pill_stroke))
        val idleText = ContextCompat.getColor(activity, R.color.on_surface)

        val density = activity.resources.displayMetrics.density
        val selectedStrokeWidth = (1.5f * density).roundToInt()
        val idleStrokeWidth = (1f * density).roundToInt()

        presetButtons.forEach { btn ->
            val preset = btn.tag as? Float ?: return@forEach
            val isSelected = abs(preset - currentSpeed) < 0.001f
            btn.isSelected = isSelected
            if (isSelected) {
                btn.backgroundTintList = selectedBg
                btn.strokeColor = selectedStroke
                btn.strokeWidth = selectedStrokeWidth
                btn.setTextColor(selectedText)
                btn.typeface = Typeface.DEFAULT_BOLD
            } else {
                btn.backgroundTintList = idleBg
                btn.strokeColor = idleStroke
                btn.strokeWidth = idleStrokeWidth
                btn.setTextColor(idleText)
                btn.typeface = Typeface.DEFAULT
            }
        }
    }

    private fun progressToSpeed(progress: Int): Float {
        val exponent = progress / 20.0 - 1.0
        val rawSpeed = 2.0.pow(exponent).toFloat()
        return ((rawSpeed * 20f).roundToInt() / 20f).coerceIn(MIN_SPEED, MAX_SPEED)
    }

    private fun speedToProgress(speed: Float): Int {
        val normalized = speed.coerceIn(MIN_SPEED, MAX_SPEED).toDouble()
        val exponent = ln(normalized) / LN_2
        return ((exponent + 1.0) * 20.0).roundToInt().coerceIn(0, 100)
    }

    private fun formatSpeedLabel(value: Float): String {
        return if (value % 1f == 0f) {
            String.format("%.0fx", value)
        } else {
            String.format("%.2fx", value)
        }
    }

    companion object {
        private const val MIN_SPEED = 0.5f
        private const val MAX_SPEED = 16.0f
        private val PRESET_SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f, 4.0f, 8.0f, 16.0f)
        private val LN_2 = ln(2.0)
    }
}
