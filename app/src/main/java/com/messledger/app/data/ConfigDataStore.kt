package com.messledger.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.messledger.app.domain.UpdateInfo
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * The mess rules for one specific date. A date with a saved rule ignores the
 * weekday defaults entirely, which is how a special Saturday lunch served on
 * Sunday (or a dinner cancelled for a festival) is recorded.
 *
 * [lunchPortions] is 0 for a closed lunch, 1 for a normal portion and 2 for a
 * feast portion.
 */
@Serializable
data class DayRule(
    val breakfast: Boolean = true,
    val lunchPortions: Int = 1,
    val dinner: Boolean = true
)

/**
 * An inclusive span of days when the mess is closed. Stored as ISO dates so a
 * backup stays human-readable and independent of the device time zone.
 */
@Serializable
data class VacationRange(val start: String, val end: String) {
    val first: LocalDate get() = LocalDate.parse(start)
    val last: LocalDate get() = LocalDate.parse(end)

    fun contains(date: LocalDate): Boolean = !date.isBefore(first) && !date.isAfter(last)

    companion object {
        fun of(start: LocalDate, end: LocalDate): VacationRange = VacationRange(
            start = (if (end.isBefore(start)) end else start).toString(),
            end = (if (end.isBefore(start)) start else end).toString()
        )

        /** Sorts the spans and folds overlapping or touching ones together. */
        fun normalise(ranges: List<VacationRange>): List<VacationRange> {
            val ordered = ranges.map { of(it.first, it.last) }
                .sortedWith(compareBy({ it.first }, { it.last }))
            if (ordered.isEmpty()) return emptyList()

            val merged = mutableListOf<VacationRange>()
            var current = ordered.first()
            for (next in ordered.drop(1)) {
                if (!next.first.isAfter(current.last.plusDays(1))) {
                    current = of(current.first, maxOf(current.last, next.last))
                } else {
                    merged += current
                    current = next
                }
            }
            merged += current
            return merged
        }
    }
}

data class Config(
    val priceBreakfast: Float,
    val priceLunch: Float,
    val priceDinner: Float,
    val taxPercent: Float,
    val allowedMisses: Int,
    /** Overrides keyed by ISO date; dates without an entry use the weekday default. */
    val dayRules: Map<String, DayRule> = emptyMap()
)

/** Update-check preferences. Kept out of [Config] so saving prices cannot reset them. */
data class UpdateSettings(
    val updateChecksEnabled: Boolean = true,
    val lastUpdateCheckAt: Long = 0L,
    val dismissedUpdateVersion: String = ""
)

class ConfigDataStore(private val context: Context) {
    companion object {
        val PRICE_BREAKFAST = floatPreferencesKey("price_breakfast")
        val PRICE_LUNCH = floatPreferencesKey("price_lunch")
        val PRICE_DINNER = floatPreferencesKey("price_dinner")
        val TAX_PERCENT = floatPreferencesKey("tax_percent")
        val ALLOWED_MISSES = intPreferencesKey("allowed_misses")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val THEME_PALETTE = stringPreferencesKey("theme_palette")
        val CUSTOM_BACKGROUND_HEX = stringPreferencesKey("custom_background_hex")
        val CUSTOM_ACCENT_HEX = stringPreferencesKey("custom_accent_hex")
        val DAY_RULES = stringPreferencesKey("day_rules")
        val VACATION_RANGES = stringPreferencesKey("vacation_ranges")
        val UPDATE_CHECKS_ENABLED = booleanPreferencesKey("update_checks_enabled")
        val LAST_UPDATE_CHECK_AT = longPreferencesKey("last_update_check_at")
        val DISMISSED_UPDATE_VERSION = stringPreferencesKey("dismissed_update_version")
        val LAST_NOTIFIED_VERSION = stringPreferencesKey("last_notified_version")
        private val LAST_UPDATE_INFO = stringPreferencesKey("last_update_info")

        private val json = Json { ignoreUnknownKeys = true }

        fun decodeRules(raw: String?): Map<String, DayRule> {
            if (raw.isNullOrBlank()) return emptyMap()
            return runCatching {
                json.decodeFromString<Map<String, DayRule>>(raw)
            }.getOrDefault(emptyMap())
        }

        fun decodeVacations(raw: String?): List<VacationRange> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                VacationRange.normalise(json.decodeFromString<List<VacationRange>>(raw))
            }.getOrDefault(emptyList())
        }

        fun encodeVacations(ranges: List<VacationRange>): String =
            json.encodeToString(VacationRange.normalise(ranges))
    }

    val configFlow: Flow<Config> = context.dataStore.data
        .map { preferences ->
            Config(
                priceBreakfast = preferences[PRICE_BREAKFAST] ?: 27.61f,
                priceLunch = preferences[PRICE_LUNCH] ?: 50.48f,
                priceDinner = preferences[PRICE_DINNER] ?: 50.48f,
                taxPercent = preferences[TAX_PERCENT] ?: 5.0f,
                allowedMisses = preferences[ALLOWED_MISSES] ?: 25,
                dayRules = decodeRules(preferences[DAY_RULES])
            )
        }

    /** Save a rule for one date, or pass null to restore the weekday default. */
    suspend fun setDayRule(date: LocalDate, rule: DayRule?) {
        context.dataStore.edit { preferences ->
            val rules = decodeRules(preferences[DAY_RULES]).toMutableMap()
            if (rule == null) rules.remove(date.toString()) else rules[date.toString()] = rule
            preferences[DAY_RULES] = json.encodeToString(rules)
        }
    }

    /**
     * Restore per-date rules from a backup. Merges with existing overrides so
     * unrelated dates already on this device are not wiped by an import.
     */
    suspend fun importDayRules(rules: Map<String, DayRule>) {
        if (rules.isEmpty()) return
        context.dataStore.edit { preferences ->
            val merged = decodeRules(preferences[DAY_RULES]).toMutableMap()
            merged.putAll(rules)
            preferences[DAY_RULES] = json.encodeToString(merged)
        }
    }

    /** Closed spans, kept out of [Config] so saving prices cannot erase them. */
    val vacationsFlow: Flow<List<VacationRange>> = context.dataStore.data
        .map { preferences -> decodeVacations(preferences[VACATION_RANGES]) }

    suspend fun addVacation(start: LocalDate, end: LocalDate) {
        val added = VacationRange.of(start, end)
        context.dataStore.edit { preferences ->
            preferences[VACATION_RANGES] = encodeVacations(
                decodeVacations(preferences[VACATION_RANGES]) + added
            )
        }
    }

    suspend fun removeVacation(range: VacationRange) {
        context.dataStore.edit { preferences ->
            preferences[VACATION_RANGES] = encodeVacations(
                decodeVacations(preferences[VACATION_RANGES]).filterNot { it == range }
            )
        }
    }

    /** Merge imported spans so a backup never drops leave already on device. */
    suspend fun importVacations(ranges: List<VacationRange>) {
        if (ranges.isEmpty()) return
        context.dataStore.edit { preferences ->
            preferences[VACATION_RANGES] = encodeVacations(
                decodeVacations(preferences[VACATION_RANGES]) + ranges
            )
        }
    }

    suspend fun updateConfig(config: Config) {
        context.dataStore.edit { preferences ->
            preferences[PRICE_BREAKFAST] = config.priceBreakfast
            preferences[PRICE_LUNCH] = config.priceLunch
            preferences[PRICE_DINNER] = config.priceDinner
            preferences[TAX_PERCENT] = config.taxPercent
            preferences[ALLOWED_MISSES] = config.allowedMisses
            // DAY_RULES is intentionally not written here: saving prices must
            // not erase per-date overrides. importDayRules handles those.
        }
    }

    val themeModeFlow: Flow<ThemeMode> = context.dataStore.data
        .map { preferences ->
            val saved = preferences[THEME_MODE]
            ThemeMode.entries.firstOrNull { it.name == saved } ?: ThemeMode.SYSTEM
        }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { preferences ->
            preferences[THEME_MODE] = mode.name
        }
    }

    /** The whole palette, not just light/dark, survives restarts. */
    val paletteFlow: Flow<PaletteSettings> = context.dataStore.data
        .map { preferences ->
            PaletteSettings(
                id = preferences[THEME_PALETTE] ?: PaletteSettings.DEFAULT_ID,
                backgroundHex = preferences[CUSTOM_BACKGROUND_HEX] ?: PaletteSettings().backgroundHex,
                accentHex = preferences[CUSTOM_ACCENT_HEX] ?: PaletteSettings().accentHex
            )
        }

    suspend fun setPalette(id: String) {
        context.dataStore.edit { preferences ->
            preferences[THEME_PALETTE] = id
        }
    }

    suspend fun setCustomColors(backgroundHex: String, accentHex: String) {
        context.dataStore.edit { preferences ->
            preferences[THEME_PALETTE] = PaletteSettings.CUSTOM_ID
            preferences[CUSTOM_BACKGROUND_HEX] = backgroundHex
            preferences[CUSTOM_ACCENT_HEX] = accentHex
        }
    }

    val updateSettingsFlow: Flow<UpdateSettings> = context.dataStore.data
        .map { preferences ->
            UpdateSettings(
                updateChecksEnabled = preferences[UPDATE_CHECKS_ENABLED] ?: true,
                lastUpdateCheckAt = preferences[LAST_UPDATE_CHECK_AT] ?: 0L,
                dismissedUpdateVersion = preferences[DISMISSED_UPDATE_VERSION] ?: ""
            )
        }

    suspend fun setUpdateChecksEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[UPDATE_CHECKS_ENABLED] = enabled
        }
    }

    suspend fun setLastUpdateCheckAt(at: Long) {
        context.dataStore.edit { preferences ->
            preferences[LAST_UPDATE_CHECK_AT] = at
        }
    }

    suspend fun setDismissedUpdateVersion(version: String) {
        context.dataStore.edit { preferences ->
            preferences[DISMISSED_UPDATE_VERSION] = version
        }
    }

    val lastNotifiedVersionFlow: Flow<String> = context.dataStore.data
        .map { preferences -> preferences[LAST_NOTIFIED_VERSION] ?: "" }

    suspend fun setLastNotifiedVersion(version: String) {
        context.dataStore.edit { preferences ->
            preferences[LAST_NOTIFIED_VERSION] = version
        }
    }

    /** Cached so a notification tap can still show the sheet when offline. */
    val lastUpdateInfoFlow: Flow<UpdateInfo?> = context.dataStore.data
        .map { preferences ->
            preferences[LAST_UPDATE_INFO]?.let { raw ->
                runCatching { json.decodeFromString<UpdateInfo>(raw) }.getOrNull()
            }
        }

    suspend fun setLastUpdateInfo(info: UpdateInfo?) {
        context.dataStore.edit { preferences ->
            if (info == null) {
                preferences.remove(LAST_UPDATE_INFO)
            } else {
                preferences[LAST_UPDATE_INFO] = json.encodeToString(info)
            }
        }
    }
}
