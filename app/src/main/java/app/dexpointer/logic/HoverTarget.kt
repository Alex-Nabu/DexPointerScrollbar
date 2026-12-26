package app.dexpointer.logic

data class HoverNode(
    val clickable: Boolean,
    val hasClickAction: Boolean,
    val className: String?,
    val roleDescription: String?,
)

object HoverTarget {
    fun isInteractive(node: HoverNode): Boolean {
        if (node.clickable || node.hasClickAction) return true
        val role = node.roleDescription.orEmpty()
        val className = node.className.orEmpty()
        return role.contains("link", ignoreCase = true) ||
            role.contains("button", ignoreCase = true) ||
            className.contains("Button", ignoreCase = true) ||
            className.contains("Link", ignoreCase = true)
    }

    fun shouldShowHand(nodesFromLeafToRoot: List<HoverNode>, maxDepth: Int = 6): Boolean {
        return nodesFromLeafToRoot.take(maxDepth).any(::isInteractive)
    }
}
