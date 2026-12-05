package com.example.memeplayer.player

import android.view.LayoutInflater
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.example.memeplayer.R
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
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
    private var presetChipGroup: ChipGroup? = null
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
        presetChipGroup = view.findViewById(R.id.chip_group_speed_presets)
        preservePitchSwitch = view.findViewById(R.id.switch_preserve_pitch)

        val slowerButton = view.findViewById<MaterialButton>(R.id.button_speed_sheet_slower)
        val resetButton = view.findViewById<MaterialButton>(R.id.button_speed_sheet_reset)
        val fasterButton = view.findViewById<MaterialButton>(R.id.button_speed_sheet_faster)

        populatePresetChips()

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

    private fun populatePresetChips() {
        val chipGroup = presetChipGroup ?: return
        chipGroup.removeAllViews()
        PRESET_SPEEDS.forEach { preset ->
            val chip = Chip(activity).apply {
                text = formatSpeedLabel(preset)
                isCheckable = true
                isClickable = true
                tag = preset
                setOnClickListener {
                    onUserInteraction()
                    applySpeed(preset)
                }
            }
            chipGroup.addView(chip)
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
        val chipGroup = presetChipGroup ?: return
        for (index in 0 until chipGroup.childCount) {
            val chip = chipGroup.getChildAt(index) as? Chip ?: continue
            val preset = chip.tag as? Float ?: continue
            chip.isChecked = abs(preset - currentSpeed) < 0.001f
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
