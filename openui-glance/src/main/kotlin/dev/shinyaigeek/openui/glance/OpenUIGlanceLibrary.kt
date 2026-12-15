package dev.shinyaigeek.openui.glance

import androidx.compose.runtime.Composable
import com.openui.lang.OpenUIFunctionImpl
import dev.shinyaigeek.openui.glance.components.DefaultComponents
import dev.shinyaigeek.openui.glance.runtime.Node
import dev.shinyaigeek.openui.glance.runtime.Role
import dev.shinyaigeek.openui.glance.runtime.RuntimeLibrary

/**
 * How one OpenUI component is drawn in a widget: a Glance composable of its [Node].
 *
 * ```
 * val Flight = GlanceComponent("FlightCard") { node ->
 *     Text("${node.string("from")} to ${node.string("to")}", GlanceModifier.clickable(node.press("Book")))
 * }
 * ```
 */
class GlanceComponent(
    val name: String,
    val role: Role = Role.Plain,
    val content: @Composable (Node) -> Unit,
)

/**
 * A component library for widgets: the LibrarySpec JSON the model was prompted with (what
 * `library.toSpec()` exports on the server) and a [GlanceComponent] per component it names.
 */
class OpenUIGlanceLibrary(
    specJson: String,
    components: List<GlanceComponent>,
    functions: Map<String, OpenUIFunctionImpl> = emptyMap(),
) {
    private val byName = components.associateBy { it.name }
    val runtime: RuntimeLibrary = RuntimeLibrary.fromSpec(specJson, components.associate { it.name to it.role }, functions)

    fun component(name: String): GlanceComponent? = byName[name]

    /** Component names of the spec that have no [GlanceComponent]; such a node draws as nothing. */
    val undrawn: List<String> get() = runtime.lang.componentNames.filter { it !in byName }

    companion object {
        /** OpenUI's default library (`openuiLibrary` of @openuidev/react-ui, 54 components), drawn with Glance. */
        val Default: OpenUIGlanceLibrary by lazy {
            // An absolute path: R8 may move this class to another package, and a relative one follows it.
            val spec = OpenUIGlanceLibrary::class.java.getResource("/dev/shinyaigeek/openui/glance/openui-library.spec.json")!!.readText()
            OpenUIGlanceLibrary(spec, DefaultComponents)
        }
    }
}
