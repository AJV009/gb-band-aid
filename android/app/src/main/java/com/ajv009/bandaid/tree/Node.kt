package com.ajv009.bandaid.tree

/** How a folder's children are drawn on the band. */
enum class Layout { ROWS, TILES }

/** How much deliberate effort a press needs: a plain tap, a confirm step, or a long hold. */
enum class Safety { NONE, CONFIRM, HOLD }

/** What an [Action] does when pressed. Never sent to the band. */
sealed class Does {
    /** Run an action the server itself offers, by its id; [risky] is the server's own flag. */
    data class ServerAction(val serverId: String, val actionId: String, val risky: Boolean = false) : Does()

    /** Call a path on a saved server; [replyPath] (e.g. "$.text") picks the text to show back. */
    data class Webhook(
        val serverId: String,
        val method: String = "POST",
        val path: String = "",
        val body: String = "",
        val replyPath: String? = null,
    ) : Does()
}

/** One item in the button tree: a [Folder] or an [Action]. */
sealed class Node {
    abstract val id: String
    abstract val label: String
}

/** A menu level holding more items. */
data class Folder(
    override val id: String,
    override val label: String,
    val layout: Layout = Layout.ROWS,
    val children: List<Node> = emptyList(),
) : Node()

/** A button that does something when pressed. */
data class Action(
    override val id: String,
    override val label: String,
    val color: String? = null,
    val icon: String? = null,
    val safety: Safety = Safety.NONE,
    val does: Does,
) : Node()
