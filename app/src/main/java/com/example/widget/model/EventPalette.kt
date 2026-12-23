package com.example.widget.model

/**
 * Paleta compartida por la app y el widget. Los nombres se muestran en la UI y los valores HEX se
 * guardan en Room para que el widget no dependa de recursos de Android.
 */
enum class EventPalette(
    val displayName: String,
    val hex: String,
) {
    LAVENDER("Lavanda", "#8AB4F8"),
    ORANGE("Naranja", "#F28B82"),
    YELLOW("Amarillo", "#FDD663"),
    GREEN("Verde", "#81C995"),
    PINK("Rosa", "#F2B8B5"),
    ;

    companion object {
        fun fromHexOrNull(hex: String?): EventPalette? =
            entries.firstOrNull { it.hex.equals(hex?.trim(), ignoreCase = true) }

        fun fromHex(hex: String?): EventPalette = fromHexOrNull(hex) ?: LAVENDER

        fun normalizeHex(hex: String?): String = fromHex(hex).hex

        /** Orden visual usado por el widget: agrupa las tarjetas por color. */
        fun sortIndex(hex: String?): Int = fromHex(hex).ordinal
    }
}
