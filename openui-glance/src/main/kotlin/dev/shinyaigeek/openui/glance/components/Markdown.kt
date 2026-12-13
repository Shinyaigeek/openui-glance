package dev.shinyaigeek.openui.glance.components

import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan

/**
 * Markdown as a Spanned string. Glance's Text takes a plain String, but a RemoteViews TextView
 * takes any CharSequence whose spans are Parcelable, so the styled text crosses to the launcher
 * as one view. Covers headings, lists, quotes, fenced code, and inline bold, italic, code and links.
 */
internal object Markdown {
    private val inline = Regex("""\*\*(.+?)\*\*|__(.+?)__|\*(.+?)\*|_(.+?)_|`(.+?)`|\[(.+?)]\((.+?)\)""")

    fun render(source: String): CharSequence {
        val out = SpannableStringBuilder()
        var fenced = false
        for (line in source.trim('\n').lines()) {
            if (line.trimStart().startsWith("```")) { fenced = !fenced; continue }
            if (out.isNotEmpty()) out.append('\n')
            val start = out.length
            if (fenced) {
                out.append(line)
                out.setSpan(TypefaceSpan("monospace"), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                continue
            }
            val heading = Regex("""^(#{1,6})\s+(.*)""").find(line)
            val bullet = Regex("""^(\s*)[-*+]\s+(.*)""").find(line)
            when {
                heading != null -> {
                    appendInline(out, heading.groupValues[2])
                    out.setSpan(StyleSpan(Typeface.BOLD), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    out.setSpan(RelativeSizeSpan(1.45f - 0.1f * heading.groupValues[1].length), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                bullet != null -> { out.append(bullet.groupValues[1]).append("•  "); appendInline(out, bullet.groupValues[2]) }
                line.startsWith(">") -> {
                    out.append("▎ "); appendInline(out, line.trimStart('>', ' '))
                    out.setSpan(StyleSpan(Typeface.ITALIC), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                else -> appendInline(out, line)
            }
        }
        return out
    }

    private fun appendInline(out: SpannableStringBuilder, text: String) {
        var last = 0
        for (m in inline.findAll(text)) {
            out.append(text, last, m.range.first)
            last = m.range.last + 1
            val g = m.groupValues
            val start = out.length
            val span: Any = when {
                g[1].isNotEmpty() || g[2].isNotEmpty() -> StyleSpan(Typeface.BOLD)
                g[3].isNotEmpty() || g[4].isNotEmpty() -> StyleSpan(Typeface.ITALIC)
                g[5].isNotEmpty() -> TypefaceSpan("monospace")
                else -> UnderlineSpan()
            }
            out.append(g.subList(1, 7).first { it.isNotEmpty() })
            out.setSpan(span, start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        out.append(text, last, text.length)
    }
}
