package com.example.memeplayer.library

import android.view.LayoutInflater
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import com.example.memeplayer.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.textfield.TextInputEditText

object LibraryTagDialogHelper {
    fun showEditTagsDialog(
        fragment: Fragment,
        initialTags: List<String>,
        suggestedTags: List<String>,
        onSave: (List<String>) -> Unit
    ) {
        val dialogView = LayoutInflater.from(fragment.requireContext())
            .inflate(R.layout.dialog_library_tag_editor, null)
        val selectedChipGroup = dialogView.findViewById<ChipGroup>(R.id.chip_group_selected_tags)
        val suggestionChipGroup = dialogView.findViewById<ChipGroup>(R.id.chip_group_suggested_tags)
        val input = dialogView.findViewById<TextInputEditText>(R.id.edit_library_tag_input)
        val addButton = dialogView.findViewById<MaterialButton>(R.id.btn_add_library_tag)
        val suggestionsLabel = dialogView.findViewById<View>(R.id.text_library_tag_suggestions_label)
        val selectedTags = linkedSetOf<String>()
        val refreshSuggestions = {
            renderSuggestionChips(
                fragment = fragment,
                suggestionChipGroup = suggestionChipGroup,
                suggestionsLabel = suggestionsLabel,
                suggestedTags = suggestedTags,
                selectedTags = selectedTags,
                selectedChipGroup = selectedChipGroup
            )
        }

        initialTags.forEach { tag ->
            addSelectedTagChip(
                fragment = fragment,
                selectedChipGroup = selectedChipGroup,
                selectedTags = selectedTags,
                normalizedTag = normalizeTag(tag),
                onTagsChanged = refreshSuggestions
            )
        }
        refreshSuggestions()

        val addTypedTag = {
            val added = addSelectedTagChip(
                fragment = fragment,
                selectedChipGroup = selectedChipGroup,
                selectedTags = selectedTags,
                normalizedTag = normalizeTag(input.text?.toString().orEmpty()),
                onTagsChanged = refreshSuggestions
            )
            if (added) {
                input.setText("")
                refreshSuggestions()
            }
        }

        addButton.setOnClickListener { addTypedTag() }
        input.doAfterTextChanged {
            addButton.isEnabled = normalizeTag(it?.toString().orEmpty()).isNotBlank()
        }
        addButton.isEnabled = false

        AlertDialog.Builder(fragment.requireContext())
            .setTitle(R.string.library_edit_tags)
            .setView(dialogView)
            .setPositiveButton(R.string.library_save_tags) { _, _ ->
                addTypedTag()
                onSave(selectedTags.toList())
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun renderSuggestionChips(
        fragment: Fragment,
        suggestionChipGroup: ChipGroup,
        suggestionsLabel: View,
        suggestedTags: List<String>,
        selectedTags: MutableSet<String>,
        selectedChipGroup: ChipGroup
    ) {
        suggestionChipGroup.removeAllViews()
        val remainingSuggestions = suggestedTags
            .map(::normalizeTag)
            .filter { it.isNotBlank() && selectedTags.contains(it).not() }
            .distinct()

        suggestionsLabel.visibility = if (remainingSuggestions.isEmpty()) View.GONE else View.VISIBLE
        suggestionChipGroup.visibility = if (remainingSuggestions.isEmpty()) View.GONE else View.VISIBLE

        remainingSuggestions.forEach { tag ->
            val chip = Chip(fragment.requireContext()).apply {
                text = tag
                isClickable = true
                isCheckable = false
                setOnClickListener {
                    if (addSelectedTagChip(
                            fragment = fragment,
                            selectedChipGroup = selectedChipGroup,
                            selectedTags = selectedTags,
                            normalizedTag = tag,
                            onTagsChanged = {
                                renderSuggestionChips(
                                    fragment = fragment,
                                    suggestionChipGroup = suggestionChipGroup,
                                    suggestionsLabel = suggestionsLabel,
                                    suggestedTags = suggestedTags,
                                    selectedTags = selectedTags,
                                    selectedChipGroup = selectedChipGroup
                                )
                            }
                        )
                    ) {
                        renderSuggestionChips(
                            fragment = fragment,
                            suggestionChipGroup = suggestionChipGroup,
                            suggestionsLabel = suggestionsLabel,
                            suggestedTags = suggestedTags,
                            selectedTags = selectedTags,
                            selectedChipGroup = selectedChipGroup
                        )
                    }
                }
            }
            suggestionChipGroup.addView(chip)
        }
    }

    private fun addSelectedTagChip(
        fragment: Fragment,
        selectedChipGroup: ChipGroup,
        selectedTags: MutableSet<String>,
        normalizedTag: String,
        onTagsChanged: () -> Unit
    ): Boolean {
        if (normalizedTag.isBlank() || selectedTags.add(normalizedTag).not()) {
            return false
        }

        val chip = Chip(fragment.requireContext()).apply {
            text = normalizedTag
            isCloseIconVisible = true
            isCheckable = false
            setOnCloseIconClickListener {
                selectedTags.remove(normalizedTag)
                selectedChipGroup.removeView(this)
                onTagsChanged()
            }
        }
        selectedChipGroup.addView(chip)
        return true
    }

    private fun normalizeTag(rawValue: String): String {
        val trimmed = rawValue.trim().trimStart('#')
        return if (trimmed.isBlank()) "" else "#$trimmed"
    }
}
