package com.example.scrollfit.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.scrollfit.R
import com.example.scrollfit.ScrollFitApplication
import com.example.scrollfit.core.usage.FocusWindow
import com.example.scrollfit.monitoring.MonitorRuntime
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
internal fun FocusScheduleSettings(targets: List<Pair<String, String>>) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val repo = (context.applicationContext as ScrollFitApplication).persistence.focusWindows
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf(targets.firstOrNull()?.first.orEmpty()) }
    var windows by remember { mutableStateOf<Map<String, FocusWindow>?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var days by remember { mutableStateOf(emptySet<DayOfWeek>()) }
    var start by remember { mutableStateOf("09:00") }
    var end by remember { mutableStateOf("17:00") }
    var invalid by remember { mutableStateOf(false) }

    LaunchedEffect(repo, retry) {
        try {
            windows = repo.values.first()
            error = false
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { windows = null; error = true }
    }
    LaunchedEffect(target, windows) {
        val window = windows?.get(target)
        days = window?.startDays ?: emptySet()
        start = window?.startMinute?.let(::focusTime) ?: "09:00"
        end = window?.endMinute?.let(::focusTime) ?: "17:00"
        invalid = false
    }
    Text(stringResource(R.string.focus_title), style = MaterialTheme.typography.titleMedium)
    if (error) {
        Text(stringResource(R.string.focus_error), color = MaterialTheme.colorScheme.error)
        TextButton(onClick = { retry++ }) { Text(stringResource(R.string.focus_retry)) }
    }
    if (targets.isEmpty() || windows == null) return
    Box {
        OutlinedButton(onClick = { menu = true }, enabled = !busy) {
            Text(targets.firstOrNull { it.first == target }?.second ?: stringResource(R.string.focus_target))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            targets.forEach { (name, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = {
                    target = name; menu = false; saved = false
                })
            }
        }
    }
    DayOfWeek.entries.forEach { day ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Checkbox(checked = day in days, enabled = !busy, onCheckedChange = {
                days = if (it) days + day else days - day; saved = false
            })
            Text(day.getDisplayName(TextStyle.FULL, locale))
        }
    }
    OutlinedTextField(start, { start = it; saved = false }, label = { Text(stringResource(R.string.focus_start)) },
        singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(end, { end = it; saved = false }, label = { Text(stringResource(R.string.focus_end)) },
        singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth())
    fun save(window: FocusWindow?) {
        busy = true
        scope.launch {
            try {
                repo.set(target, window)
                windows = repo.values.first()
                MonitorRuntime.configurationChanged()
                error = false; saved = true
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { error = true }
            finally { busy = false }
        }
    }
    if (invalid) Text(stringResource(R.string.focus_invalid), color = MaterialTheme.colorScheme.error)
    if (saved) Text(stringResource(R.string.focus_saved))
    Button(enabled = !busy, onClick = {
        val first = parseFocusTime(start)
        val last = parseFocusTime(end)
        if (days.isEmpty() || first == null || last == null || first == last) invalid = true
        else { invalid = false; save(FocusWindow(days, first, last)) }
    }) { Text(stringResource(R.string.focus_save)) }
    OutlinedButton(enabled = !busy && target in windows.orEmpty(), onClick = { save(null) }) {
        Text(stringResource(R.string.focus_disable))
    }
}

private fun focusTime(minute: Int) = "%02d:%02d".format(Locale.ROOT, minute / 60, minute % 60)

private fun parseFocusTime(value: String): Int? {
    if (!value.matches(Regex("[0-9]{2}:[0-9]{2}"))) return null
    val hour = value.substring(0, 2).toInt()
    val minute = value.substring(3, 5).toInt()
    return if (hour in 0..23 && minute in 0..59) hour * 60 + minute else null
}
