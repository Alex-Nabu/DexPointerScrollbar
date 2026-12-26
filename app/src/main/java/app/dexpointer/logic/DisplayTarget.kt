package app.dexpointer.logic

data class DisplaySnapshot(
    val id: Int,
    val isDefault: Boolean,
    val isPresentation: Boolean,
    val isOn: Boolean,
    val width: Int,
    val height: Int,
    val densityDpi: Int,
    val name: String = "",
) {
    val area: Int get() = width * height
    val isExternalCandidate: Boolean get() = !isDefault && isOn
}

object DisplayTarget {
    /**
     * Picks the display the pointer should live on.
     * AUTO prefers a live external/presentation display (Samsung DeX) and
     * otherwise stays on the phone.
     */
    fun choose(
        displays: List<DisplaySnapshot>,
        preference: DisplayPreference,
    ): DisplaySnapshot? {
        if (displays.isEmpty()) return null
        val live = displays.filter { it.isOn }.ifEmpty { displays }
        val phone = live.firstOrNull { it.isDefault } ?: live.first()
        val external = live
            .filter { it.isExternalCandidate }
            .sortedWith(
                compareByDescending<DisplaySnapshot> { it.isPresentation }
                    .thenByDescending { it.area },
            )
            .firstOrNull()

        return when (preference) {
            DisplayPreference.PHONE -> phone
            DisplayPreference.EXTERNAL -> external ?: phone
            DisplayPreference.AUTO -> external ?: phone
        }
    }
}
