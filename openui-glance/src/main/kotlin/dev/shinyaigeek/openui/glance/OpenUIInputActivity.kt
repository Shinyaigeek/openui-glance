package dev.shinyaigeek.openui.glance

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.openui.lang.OpenUIObject
import com.openui.lang.OpenUIValue
import dev.shinyaigeek.openui.glance.runtime.Interaction
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

/** What to ask the person for, when a widget cannot ask it in place. */
sealed interface InputRequest {
    val title: String

    data class Text(
        override val title: String,
        val current: String = "",
        val hint: String = "",
        /** `text`, `email`, `password`, `number` or `url`: picks the keyboard. */
        val type: String = "text",
        val multiline: Boolean = false,
    ) : InputRequest

    data class Choice(override val title: String, val values: List<String>, val labels: List<String>, val current: String? = null) : InputRequest

    /** One ISO date (`2026-12-13`), or with [range] an object `{from, to}` of two. */
    data class Date(override val title: String, val range: Boolean = false, val current: String? = null) : InputRequest
}

/**
 * The deliberate exit from the widget. A launcher gives a widget no keyboard focus, no EditText
 * and no dialogs, so free text, a long choice list and a date are asked in this translucent
 * dialog activity instead. It shows one platform dialog over the home screen, dispatches a single
 * [Interaction.SetField] for the node that asked, and finishes; the answer lives in the page
 * state like any other field value, and the widget redraws with it.
 */
class OpenUIInputActivity : Activity() {
    private val scope = MainScope()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setFinishOnTouchOutside(true)
        val title = intent.getStringExtra(Title)
        when (intent.getStringExtra(Kind)) {
            "choice" -> choice(title)
            "date" -> date(title, intent.getBooleanExtra(Range, false))
            else -> text(title)
        }
    }

    private val dialogTheme: Int
        get() {
            val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            return if (night) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
        }

    private fun dialog(title: String?) = AlertDialog.Builder(this, dialogTheme).setTitle(title).setOnCancelListener { finish() }

    private fun text(title: String?) {
        val multiline = intent.getBooleanExtra(Multiline, false)
        val edit = EditText(android.view.ContextThemeWrapper(this, dialogTheme)).apply {
            setText(intent.getStringExtra(Current).orEmpty())
            setSelection(text.length)
            hint = intent.getStringExtra(Hint)
            inputType = when (intent.getStringExtra(TextType)) {
                "email" -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                "password" -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                "number" -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
                "url" -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                else -> InputType.TYPE_CLASS_TEXT
            } or if (multiline) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0
            if (multiline) minLines = 3 else imeOptions = EditorInfo.IME_ACTION_DONE
            id = android.R.id.edit
        }
        fun submit() = answer(OpenUIValue.of(edit.text.toString()))
        if (!multiline) edit.setOnEditorActionListener { _, action, _ -> (action == EditorInfo.IME_ACTION_DONE).also { if (it) submit() } }
        val pad = (20 * resources.displayMetrics.density).toInt()
        dialog(title)
            .setView(FrameLayout(this).apply { setPadding(pad, pad / 2, pad, 0); addView(edit) })
            .setPositiveButton(R.string.openui_glance_ok) { _, _ -> submit() }
            .setNegativeButton(R.string.openui_glance_cancel) { _, _ -> finish() }
            .show()
        edit.requestFocus()
    }

    private fun choice(title: String?) {
        val values = intent.getStringArrayExtra(Values).orEmpty()
        val labels = intent.getStringArrayExtra(Labels).orEmpty()
        dialog(title)
            .setSingleChoiceItems(labels, values.indexOf(intent.getStringExtra(Current))) { _, which -> answer(OpenUIValue.of(values[which])) }
            .setNegativeButton(R.string.openui_glance_cancel) { _, _ -> finish() }
            .show()
    }

    private fun date(title: String?, range: Boolean, from: String? = null) {
        // ISO dates by hand rather than java.time, which needs API 26 or desugaring in every app that uses this.
        val start = (from ?: intent.getStringExtra(Current))?.let(IsoDate::matchEntire)?.destructured
            ?.let { (y, m, d) -> Triple(y.toInt(), m.toInt() - 1, d.toInt()) }
            ?: Calendar.getInstance().let { Triple(it.get(Calendar.YEAR), it.get(Calendar.MONTH), it.get(Calendar.DAY_OF_MONTH)) }
        DatePickerDialog(this, dialogTheme, { _, y, m, d ->
            val picked = String.format(Locale.ROOT, "%04d-%02d-%02d", y, m + 1, d)
            when {
                !range -> answer(OpenUIValue.of(picked))
                from == null -> date(title, true, picked)
                else -> answer(OpenUIObject.of("from" to OpenUIValue.of(minOf(from, picked)), "to" to OpenUIValue.of(maxOf(from, picked))))
            }
        }, start.first, start.second, start.third).apply {
            setTitle(title)
            setOnCancelListener { finish() }
        }.show()
    }

    private fun answer(value: OpenUIValue) {
        val widget = OpenUIActionCallback.widgetOf(intent.getStringExtra(Widget).orEmpty()) ?: return finish()
        val appWidgetId = intent.getIntExtra(AppWidgetId, -1)
        val node = intent.getStringExtra(NodeKey) ?: return finish()
        val app = applicationContext
        scope.launch {
            widget.dispatch(app, GlanceAppWidgetManager(app).getGlanceIdBy(appWidgetId), Interaction.SetField(node, value))
            finish()
        }
    }

    internal companion object {
        private const val Kind = "kind"
        private const val Title = "title"
        private const val Current = "current"
        private const val Hint = "hint"
        private const val TextType = "type"
        private const val Multiline = "multiline"
        private const val Values = "values"
        private const val Labels = "labels"
        private const val Range = "range"
        private const val Widget = "widget"
        private const val AppWidgetId = "appWidgetId"
        private const val NodeKey = "node"
        private val IsoDate = Regex("""(\d{4})-(\d{2})-(\d{2})""")

        fun intent(context: Context, widget: Class<*>, appWidgetId: Int, node: String, request: InputRequest): Intent =
            Intent(context, OpenUIInputActivity::class.java).apply {
                // PendingIntents that differ only in extras are one PendingIntent; the data makes each field's its own.
                data = Uri.parse("openui-glance://input/$appWidgetId/${Uri.encode(node)}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                putExtra(Widget, widget.name).putExtra(AppWidgetId, appWidgetId).putExtra(NodeKey, node).putExtra(Title, request.title)
                when (request) {
                    is InputRequest.Text -> putExtra(Kind, "text").putExtra(Current, request.current).putExtra(Hint, request.hint)
                        .putExtra(TextType, request.type).putExtra(Multiline, request.multiline)
                    is InputRequest.Choice -> putExtra(Kind, "choice").putExtra(Current, request.current)
                        .putExtra(Values, request.values.toTypedArray()).putExtra(Labels, request.labels.toTypedArray())
                    is InputRequest.Date -> putExtra(Kind, "date").putExtra(Range, request.range).putExtra(Current, request.current)
                }
            }
    }
}
