package dev.shinyaigeek.openui.glance.sample

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Parcel
import android.os.SystemClock
import android.util.Log
import android.widget.RemoteViews
import androidx.glance.appwidget.GlanceAppWidgetManager
import kotlinx.coroutines.runBlocking
import kotlin.concurrent.thread
import dev.shinyaigeek.openui.glance.R as LibraryR

/**
 * Measures what the platform allows a widget, on the device it runs on. Each test logs one
 * `OpenUIBench` line per attempt; tools/measure.sh starts them and reads the lines back.
 *
 * `rate` and `text` and `bitmap` call AppWidgetManager directly with a one-view RemoteViews, so
 * they measure the platform alone. `stream` goes through the renderer: parse, evaluate, save, Glance.
 */
class BenchReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val manager = AppWidgetManager.getInstance(app)
        val id = manager.getAppWidgetIds(ComponentName(app, AnswerWidgetReceiver::class.java)).firstOrNull() ?: return log("no widget placed")
        thread {
            when (intent.getStringExtra("test")) {
                "rate" -> rate(app, manager, id, intent.getIntExtra("count", 200), intent.getLongExtra("gap", 0))
                "text" -> text(app, manager, id, intent.getIntExtra("kb", 100))
                "parcel" -> parcel(app, manager, id, intent.getIntExtra("kb", 100))
                "bitmap" -> bitmap(app, manager, id, intent.getIntExtra("side", 1000))
                "frame" -> frame(app, intent.getIntExtra("blocks", 10))
                "stream" -> stream(app, intent.getStringExtra("replay") ?: "brief", intent.getLongExtra("gap", 0))
            }
        }
    }

    private fun log(message: String) { Log.i("OpenUIBench", message) }

    private fun textViews(context: Context, text: String) =
        RemoteViews(context.packageName, LibraryR.layout.openui_glance_text).apply { setTextViewText(LibraryR.id.openui_glance_text, text) }

    private fun parcelBytes(views: RemoteViews): Int = Parcel.obtain().run { views.writeToParcel(this, 0); dataSize().also { recycle() } }

    private fun rate(context: Context, manager: AppWidgetManager, id: Int, count: Int, gapMs: Long) {
        val calls = LongArray(count)
        val start = SystemClock.elapsedRealtimeNanos()
        var failed = 0
        for (i in 0 until count) {
            val t = SystemClock.elapsedRealtimeNanos()
            runCatching { manager.updateAppWidget(id, textViews(context, "frame $i of $count")) }.onFailure { failed++ }
            calls[i] = SystemClock.elapsedRealtimeNanos() - t
            if (gapMs > 0) Thread.sleep(gapMs)
        }
        val total = (SystemClock.elapsedRealtimeNanos() - start) / 1e6
        calls.sort()
        log("rate count=$count gapMs=$gapMs failed=$failed totalMs=${"%.0f".format(total)} callP50Ms=${"%.2f".format(calls[count / 2] / 1e6)} callMaxMs=${"%.2f".format(calls.last() / 1e6)}")
    }

    private fun text(context: Context, manager: AppWidgetManager, id: Int, kb: Int) {
        val views = textViews(context, "SIZE=${kb}K " + "x".repeat(kb * 1024))
        val outcome = runCatching { manager.updateAppWidget(id, views) }.fold({ "ok" }, { "${it.javaClass.simpleName}: ${it.message?.take(160)}" })
        log("text kb=$kb parcelBytes=${parcelBytes(views)} $outcome")
    }

    /** A large update that costs the launcher no layout: the payload is a content description, which is never drawn. */
    private fun parcel(context: Context, manager: AppWidgetManager, id: Int, kb: Int) {
        val views = textViews(context, "PARCEL=${kb}K").apply { setContentDescription(LibraryR.id.openui_glance_text, "x".repeat(kb * 1024)) }
        val outcome = runCatching { manager.updateAppWidget(id, views) }.fold({ "ok" }, { "${it.javaClass.simpleName}: ${it.message?.take(160)}" })
        log("parcel kb=$kb parcelBytes=${parcelBytes(views)} $outcome")
    }

    private fun bitmap(context: Context, manager: AppWidgetManager, id: Int, side: Int) {
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF257DE0.toInt()) }
        val views = RemoteViews(context.packageName, R.layout.bench_image).apply { setImageViewBitmap(R.id.bench_image, bitmap) }
        val outcome = runCatching { manager.updateAppWidget(id, views) }.fold({ "ok" }, { "${it.javaClass.simpleName}: ${it.message?.take(200)}" })
        log("bitmap side=$side bytes=${bitmap.allocationByteCount} $outcome")
    }

    /**
     * Sends a synthetic answer of [blocks] cards (a header, a paragraph, a tag row and a button each).
     * The library logs what the frame weighs as `OpenUIGlance: frame ...` when it measures it.
     */
    private fun frame(context: Context, blocks: Int) = runBlocking {
        val names = (0 until blocks).joinToString(", ") { "b$it" }
        val cards = (0 until blocks).joinToString("\n") {
            """b$it = Card([CardHeader("Block $it", "synthetic"), TextContent("The quick brown fox jumps over the lazy dog, again and again and again."), TagBlock(["one", "two", "three"]), Button("Open $it", Action([@Set(${'$'}n, $it)]))])"""
        }
        val stream = AnswerWidget().stream(context, GlanceAppWidgetManager(context).getGlanceIds(AnswerWidget::class.java).first())
        stream.begin("${'$'}n = 0\nroot = Stack([$names])\n$cards")
        stream.finish()
        log("frame blocks=$blocks chars=${stream.received().length}")
    }

    private fun stream(context: Context, replay: String, gapMs: Long) = runBlocking {
        val widget = AnswerWidget()
        val stream = widget.stream(context, GlanceAppWidgetManager(context).getGlanceIds(AnswerWidget::class.java).first())
        val chunks = Streams.read(context, replay)
        val appends = LongArray(chunks.size)
        val start = SystemClock.elapsedRealtimeNanos()
        stream.begin()
        chunks.forEachIndexed { i, chunk ->
            val t = SystemClock.elapsedRealtimeNanos()
            stream.append(chunk.text)
            appends[i] = SystemClock.elapsedRealtimeNanos() - t
            if (gapMs > 0) kotlinx.coroutines.delay(gapMs)
        }
        stream.finish()
        val total = (SystemClock.elapsedRealtimeNanos() - start) / 1e6
        appends.sort()
        log("stream replay=$replay chunks=${chunks.size} gapMs=$gapMs totalMs=${"%.0f".format(total)} appendP50Ms=${"%.2f".format(appends[appends.size / 2] / 1e6)} appendP90Ms=${"%.2f".format(appends[appends.size * 9 / 10] / 1e6)} appendMaxMs=${"%.2f".format(appends.last() / 1e6)} chars=${stream.received().length}")
    }
}
