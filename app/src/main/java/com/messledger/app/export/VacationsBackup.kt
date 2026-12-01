package com.messledger.app.export

import com.messledger.app.data.VacationRange
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Leave spans travel with the CSV export as one tagged line after the meal
 * rows, mirroring the custom day-rules tag. Older versions ignore the line.
 */
internal object VacationsBackup {
    const val PREFIX = "#FoodJournalVacations:"

    private val json = Json { ignoreUnknownKeys = true }

    fun lineFor(ranges: List<VacationRange>): String? =
        if (ranges.isEmpty()) null else PREFIX + json.encodeToString(
            VacationRange.normalise(ranges)
        )

    /** Null when absent or corrupt; a bad tag never fails an import. */
    fun fromLine(line: String): List<VacationRange>? {
        if (!line.startsWith(PREFIX)) return null
        return runCatching {
            VacationRange.normalise(json.decodeFromString<List<VacationRange>>(line.removePrefix(PREFIX)))
        }.getOrNull()
    }
}
