package dev.shinyaigeek.openui.glance.sample

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkRequest
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.openui.lang.OpenUIObject
import com.openui.lang.OpenUIValue
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit

/** One chunk of a recorded stream: the text, and how long after the previous chunk it arrived. */
class Chunk(val delayMs: Long, val text: String)

object Streams {
    /** The recordings in `assets/replays`, and the user message that asks for each. */
    val replays = mapOf("brief" to "Morning brief", "tasks" to "Add a task", "tour" to "Component tour")

    fun replayFor(message: String): String = replays.entries.firstOrNull { it.value == message }?.key ?: "brief"

    /** A recording is JSON Lines: `{"t": <ms since the previous chunk>, "text": "<chunk>"}`. */
    fun read(context: Context, name: String): List<Chunk> =
        context.assets.open("replays/$name.jsonl").bufferedReader().readLines().filter { it.isNotBlank() }.map {
            val line = OpenUIValue.fromJson(it) as OpenUIObject
            Chunk(line["t"]!!.numberOrNull()!!.toLong(), line["text"]!!.stringOrNull()!!)
        }

    /** Starts (or restarts) the stream into every placed widget. */
    fun start(context: Context, replay: String, speed: Float = 1f) {
        val request = OneTimeWorkRequestBuilder<ReplayWorker>()
            .setInputData(workDataOf("replay" to replay, "speed" to speed))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            // After a kill WorkManager waits this long before the second run; ten seconds is its floor.
            .setBackoffCriteria(BackoffPolicy.LINEAR, WorkRequest.MIN_BACKOFF_MILLIS, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("stream", ExistingWorkPolicy.REPLACE, request)
    }
}

/**
 * Plays a recorded answer into the widget with its timing. It is a worker, not a coroutine of an
 * activity: no activity is open while a widget streams, and if the system kills the process
 * mid-answer WorkManager runs this again. The widget kept what had arrived, so the second run
 * skips that prefix and continues.
 */
class ReplayWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val chunks = Streams.read(applicationContext, inputData.getString("replay") ?: "brief")
        val speed = inputData.getFloat("speed", 1f)
        val widget = AnswerWidget()
        val ids = GlanceAppWidgetManager(applicationContext).getGlanceIds(AnswerWidget::class.java)
        val streams = ids.map { widget.stream(applicationContext, it) }
        val full = chunks.joinToString("") { it.text }
        var sent = 0
        for (stream in streams) {
            val received = stream.received()
            val resuming = runAttemptCount > 0 && stream.isStreaming && full.startsWith(received)
            if (resuming) sent = received.length else stream.begin()
        }
        var offset = 0
        for (chunk in chunks) {
            offset += chunk.text.length
            if (offset <= sent) continue
            delay((chunk.delayMs / speed).toLong())
            streams.forEach { it.append(chunk.text) }
        }
        streams.forEach { it.finish() }
        return Result.success()
    }
}

class StreamReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Streams.start(context, intent.getStringExtra("replay") ?: "brief", intent.getFloatExtra("speed", 1f))
    }
}
