package dev.shinyaigeek.openui.glance

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.currentCoroutineContext
import androidx.glance.GlanceId
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import dev.shinyaigeek.openui.glance.internal.FrameBudget
import dev.shinyaigeek.openui.glance.internal.Sessions
import dev.shinyaigeek.openui.glance.runtime.ActionEvent
import dev.shinyaigeek.openui.glance.runtime.Frame
import dev.shinyaigeek.openui.glance.runtime.Interaction
import dev.shinyaigeek.openui.glance.runtime.ToolProvider

/**
 * A home-screen widget that draws an OpenUI Lang answer while it streams.
 *
 * Subclass it, register the subclass with a `GlanceAppWidgetReceiver` as any Glance widget, and
 * feed it text with [stream]. The subclass needs a no-argument constructor and must hold no
 * state: taps arrive in a process that may have just started, and the library creates a fresh
 * instance by class name to find [library], [tools] and [onAction] again.
 */
abstract class OpenUIGlanceWidget : GlanceAppWidget() {
    /** The components the model may use. */
    open val library: OpenUIGlanceLibrary get() = OpenUIGlanceLibrary.Default

    /** The tools behind `Query` and `Mutation`. */
    open val tools: ToolProvider get() = ToolProvider.None

    /**
     * A press reached the host: `@ToAssistant` asks for the next answer (start a new [stream]),
     * `@OpenUrl` opens a link, and a library action carries its own name. The default opens
     * http and https links and ignores the rest.
     */
    open suspend fun onAction(context: Context, id: GlanceId, event: ActionEvent) {
        if (event.type != ActionEvent.OpenUrl) return
        val url = event.params["url"]?.stringOrNull()?.let(Uri::parse) ?: return
        if (url.scheme != "http" && url.scheme != "https") return
        // Allowed from the background because the launcher sent the tap as a PendingIntent.
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Drawn while there is nothing to show yet. */
    @Composable
    open fun Empty() = DefaultEmpty()

    /** The launcher picks the size; charts and wrapping rows are laid out for exactly that size. */
    override val sizeMode: SizeMode = SizeMode.Exact

    final override suspend fun provideGlance(context: Context, id: GlanceId) {
        val probe = currentCoroutineContext()[FrameBudget.Probe]
        val appWidgetId = probe?.appWidgetId ?: GlanceAppWidgetManager(context).getAppWidgetId(id)
        val entry = Sessions.get(context, this, appWidgetId)
        provideContent {
            val live by entry.shown.collectAsState()
            val shown = probe?.shown ?: live
            CompositionLocalProvider(LocalOpenUI provides OpenUIEnvironment(library, javaClass, appWidgetId, shown.frame)) {
                GlanceTheme { OpenUISurface(shown.frame, shown.rowLimit) { Empty() } }
            }
        }
    }

    /** The writer for one placed widget. Call it from a worker or service: the stream should outlive any activity. */
    suspend fun stream(context: Context, id: GlanceId): OpenUIStream =
        OpenUIStream(Sessions.get(context, this, GlanceAppWidgetManager(context).getAppWidgetId(id)))

    /** The frame the widget shows now, read from disk if this process has not drawn it yet. */
    suspend fun frame(context: Context, id: GlanceId): Frame =
        Sessions.get(context, this, GlanceAppWidgetManager(context).getAppWidgetId(id)).session.frame.value

    /** Applies an interaction as if the person had tapped; [OpenUIActionCallback] and the input handoff call it. */
    suspend fun dispatch(context: Context, id: GlanceId, interaction: Interaction) {
        val entry = Sessions.get(context, this, GlanceAppWidgetManager(context).getAppWidgetId(id))
        entry.session.dispatch(interaction)
        entry.persist()
    }

    override suspend fun onDelete(context: Context, glanceId: GlanceId) {
        Sessions.delete(context, GlanceAppWidgetManager(context).getAppWidgetId(glanceId))
    }
}

/**
 * Writes an answer into a widget as it arrives. Each call parses the new text, saves it, and
 * returns; the widget redraws behind it at Glance's own frame rate, so calling per token is fine.
 */
class OpenUIStream internal constructor(private val entry: Sessions.Entry) {
    /** The text the widget holds, e.g. to resume a stream after the process was killed. */
    suspend fun received(): String = entry.session.save().source

    val isStreaming: Boolean get() = entry.session.frame.value.streaming

    /** Starts a new answer. Values the person entered are kept. */
    suspend fun begin(source: String = "") = changed { entry.session.replace(source, streaming = true) }

    suspend fun append(chunk: String) = changed { entry.session.append(chunk) }

    suspend fun finish() = changed { entry.session.finish() }

    private suspend fun changed(change: suspend () -> Unit) {
        change()
        entry.persist()
    }
}
