package com.eventstracker.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.color.ColorProvider
import com.eventstracker.MainActivity

class EventWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            EventWidgetContent()
        }
    }

    @Composable
    private fun EventWidgetContent() {
        val widgetBackground = ColorProvider(
            day = Color(0xFF6750A4),
            night = Color(0xFF6750A4)
        )
        val whiteColor = ColorProvider(
            day = Color.White,
            night = Color.White
        )

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(widgetBackground)
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "🎉",
                style = TextStyle(fontSize = 32.sp)
            )
            Text(
                text = "Remindly",
                style = TextStyle(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = whiteColor
                )
            )
            Text(
                text = "Tap to open",
                style = TextStyle(fontSize = 12.sp, color = whiteColor)
            )
        }
    }
}

class EventWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = EventWidget()
}