package dev.glasscast.app.ime

/**
 * Defines quick directional swipe outputs and extended symbol/diacritic strips for every key.
 * - Up: Uppercase letter (for letters)
 * - Left / Right: Polish diacritics (or SwiftKey ! / ? on '.')
 * - Down: Primary symbol (dragging further down reveals extendedSymbols strip selectable left/right)
 */
data class KeyGestureSpec(
    val base: String,
    val up: String? = null,
    val left: String? = null,
    val right: String? = null,
    val down: String? = null,
    val hint: String? = null,
    val extendedDown: List<String> = emptyList(),
    val holdPopup: List<String> = emptyList(),
)

object KeyGestureMap {
    private val specs: Map<String, KeyGestureSpec> = listOf(
        // Row 1
        KeyGestureSpec("q", up = "Q", down = "1", extendedDown = listOf("1", "!", "~", "`")),
        KeyGestureSpec("w", up = "W", down = "2", extendedDown = listOf("2", "@", "#", "€")),
        KeyGestureSpec("e", up = "E", left = "ę", right = "ę", down = "3", hint = "ę", extendedDown = listOf("3", "€", "#", "ę"), holdPopup = listOf("ę", "3", "€", "é", "è")),
        KeyGestureSpec("r", up = "R", down = "4", extendedDown = listOf("4", "$", "£", "¥")),
        KeyGestureSpec("t", up = "T", down = "5", extendedDown = listOf("5", "%", "^", "°")),
        KeyGestureSpec("y", up = "Y", down = "6", extendedDown = listOf("6", "^", "&", "*")),
        KeyGestureSpec("u", up = "U", down = "7", extendedDown = listOf("7", "&", "ü", "ú"), holdPopup = listOf("7", "ü", "ú", "ù")),
        KeyGestureSpec("i", up = "I", down = "8", extendedDown = listOf("8", "*", "(", ")")),
        KeyGestureSpec("o", up = "O", left = "ó", right = "ó", down = "9", hint = "ó", extendedDown = listOf("9", "(", "ó", "ö"), holdPopup = listOf("ó", "9", "ö", "ø")),
        KeyGestureSpec("p", up = "P", down = "0", extendedDown = listOf("0", ")", "_", "-")),
        // Row 2
        KeyGestureSpec("a", up = "A", left = "ą", right = "ą", down = "@", hint = "ą", extendedDown = listOf("@", "#", "$", "%", "&"), holdPopup = listOf("ą", "@", "á", "ä")),
        KeyGestureSpec("s", up = "S", left = "ś", right = "ś", down = "#", hint = "ś", extendedDown = listOf("#", "$", "§", "ß"), holdPopup = listOf("ś", "#", "ß", "$")),
        KeyGestureSpec("d", up = "D", down = "$", extendedDown = listOf("$", "€", "£", "zł")),
        KeyGestureSpec("f", up = "F", down = "_", extendedDown = listOf("_", "-", "+", "=")),
        KeyGestureSpec("g", up = "G", down = "&", extendedDown = listOf("&", "|", "\\", "/")),
        KeyGestureSpec("h", up = "H", down = "-", extendedDown = listOf("-", "–", "—", "+")),
        KeyGestureSpec("j", up = "J", down = "+", extendedDown = listOf("+", "=", "±", "×")),
        KeyGestureSpec("k", up = "K", down = "(", extendedDown = listOf("(", "[", "{", "<")),
        KeyGestureSpec("l", up = "L", left = "ł", right = "ł", down = ")", hint = "ł", extendedDown = listOf(")", "]", "}", ">"), holdPopup = listOf("ł", ")", "]")),
        // Row 3
        KeyGestureSpec("z", up = "Z", left = "ź", right = "ż", down = "*", hint = "ż", extendedDown = listOf("*", "ż", "ź", "~"), holdPopup = listOf("ż", "ź", "*")),
        KeyGestureSpec("x", up = "X", left = "ź", right = "ź", down = "\"", hint = "ź", extendedDown = listOf("\"", "'", "„", "”"), holdPopup = listOf("ź", "\"", "×")),
        KeyGestureSpec("c", up = "C", left = "ć", right = "ć", down = "'", hint = "ć", extendedDown = listOf("'", "`", "\"", "©"), holdPopup = listOf("ć", "'", "ç")),
        KeyGestureSpec("v", up = "V", down = ":", extendedDown = listOf(":", ";", "->", "=>")),
        KeyGestureSpec("b", up = "B", down = ";", extendedDown = listOf(";", ":", ",", ".")),
        KeyGestureSpec("n", up = "N", left = "ń", right = "ń", down = "!", hint = "ń", extendedDown = listOf("!", "?", "¡", "¿"), holdPopup = listOf("ń", "!", "ñ")),
        KeyGestureSpec("m", up = "M", down = "?", extendedDown = listOf("?", "!", "/", "\\")),
        // Punctuation '.' with SwiftKey gestures: swipe left -> !, swipe right -> ?, hold -> full popup
        KeyGestureSpec(
            base = ".",
            left = "!",
            right = "?",
            up = ":",
            down = ",",
            hint = "!?",
            extendedDown = listOf(".", ",", "!", "?", ":", ";", "…", "-"),
            holdPopup = listOf(".", ",", "!", "?", ":", ";", "…", "-"),
        ),
    ).associateBy { it.base }

    fun specFor(key: String, shifted: Boolean): KeyGestureSpec {
        val raw = specs[key.lowercase()] ?: KeyGestureSpec(key)
        if (!shifted || key == ".") return raw
        return raw.copy(
            base = raw.base.uppercase(),
            up = raw.up?.uppercase(),
            left = raw.left?.uppercase(),
            right = raw.right?.uppercase(),
            hint = raw.hint?.uppercase(),
            holdPopup = raw.holdPopup.map { it.uppercase() },
        )
    }
}
