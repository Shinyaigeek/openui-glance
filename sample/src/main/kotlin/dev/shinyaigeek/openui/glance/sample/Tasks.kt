package dev.shinyaigeek.openui.glance.sample

import com.openui.lang.OpenUIArray
import com.openui.lang.OpenUIObject
import com.openui.lang.OpenUIValue
import dev.shinyaigeek.openui.glance.runtime.Tool
import kotlinx.coroutines.delay

/** The app's own data behind `Query("listTasks")` and `Mutation("addTask")`. In memory: it is a demo. */
object Tasks {
    private val rows = mutableListOf(
        task("Call the dentist", "normal"),
        task("Ship the widget renderer", "high"),
    )

    private fun task(title: String, priority: String) =
        OpenUIObject.of("title" to OpenUIValue.of(title), "priority" to OpenUIValue.of(priority))

    val tools: Map<String, Tool> = mapOf(
        "listTasks" to { _ -> OpenUIObject.of("rows" to OpenUIArray(rows.toList())) },
        "addTask" to { args ->
            delay(300)
            val title = (args as? OpenUIObject)?.get("title")?.stringOrNull()?.trim().orEmpty()
            require(title.isNotEmpty()) { "a task needs a title" }
            rows.add(task(title, args.let { it as OpenUIObject }["priority"]?.stringOrNull() ?: "normal"))
            OpenUIObject.of("count" to OpenUIValue.of(rows.size))
        },
    )
}
