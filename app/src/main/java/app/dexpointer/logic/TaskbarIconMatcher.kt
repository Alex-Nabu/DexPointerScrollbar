package app.dexpointer.logic

/**
 * Picks the DeX taskbar icon for the active app.
 *
 * Name matching uses the window title, package name, and launcher label.
 * If no name matches, a selected or active state description is the fallback.
 */
data class TaskbarIcon(
    val text: String?,
    val contentDescription: String?,
    val stateDescription: String?,
    val selected: Boolean,
    val clickable: Boolean,
)

object TaskbarIconMatcher {
    const val LAUNCHER_PACKAGE = "com.sec.android.app.launcher"

    fun isTaskbarWindow(
        systemWindow: Boolean,
        bottom: Int,
        height: Int,
        displayHeight: Int,
        rootPackage: String?,
    ): Boolean {
        if (!systemWindow || displayHeight <= 0) return false
        val onBottomEdge = bottom >= displayHeight - 8 && height in 24..160
        val launcher = rootPackage == LAUNCHER_PACKAGE
        return onBottomEdge || launcher
    }

    fun labels(title: String?, packageName: String?, appLabel: String?): List<String> {
        return listOfNotNull(title, appLabel, packageName)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    fun matchesName(icon: TaskbarIcon, labels: List<String>): Boolean {
        return labelMatches(icon.contentDescription, labels) || labelMatches(icon.text, labels)
    }

    fun looksActive(icon: TaskbarIcon): Boolean {
        if (icon.selected) return true
        val state = icon.stateDescription?.trim().orEmpty()
        if (state.isEmpty()) return false
        return state.contains("select", ignoreCase = true) ||
            state.contains("active", ignoreCase = true) ||
            state.contains("running", ignoreCase = true)
    }

    fun choose(icons: List<TaskbarIcon>, labels: List<String>): Int? {
        val named = icons.withIndex().filter { matchesName(it.value, labels) }
        if (named.isNotEmpty()) {
            val clickable = named.filter { it.value.clickable }
            val pool = clickable.ifEmpty { named }
            return pool.firstOrNull { looksActive(it.value) }?.index ?: pool.first().index
        }
        val active = icons.withIndex().filter { looksActive(it.value) }
        if (active.isEmpty()) return null
        return active.firstOrNull { it.value.clickable }?.index ?: active.first().index
    }

    private fun labelMatches(candidate: String?, labels: List<String>): Boolean {
        val value = candidate?.trim().orEmpty()
        if (value.isEmpty()) return false
        return labels.any { label ->
            value.equals(label, ignoreCase = true) ||
                value.contains(label, ignoreCase = true) ||
                label.contains(value, ignoreCase = true)
        }
    }
}
