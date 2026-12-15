package dev.hfps.hoard.app

import org.robolectric.RuntimeEnvironment

/**
 * Where the screenshot tests write. Normally the goldens (`src/test/screenshots/<name>.png`). With `HOARD_SHOTS=<dir>`
 * and `HOARD_SHOTS_DEVICE=phone|tablet` (a review of a UI change, run with `recordRoborazziDebug --rerun`), every screen
 * is drawn in pt-BR on that device and written to `<dir>/<name without the device>.png`.
 */
object Shots {
    private val dir: String? = System.getenv("HOARD_SHOTS")
    private val device = when (System.getenv("HOARD_SHOTS_DEVICE")) {
        "tablet" -> "w1280dp-h800dp-land-hdpi"
        else -> "w390dp-h844dp-port-xhdpi"
    }

    fun setQualifiers(qualifiers: String) {
        RuntimeEnvironment.setQualifiers(if (dir != null && "dp" in qualifiers) "+pt-rBR-$device" else qualifiers)
    }

    fun path(name: String): String =
        if (dir == null) "src/test/screenshots/$name.png" else "$dir/${name.replace(Regex("_(phone|tablet|landscape)"), "")}.png"
}
