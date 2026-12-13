package dev.shinyaigeek.openui.glance.sample

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Only a launcher for the demo: pin the widget, then start a stream into it. The answer never shows here. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (24 * resources.displayMetrics.density).toInt()
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad * 2, pad, pad) }
        column.addView(TextView(this).apply { text = "The answer streams onto your home screen, not into this app." })
        column.addView(Button(this).apply {
            text = "Add the widget to the home screen"
            setOnClickListener {
                getSystemService(AppWidgetManager::class.java).requestPinAppWidget(ComponentName(context, AnswerWidgetReceiver::class.java), null, null)
            }
        })
        for ((replay, message) in Streams.replays) column.addView(Button(this).apply {
            text = "Ask: $message"
            setOnClickListener { Streams.start(context, replay); moveTaskToBack(true) }
        })
        setContentView(column)
    }
}
