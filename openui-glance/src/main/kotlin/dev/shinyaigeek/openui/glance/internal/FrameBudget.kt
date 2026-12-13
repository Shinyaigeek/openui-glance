package dev.shinyaigeek.openui.glance.internal

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Build
import android.os.Parcel
import android.util.Log
import android.util.SizeF
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.compose
import dev.shinyaigeek.openui.glance.OpenUIGlanceWidget
import dev.shinyaigeek.openui.glance.rows
import dev.shinyaigeek.openui.glance.runtime.Frame
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.withContext

/**
 * Keeps an update small enough to arrive.
 *
 * The system hands an update to the launcher in a one-way binder call, and a one-way call may
 * carry about half a megabyte (measured on API 34: 518,896 bytes arrived, 524,016 did not). A
 * larger update is not refused: `updateAppWidget` returns normally, the system logs
 * TransactionTooLargeException on its side, treats the launcher as dead, and delivers nothing to
 * any of its widgets until the launcher registers again. A model can write an answer that long,
 * so a heavy frame is composed once here to weigh it, and if it is over the budget the widget
 * draws only as many top-level rows as fit, with a line saying how many it left out.
 */
internal class FrameBudget(private val context: Context, private val widget: OpenUIGlanceWidget, private val appWidgetId: Int) {
    /** A composition run only to be weighed: it draws [shown] instead of what the widget shows now. */
    class Probe(val shown: Shown, val appWidgetId: Int) : AbstractCoroutineContextElement(Probe) {
        companion object Key : CoroutineContext.Key<Probe>
    }

    private var measured: Shown? = null

    suspend fun fit(frame: Frame): Shown {
        if (frame.weight < MeasureAboveWeight) return Shown(frame, null)
        // While the answer streams the frame grows a little with every chunk; weigh it again only when it grew by a fifth.
        measured?.let { if (frame.streaming && frame.weight < it.frame.weight * 1.2) return Shown(frame, it.rowLimit) }
        val total = rows(frame).size
        val sizes = sizes()
        var candidate = Shown(frame, null)
        repeat(4) {
            // One RemoteViews per size goes into the same update, so every size counts.
            // Composed under Glance's stand-in id: a second composition under the widget's real id is an error.
            val bytes = withContext(Probe(candidate, appWidgetId)) { sizes.sumOf { parcelBytes(widget.compose(context, size = it)) } }
            Log.d("OpenUIGlance", "frame weight=${frame.weight} rows=${candidate.rowLimit ?: total}/$total sizes=${sizes.size} bytes=$bytes budget=$DeliverableBytes")
            if (bytes <= DeliverableBytes) return candidate.also { measured = it }
            candidate = Shown(frame, ((candidate.rowLimit ?: total) * 0.9 * DeliverableBytes / bytes).toInt().coerceAtLeast(1))
        }
        return candidate.also { measured = it }
    }

    private companion object {
        const val DeliverableBytes = 480_000

        /** Measured frames cost about 0.4 kB per unit of weight and per size, so one lighter than this is a quarter of the budget at most and is not composed twice. */
        const val MeasureAboveWeight = 150
    }

    private fun parcelBytes(views: android.widget.RemoteViews): Int = Parcel.obtain().run {
        views.writeToParcel(this, 0)
        dataSize().also { recycle() }
    }

    /** The sizes the launcher shows this widget at (portrait and landscape on a phone). */
    private fun sizes(): List<DpSize> {
        val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(appWidgetId)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            @Suppress("DEPRECATION")
            options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)?.takeIf { it.isNotEmpty() }
                ?.let { list -> return list.map { DpSize(it.width.dp, it.height.dp) }.distinct() }
        }
        return listOf(
            DpSize(options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).dp, options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).dp),
            DpSize(options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH).dp, options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT).dp),
        )
    }
}
