package app.dexpointer.logic

data class DisplaySizeCandidate(
    val width: Int,
    val height: Int,
    val source: String,
) {
    val area: Int get() = width * height
    val isValid: Boolean get() = width > 0 && height > 0
}

object DisplaySizePicker {
    /**
     * Picks the real pixel size of the display the cursor is on.
     * External DeX displays must not inherit the phone panel size: on an
     * S23+ that panel is 1080 px wide, while the glasses are typically wider.
     */
    fun choose(
        candidates: List<DisplaySizeCandidate>,
        phoneSize: DisplaySizeCandidate?,
        externalDisplay: Boolean,
    ): DisplaySizeCandidate? {
        val valid = candidates.filter { it.isValid }
        if (valid.isEmpty()) return null
        val usable = if (externalDisplay && phoneSize != null && phoneSize.isValid) {
            val distinct = valid.filterNot { sameSize(it, phoneSize) }
            distinct.ifEmpty { valid }
        } else {
            valid
        }
        return usable.maxByOrNull { it.area }
    }

    fun rotatedModeSize(physicalWidth: Int, physicalHeight: Int, rotationQuarterTurns: Int): DisplaySizeCandidate {
        val swapped = rotationQuarterTurns % 2 != 0
        return if (swapped) {
            DisplaySizeCandidate(physicalHeight, physicalWidth, "mode")
        } else {
            DisplaySizeCandidate(physicalWidth, physicalHeight, "mode")
        }
    }

    private fun sameSize(a: DisplaySizeCandidate, b: DisplaySizeCandidate): Boolean {
        return (a.width == b.width && a.height == b.height) ||
            (a.width == b.height && a.height == b.width)
    }
}
