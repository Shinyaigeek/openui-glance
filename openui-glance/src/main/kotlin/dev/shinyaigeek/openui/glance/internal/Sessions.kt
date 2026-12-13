package dev.shinyaigeek.openui.glance.internal

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import dev.shinyaigeek.openui.glance.OpenUIGlanceWidget
import dev.shinyaigeek.openui.glance.runtime.Frame
import dev.shinyaigeek.openui.glance.runtime.OpenUISession
import dev.shinyaigeek.openui.glance.runtime.SavedSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** What the widget draws: a frame, and how many of its top-level rows fit one update (null: all). */
internal class Shown(val frame: Frame, val rowLimit: Int?)

/**
 * The live session of each placed widget, and its copy on disk.
 *
 * A widget's views belong to the launcher, which outlives this process: the system may kill the
 * app between two taps. So memory is only a cache here. Every change is written to
 * `files/openui-glance/<appWidgetId>.json`, and the first touch in a new process rebuilds the
 * session from that file before anything is applied to it.
 */
internal object Sessions {
    class Entry(val session: OpenUISession, private val file: File, context: Context, widget: OpenUIGlanceWidget, appWidgetId: Int) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private val writing = Mutex()
        private val shownFrames = MutableStateFlow(Shown(Frame.Empty, null))

        /** The frame the composition draws. It trails [OpenUISession.frame] by the time it takes to weigh it. */
        val shown: StateFlow<Shown> get() = shownFrames

        init {
            val budget = FrameBudget(context, widget, appWidgetId)
            scope.launch {
                // collectLatest: a frame still being weighed is dropped when the next chunk has already replaced it.
                session.frame.collectLatest { frame ->
                    shownFrames.value = budget.fit(frame)
                    // The Glance session that draws `shown` ends when idle; this starts one if none is running.
                    widget.update(context, GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId))
                }
            }
        }

        /** Waits until the widget draws the session's current frame. */
        suspend fun settle() {
            val target = session.frame.value.revision
            shownFrames.first { it.frame.revision >= target }
        }

        suspend fun persist() {
            val json = session.save().toJson()
            withContext(Dispatchers.IO) {
                writing.withLock {
                    // Write-then-rename: a kill mid-write leaves the previous file, never half of one.
                    val tmp = File(file.path + ".tmp")
                    tmp.writeText(json)
                    tmp.renameTo(file)
                }
            }
        }

        fun close() {
            scope.cancel()
            session.close()
        }
    }

    private val opening = Mutex()
    private val open = HashMap<Int, Entry>()

    private fun file(context: Context, appWidgetId: Int) = File(context.filesDir, "openui-glance/$appWidgetId.json")

    suspend fun get(context: Context, widget: OpenUIGlanceWidget, appWidgetId: Int): Entry = opening.withLock {
        open.getOrPut(appWidgetId) {
            val app = context.applicationContext
            val file = file(app, appWidgetId).also { it.parentFile?.mkdirs() }
            val saved = withContext(Dispatchers.IO) { if (file.exists()) SavedSession.fromJson(file.readText()) else null }
            val session = OpenUISession(widget.library.runtime, widget.tools, saved) { event ->
                widget.onAction(app, GlanceAppWidgetManager(app).getGlanceIdBy(appWidgetId), event)
            }
            Entry(session, file, app, widget, appWidgetId)
        }
    }

    suspend fun delete(context: Context, appWidgetId: Int) = opening.withLock {
        open.remove(appWidgetId)?.close()
        file(context.applicationContext, appWidgetId).delete()
    }
}
