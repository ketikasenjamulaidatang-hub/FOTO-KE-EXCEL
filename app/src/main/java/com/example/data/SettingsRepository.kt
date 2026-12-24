package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppSettings
import com.example.model.AssetProfile
import com.example.model.ColumnRule
import com.example.model.FitMode
import com.example.model.ThemeAccent
import com.example.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "foto_tiang_prefs")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val ASSET_PROFILE = stringPreferencesKey("asset_profile")
        val DEFAULT_SHEET = stringPreferencesKey("default_sheet_name")
        val START_ROW = intPreferencesKey("start_row")
        val FIT_MODE = stringPreferencesKey("fit_mode")
        val JPEG_QUALITY = intPreferencesKey("jpeg_quality")
        val MAX_PHOTO_KB = intPreferencesKey("max_photo_kb")
        val DPI_SCALE = doublePreferencesKey("dpi_scale")
        val FALLBACK_ROW_HEIGHT = doublePreferencesKey("fallback_row_height_pt")
        val FALLBACK_COL_WIDTH = doublePreferencesKey("fallback_col_width_chars")
        val AUTO_ROTATE_EXIF = booleanPreferencesKey("auto_rotate_exif")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val THEME_ACCENT = stringPreferencesKey("theme_accent")
        val COLUMN_RULES_JSON = stringPreferencesKey("column_rules_json")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val assetProfile = prefs[Keys.ASSET_PROFILE]?.let { raw ->
            runCatching { AssetProfile.valueOf(raw) }.getOrNull()
        } ?: AssetProfile.TIANG_6M
        val fitMode = prefs[Keys.FIT_MODE]?.let { raw ->
            runCatching { FitMode.valueOf(raw) }.getOrNull()
        } ?: FitMode.FIT
        val themeMode = prefs[Keys.THEME_MODE]?.let { raw ->
            runCatching { ThemeMode.valueOf(raw) }.getOrNull()
        } ?: ThemeMode.SYSTEM
        val themeAccent = prefs[Keys.THEME_ACCENT]?.let { raw ->
            runCatching { ThemeAccent.valueOf(raw) }.getOrNull()
        } ?: ThemeAccent.OCEAN

        AppSettings(
            assetProfile = assetProfile,
            defaultSheetName = prefs[Keys.DEFAULT_SHEET] ?: assetProfile.defaultSheet,
            startRow = (prefs[Keys.START_ROW] ?: 10).coerceIn(1, 5000),
            fitMode = fitMode,
            jpegQuality = (prefs[Keys.JPEG_QUALITY] ?: 72).coerceIn(40, 95),
            maxPhotoKb = (prefs[Keys.MAX_PHOTO_KB] ?: 90).coerceIn(15, 1024),
            dpiScale = (prefs[Keys.DPI_SCALE] ?: 1.0).coerceIn(0.5, 2.0),
            fallbackRowHeightPt = (prefs[Keys.FALLBACK_ROW_HEIGHT] ?: 120.0).coerceIn(30.0, 400.0),
            fallbackColWidthChars = (prefs[Keys.FALLBACK_COL_WIDTH] ?: 28.0).coerceIn(8.0, 80.0),
            autoRotateExif = prefs[Keys.AUTO_ROTATE_EXIF] ?: true,
            themeMode = themeMode,
            themeAccent = themeAccent,
            columnRules = prefs[Keys.COLUMN_RULES_JSON]?.let(::decodeRules) ?: assetProfile.toColumnRules(),
        )
    }

    suspend fun saveSettings(settings: AppSettings) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.ASSET_PROFILE] = settings.assetProfile.name
            prefs[Keys.DEFAULT_SHEET] = settings.defaultSheetName.trim().ifBlank { settings.assetProfile.defaultSheet }
            prefs[Keys.START_ROW] = settings.startRow.coerceIn(1, 5000)
            prefs[Keys.FIT_MODE] = settings.fitMode.name
            prefs[Keys.JPEG_QUALITY] = settings.jpegQuality.coerceIn(40, 95)
            prefs[Keys.MAX_PHOTO_KB] = settings.maxPhotoKb.coerceIn(15, 1024)
            prefs[Keys.DPI_SCALE] = settings.dpiScale.coerceIn(0.5, 2.0)
            prefs[Keys.FALLBACK_ROW_HEIGHT] = settings.fallbackRowHeightPt.coerceIn(30.0, 400.0)
            prefs[Keys.FALLBACK_COL_WIDTH] = settings.fallbackColWidthChars.coerceIn(8.0, 80.0)
            prefs[Keys.AUTO_ROTATE_EXIF] = settings.autoRotateExif
            prefs[Keys.THEME_MODE] = settings.themeMode.name
            prefs[Keys.THEME_ACCENT] = settings.themeAccent.name
            prefs[Keys.COLUMN_RULES_JSON] = encodeRules(settings.columnRules)
        }
    }

    suspend fun resetDefaults() {
        saveSettings(AppSettings())
    }

    private fun encodeRules(rules: List<ColumnRule>): String {
        val arr = JSONArray()
        rules.forEach { rule ->
            val obj = JSONObject()
            obj.put("col", rule.columnLetter.uppercase())
            obj.put("title", rule.title)
            obj.put("cat", rule.resolvedCategory)
            val kwArr = JSONArray()
            rule.keywords.forEach { kwArr.put(it) }
            obj.put("keywords", kwArr)
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun decodeRules(raw: String): List<ColumnRule> {
        return try {
            val arr = JSONArray(raw)
            val list = ArrayList<ColumnRule>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val col = obj.optString("col").trim().uppercase()
                val title = obj.optString("title").trim()
                val cat = obj.optString("cat").trim()
                val kwArr = obj.optJSONArray("keywords") ?: JSONArray()
                val kws = ArrayList<String>()
                for (j in 0 until kwArr.length()) {
                    val kw = kwArr.optString(j).trim()
                    if (kw.isNotEmpty()) kws.add(kw)
                }
                if (PoleLogic.isValidColumnLetter(col) && kws.isNotEmpty()) {
                    list.add(ColumnRule(col, title.ifBlank { "Kolom $col" }, kws, cat))
                }
            }
            if (list.isEmpty()) ColumnRule.DEFAULT_RULES else list
        } catch (_: Exception) {
            ColumnRule.DEFAULT_RULES
        }
    }
}
