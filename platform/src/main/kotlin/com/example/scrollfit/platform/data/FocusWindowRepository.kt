package com.example.scrollfit.platform.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.scrollfit.core.usage.FocusWindow
import java.time.DayOfWeek
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.focusWindowStore by preferencesDataStore(name = "focus-windows")

class FocusWindowReadException(cause: Throwable) : Exception("Unable to read focus windows", cause)
class FocusWindowWriteException(cause: Throwable) : Exception("Unable to save focus windows", cause)

/** A single versioned value makes each update atomic and preserves unrelated target windows. */
class FocusWindowRepository(private val store: DataStore<Preferences>) {
    val values: Flow<Map<String, FocusWindow>> = store.data.map { preferences ->
        try {
            preferences[key]?.let(FocusWindowCodec::decode) ?: emptyMap()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            throw FocusWindowReadException(failure)
        }
    }.catch { failure ->
        if (failure is CancellationException || failure is FocusWindowReadException) throw failure
        throw FocusWindowReadException(failure)
    }

    suspend fun set(packageName: String, window: FocusWindow?) {
        require(packageName.isNotBlank())
        try {
            store.edit { preferences ->
                val current = preferences[key]?.let(FocusWindowCodec::decode) ?: emptyMap()
                val updated = if (window == null) current - packageName else current + (packageName to window)
                preferences[key] = FocusWindowCodec.encode(updated)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            throw FocusWindowWriteException(failure)
        }
    }

    companion object {
        private val key = stringPreferencesKey("windows")
        fun open(context: Context) = FocusWindowRepository(context.applicationContext.focusWindowStore)
    }
}

internal object FocusWindowCodec {
    fun encode(windows: Map<String, FocusWindow>): String {
        val entries = JSONArray()
        windows.toSortedMap().forEach { (name, window) ->
            require(name.isNotBlank())
            entries.put(JSONObject().put("package", name)
                .put("days", JSONArray(window.startDays.map { it.value }.sorted()))
                .put("start", window.startMinute).put("end", window.endMinute))
        }
        return JSONObject().put("version", 1).put("windows", entries).toString()
    }

    fun decode(encoded: String): Map<String, FocusWindow> {
        val root = JSONObject(encoded)
        require(root.getInt("version") == 1)
        val entries = root.getJSONArray("windows")
        val result = mutableMapOf<String, FocusWindow>()
        for (index in 0 until entries.length()) {
            val entry = entries.getJSONObject(index)
            val name = entry.getString("package")
            require(name.isNotBlank() && name !in result)
            val days = entry.getJSONArray("days")
            val startDays = (0 until days.length()).map { DayOfWeek.of(days.getInt(it)) }.toSet()
            require(startDays.size == days.length())
            result[name] = FocusWindow(startDays, entry.getInt("start"), entry.getInt("end"))
        }
        return result.toMap()
    }
}
