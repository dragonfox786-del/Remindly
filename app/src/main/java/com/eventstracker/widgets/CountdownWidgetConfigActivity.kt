package com.eventstracker.widgets

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.lifecycle.lifecycleScope
import com.eventstracker.R
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.ui.theme.RemindlyTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import javax.inject.Inject

/** Lets the user pick which event a countdown widget instance shows (or automatic). */
@AndroidEntryPoint
class CountdownWidgetConfigActivity : ComponentActivity() {

    @Inject lateinit var eventRepository: EventRepository

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private var items by mutableStateOf<List<Pair<Event, LocalDate>>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Required by the platform: back/cancel must not add the widget.
        setResult(Activity.RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        setResult(
            Activity.RESULT_CANCELED,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        )

        lifecycleScope.launch {
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            items = eventRepository.getAllEventsOnce()
                .map { it to EventDateUtils.nextOccurrenceDate(it, today, zone) }
                .filter { !it.second.isBefore(today) }
                .sortedWith(
                    compareBy<Pair<Event, LocalDate>> { it.second }
                        .thenBy { it.first.title.lowercase(Locale.US) }
                )
        }

        setContent {
            RemindlyTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    ConfigContent()
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun ConfigContent() {
        val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        Column(modifier = Modifier.fillMaxSize().padding(top = 24.dp)) {
            Text(
                text = stringResource(R.string.widget_countdown_config_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
            )
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { select(null) }
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.widget_countdown_config_auto),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.widget_countdown_config_auto_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HorizontalDivider()
                }
                if (items.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.widget_countdown_config_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
                items(items, key = { it.first.id }) { (event, date) ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { select(event.id) }
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = "${event.effectiveIcon()}  ${event.displayTitle()}",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1
                        )
                        Text(
                            text = date.format(dateFormat),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HorizontalDivider()
                }
            }
        }
    }

    private fun select(eventId: Long?) {
        val appContext = applicationContext
        val widgetId = appWidgetId
        lifecycleScope.launch {
            try {
                val glanceId = GlanceAppWidgetManager(appContext).getGlanceIdBy(widgetId)
                updateAppWidgetState(appContext, glanceId) { prefs ->
                    if (eventId == null) {
                        prefs.remove(CountdownWidget.KEY_EVENT_ID)
                    } else {
                        prefs[CountdownWidget.KEY_EVENT_ID] = eventId
                    }
                }
                CountdownWidget().update(appContext, glanceId)
            } catch (_: Exception) {
                // Fall through: widget still gets added with the automatic default.
            }
            setResult(
                Activity.RESULT_OK,
                Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            )
            finish()
        }
    }
}
