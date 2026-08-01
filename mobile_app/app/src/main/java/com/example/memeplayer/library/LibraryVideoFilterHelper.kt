package com.example.memeplayer.library

import androidx.fragment.app.Fragment
import com.example.memeplayer.R
import com.example.memeplayer.models.Video
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup

/**
 * Shared Library video filter modes for tag and date-added filtering.
 */
enum class LibraryVideoTimeFilter {
    ALL,
    LAST_7_DAYS,
    LAST_30_DAYS,
    LAST_365_DAYS
}

/**
 * Provides reusable filter and chip-render helpers for the Library video section.
 */
object LibraryVideoFilterHelper {
    /**
     * Filters Library videos by search text, selected tag, and date-added range.
     *
     * @param videos Full scanned Library video list.
     * @param searchQuery Current free-text search input.
     * @param selectedTag Current selected tag or null for all tags.
     * @param selectedTagVideoUris Set of tagged video URIs that match the selected tag.
     * @param selectedTimeFilter Current date-added filter selection.
     * @param nowMs Current wall-clock time used to evaluate time windows.
     * @return Filtered videos that should stay visible in the Library grid.
     */
    fun filterVideos(
        videos: List<Video>,
        searchQuery: String,
        selectedTag: String?,
        selectedTagVideoUris: Set<String>,
        selectedTimeFilter: LibraryVideoTimeFilter,
        nowMs: Long = System.currentTimeMillis()
    ): List<Video> {
        return videos.filter { video ->
            matchesSearch(video, searchQuery) &&
                matchesTag(video, selectedTag, selectedTagVideoUris) &&
                matchesTimeFilter(video, selectedTimeFilter, nowMs)
        }
    }

    /**
     * Renders the selectable tag chips for the Library filter bar.
     *
     * @param fragment Host fragment used for resources and context.
     * @param chipGroup Target chip group for rendering.
     * @param selectedTag Current selected tag or null for the "all" state.
     * @param availableTags Distinct tag values available in storage.
     * @param onTagSelected Callback fired when the user picks a different tag.
     */
    fun renderTagChips(
        fragment: Fragment,
        chipGroup: ChipGroup,
        selectedTag: String?,
        availableTags: List<String>,
        onTagSelected: (String?) -> Unit
    ) {
        chipGroup.removeAllViews()
        chipGroup.addView(
            createChip(
                fragment = fragment,
                label = fragment.getString(R.string.library_all_tags),
                selected = selectedTag == null
            ) { onTagSelected(null) }
        )
        availableTags.forEach { tag ->
            chipGroup.addView(
                createChip(
                    fragment = fragment,
                    label = tag,
                    selected = selectedTag == tag
                ) { onTagSelected(tag) }
            )
        }
    }

    /**
     * Renders the selectable date-added chips for the Library filter bar.
     *
     * @param fragment Host fragment used for resources and context.
     * @param chipGroup Target chip group for rendering.
     * @param selectedTimeFilter Current date-added selection.
     * @param onFilterSelected Callback fired when the user picks a different time filter.
     */
    fun renderTimeFilterChips(
        fragment: Fragment,
        chipGroup: ChipGroup,
        selectedTimeFilter: LibraryVideoTimeFilter,
        onFilterSelected: (LibraryVideoTimeFilter) -> Unit
    ) {
        chipGroup.removeAllViews()
        val chipConfigs = listOf(
            LibraryVideoTimeFilter.ALL to R.string.library_time_filter_all,
            LibraryVideoTimeFilter.LAST_7_DAYS to R.string.library_time_filter_7_days,
            LibraryVideoTimeFilter.LAST_30_DAYS to R.string.library_time_filter_30_days,
            LibraryVideoTimeFilter.LAST_365_DAYS to R.string.library_time_filter_365_days
        )
        chipConfigs.forEach { (value, labelRes) ->
            chipGroup.addView(
                createChip(
                    fragment = fragment,
                    label = fragment.getString(labelRes),
                    selected = selectedTimeFilter == value
                ) { onFilterSelected(value) }
            )
        }
    }

    private fun createChip(
        fragment: Fragment,
        label: String,
        selected: Boolean,
        onClick: () -> Unit
    ): Chip {
        return Chip(fragment.requireContext()).apply {
            text = label
            isCheckable = true
            isChecked = selected
            setOnClickListener {
                if (isChecked.not()) {
                    isChecked = true
                }
                onClick()
            }
        }
    }

    private fun matchesSearch(video: Video, searchQuery: String): Boolean {
        return searchQuery.isBlank() || video.name.contains(searchQuery, ignoreCase = true)
    }

    private fun matchesTag(video: Video, selectedTag: String?, selectedTagVideoUris: Set<String>): Boolean {
        return selectedTag.isNullOrBlank() || selectedTagVideoUris.contains(video.uri.toString())
    }

    private fun matchesTimeFilter(
        video: Video,
        selectedTimeFilter: LibraryVideoTimeFilter,
        nowMs: Long
    ): Boolean {
        if (selectedTimeFilter == LibraryVideoTimeFilter.ALL) {
            return true
        }
        val thresholdMs = when (selectedTimeFilter) {
            LibraryVideoTimeFilter.ALL -> Long.MIN_VALUE
            LibraryVideoTimeFilter.LAST_7_DAYS -> nowMs - DAYS_7_MS
            LibraryVideoTimeFilter.LAST_30_DAYS -> nowMs - DAYS_30_MS
            LibraryVideoTimeFilter.LAST_365_DAYS -> nowMs - DAYS_365_MS
        }
        return video.dateAddedMs >= thresholdMs
    }

    private const val DAY_MS = 24L * 60L * 60L * 1000L
    private const val DAYS_7_MS = 7L * DAY_MS
    private const val DAYS_30_MS = 30L * DAY_MS
    private const val DAYS_365_MS = 365L * DAY_MS
}
