package com.oilfield.fibertrace.domain

data class FiberColor(
    val position: Int,
    val nameAr: String,
    val nameEn: String,
    val hexColor: Long,
    val isDark: Boolean
)

data class FiberLookupResult(
    val coreNumber: Int,
    val cableSize: Int,
    val tubeNumber: Int,
    val fiberInTube: Int,
    val tubeColor: FiberColor,
    val fiberColor: FiberColor,
    val hasBinderGroup: Boolean = false,
    val binderGroupNumber: Int = 1,
    val binderColor: FiberColor? = null
)

/**
 * Standard TIA-598-C fiber optic color code reference (12 fibers per buffer tube).
 */
object FiberColorCode {
    val supportedCounts = listOf(12, 24, 48, 96, 144, 288)

    val colors: List<FiberColor> = listOf(
        FiberColor(1, "أزرق", "Blue", 0xFF1E64D8, true),
        FiberColor(2, "برتقالي", "Orange", 0xFFF27B1D, false),
        FiberColor(3, "أخضر", "Green", 0xFF1E9E49, true),
        FiberColor(4, "بني", "Brown", 0xFF7B4A2B, true),
        FiberColor(5, "رمادي", "Slate", 0xFF707B84, true),
        FiberColor(6, "أبيض", "White", 0xFFF8F9FA, false),
        FiberColor(7, "أحمر", "Red", 0xFFD93025, true),
        FiberColor(8, "أسود", "Black", 0xFF212529, true),
        FiberColor(9, "أصفر", "Yellow", 0xFFF4C414, false),
        FiberColor(10, "بنفسجي", "Violet", 0xFF7C3AED, true),
        FiberColor(11, "وردي", "Rose", 0xFFF06292, false),
        FiberColor(12, "سماوي", "Aqua", 0xFF1CC5DC, false)
    )

    fun lookup(coreNumber: Int, cableSize: Int = 144): FiberLookupResult? {
        if (coreNumber < 1 || coreNumber > cableSize) return null
        val zeroBased = coreNumber - 1
        val fiberInTube = (zeroBased % 12) + 1
        val tubeNumber = (zeroBased / 12) + 1
        val tubeColorIndex = (tubeNumber - 1) % 12
        val binderGroupNumber = ((tubeNumber - 1) / 12) + 1
        val hasBinder = cableSize > 144

        return FiberLookupResult(
            coreNumber = coreNumber,
            cableSize = cableSize,
            tubeNumber = tubeNumber,
            fiberInTube = fiberInTube,
            tubeColor = colors[tubeColorIndex],
            fiberColor = colors[fiberInTube - 1],
            hasBinderGroup = hasBinder,
            binderGroupNumber = binderGroupNumber,
            binderColor = if (hasBinder) colors[(binderGroupNumber - 1) % 12] else null
        )
    }
}
