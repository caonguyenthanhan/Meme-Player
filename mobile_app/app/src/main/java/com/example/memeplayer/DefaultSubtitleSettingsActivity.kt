package com.example.memeplayer

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class DefaultSubtitleSettingsActivity : AppCompatActivity() {

    private lateinit var prefsService: DefaultSubtitlePreferencesService

    // Default settings synced directly with DefaultSubtitlePreferencesService ("default_subtitle_prefs")
    private var defaultTextSize: Float = 18f
    private var defaultTextColor: Int = Color.WHITE
    private var defaultBackgroundColor: Int = Color.BLACK
    private var defaultBackgroundOpacity: Float = 0.7f
    private var defaultFontFamily: String = "default"
    private var defaultEnabled: Boolean = true
    private var defaultStrokeColor: Int = Color.BLACK
    private var defaultStrokeWidth: Float = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_default_subtitle_settings)

        prefsService = DefaultSubtitlePreferencesService(this)

        loadDefaultSettings()
        setupUI()
    }

    private fun loadDefaultSettings() {
        val current = prefsService.getDefaultSettings()
        defaultTextSize = current.fontSize
        defaultTextColor = current.textColor
        defaultBackgroundColor = current.backgroundColor
        defaultBackgroundOpacity = current.backgroundOpacity
        defaultFontFamily = current.fontFamily
        defaultEnabled = current.enabled
        defaultStrokeColor = current.strokeColor
        defaultStrokeWidth = current.strokeWidth
    }
    
    private fun setupUI() {
        val seekTextSize = findViewById<SeekBar>(R.id.seekbar_default_font_size)
        val txtTextSizeValue = findViewById<TextView>(R.id.txt_default_font_size)
        val seekBackgroundOpacity = findViewById<SeekBar>(R.id.seekbar_default_bg_opacity)
        val txtOpacityValue = findViewById<TextView>(R.id.txt_default_bg_opacity)
        val spinnerFontFamily = findViewById<Spinner>(R.id.spinner_default_font_family)
        val txtPreview = findViewById<TextView>(R.id.txt_default_preview)
        val switchEnabled = findViewById<Switch>(R.id.switch_default_enabled)
        
        // Color buttons
        val btnColorWhite = findViewById<Button>(R.id.btn_default_color_white)
        val btnColorYellow = findViewById<Button>(R.id.btn_default_color_yellow)
        val btnColorRed = findViewById<Button>(R.id.btn_default_color_red)
        val btnColorGreen = findViewById<Button>(R.id.btn_default_color_green)
        val btnColorBlue = findViewById<Button>(R.id.btn_default_color_blue)
        val btnColorPicker = findViewById<Button>(R.id.btn_default_color_picker)
        
        // Background color buttons
        val btnBgTransparent = findViewById<Button>(R.id.btn_default_bg_transparent)
        val btnBgBlack = findViewById<Button>(R.id.btn_default_bg_black)
        val btnBgGray = findViewById<Button>(R.id.btn_default_bg_gray)
        val btnBgWhite = findViewById<Button>(R.id.btn_default_bg_white)
        val btnBgColorPicker = findViewById<Button>(R.id.btn_default_bg_color_picker)
        
        val btnSave = findViewById<Button>(R.id.btn_save_default_settings)
        val btnReset = findViewById<Button>(R.id.btn_reset_default_settings)
        
        // Update preview function
        fun updatePreview() {
            txtPreview.textSize = defaultTextSize
            txtPreview.setTextColor(defaultTextColor)
            txtPreview.setBackgroundColor(Color.argb(
                (defaultBackgroundOpacity * 255).toInt(),
                Color.red(defaultBackgroundColor),
                Color.green(defaultBackgroundColor),
                Color.blue(defaultBackgroundColor)
            ))
            
            val typeface = when (defaultFontFamily) {
                "serif" -> Typeface.SERIF
                "sans-serif" -> Typeface.SANS_SERIF
                "monospace" -> Typeface.MONOSPACE
                else -> Typeface.DEFAULT
            }
            txtPreview.typeface = typeface
        }
        
        // Set initial values
        seekTextSize.max = 40
        seekTextSize.progress = (defaultTextSize - 10f).toInt()
        txtTextSizeValue.text = "${defaultTextSize.toInt()}sp"
        
        seekBackgroundOpacity.max = 100
        seekBackgroundOpacity.progress = (defaultBackgroundOpacity * 100).toInt()
        txtOpacityValue.text = "${(defaultBackgroundOpacity * 100).toInt()}%"
        
        switchEnabled.isChecked = defaultEnabled
        
        // Setup font family spinner
        val fontFamilies = arrayOf("Default", "Serif", "Sans Serif", "Monospace")
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, fontFamilies)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerFontFamily.adapter = adapter
        
        val initialFontIndex = when (defaultFontFamily.trim().lowercase().replace('-', '_')) {
            "serif" -> 1
            "sans_serif" -> 2
            "monospace" -> 3
            else -> 0
        }
        spinnerFontFamily.setSelection(initialFontIndex)
        
        txtPreview.text = "Đây là phụ đề mặc định"
        updatePreview()
        
        // Setup listeners
        seekTextSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                defaultTextSize = 10f + progress
                txtTextSizeValue.text = "${defaultTextSize.toInt()}sp"
                updatePreview()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        
        seekBackgroundOpacity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                defaultBackgroundOpacity = progress / 100f
                txtOpacityValue.text = "${progress}%"
                updatePreview()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        
        spinnerFontFamily.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                defaultFontFamily = when (position) {
                    1 -> "serif"
                    2 -> "sans-serif"
                    3 -> "monospace"
                    else -> "default"
                }
                updatePreview()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        
        switchEnabled.setOnCheckedChangeListener { _, isChecked ->
            defaultEnabled = isChecked
        }
        
        // Color button listeners
        btnColorWhite.setOnClickListener {
            defaultTextColor = Color.WHITE
            updatePreview()
        }
        btnColorYellow.setOnClickListener {
            defaultTextColor = Color.YELLOW
            updatePreview()
        }
        btnColorRed.setOnClickListener {
            defaultTextColor = Color.RED
            updatePreview()
        }
        btnColorGreen.setOnClickListener {
            defaultTextColor = Color.GREEN
            updatePreview()
        }
        btnColorBlue.setOnClickListener {
            defaultTextColor = Color.BLUE
            updatePreview()
        }
        
        // Background color button listeners
        btnBgTransparent.setOnClickListener {
            defaultBackgroundColor = Color.TRANSPARENT
            updatePreview()
        }
        btnBgBlack.setOnClickListener {
            defaultBackgroundColor = Color.BLACK
            updatePreview()
        }
        btnBgGray.setOnClickListener {
            defaultBackgroundColor = Color.GRAY
            updatePreview()
        }
        btnBgWhite.setOnClickListener {
            defaultBackgroundColor = Color.WHITE
            updatePreview()
        }
        
        // Color picker buttons
        btnColorPicker.setOnClickListener {
            showColorPicker("Chọn màu chữ mặc định") { color ->
                defaultTextColor = color
                updatePreview()
            }
        }
        
        btnBgColorPicker.setOnClickListener {
            showColorPicker("Chọn màu nền mặc định") { color ->
                defaultBackgroundColor = color
                updatePreview()
            }
        }
        
        // Save button
        btnSave.setOnClickListener {
            saveDefaultSettings()
            Toast.makeText(this, "Đã lưu cài đặt mặc định", Toast.LENGTH_SHORT).show()
            finish()
        }
        
        // Reset button
        btnReset.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Đặt lại cài đặt")
                .setMessage("Bạn có chắc muốn đặt lại về cài đặt mặc định?")
                .setPositiveButton("Đặt lại") { _, _ ->
                    resetToDefaults()
                    setupUI() // Refresh UI
                    Toast.makeText(this, "Đã đặt lại cài đặt mặc định", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Hủy", null)
                .show()
        }
    }
    
    private fun saveDefaultSettings() {
        prefsService.saveDefaultSettings(
            DefaultSubtitlePreferencesService.DefaultSubtitleSettings(
                enabled = defaultEnabled,
                fontSize = defaultTextSize,
                textColor = defaultTextColor,
                backgroundColor = defaultBackgroundColor,
                backgroundOpacity = defaultBackgroundOpacity,
                fontFamily = defaultFontFamily,
                strokeColor = defaultStrokeColor,
                strokeWidth = defaultStrokeWidth
            )
        )
    }

    private fun resetToDefaults() {
        prefsService.resetToDefaults()
        loadDefaultSettings()
    }

    private fun showColorPicker(title: String, onColorSelected: (Int) -> Unit) {
        val colors = arrayOf(
            Color.WHITE, Color.YELLOW, Color.RED, Color.GREEN, Color.BLUE,
            Color.CYAN, Color.MAGENTA, Color.BLACK, Color.GRAY, Color.LTGRAY
        )

        val colorNames = arrayOf(
            "Trắng", "Vàng", "Đỏ", "Xanh lá", "Xanh dương",
            "Xanh lơ", "Tím", "Đen", "Xám", "Xám nhạt"
        )

        com.google.android.material.dialog.MaterialAlertDialogBuilder(this, R.style.ThemeOverlay_MemePlayer_DarkAlertDialog)
            .setTitle(title)
            .setItems(colorNames) { _, which ->
                onColorSelected(colors[which])
            }
            .show()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    companion object {
        fun getDefaultSettings(context: Context): SubtitleSettings {
            val saved = DefaultSubtitlePreferencesService(context).getDefaultSettings()
            return SubtitleSettings(
                subtitlePath = null,
                fontSize = saved.fontSize,
                textColor = saved.textColor,
                backgroundColor = saved.backgroundColor,
                fontStyle = saved.fontFamily,
                opacity = saved.backgroundOpacity,
                isEnabled = saved.enabled,
                strokeColor = saved.strokeColor,
                strokeWidth = saved.strokeWidth
            )
        }
    }
}