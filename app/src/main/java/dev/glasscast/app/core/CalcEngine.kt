package dev.glasscast.app.core

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * The keyboard's calculator: + − × ÷ ^ √ π ( ), percentages the way people mean them
 * (100 + 10% = 110), and currencies: `100 * 23 USD in PLN`, `$20 + 15 EUR`, `50 zł to EUR`.
 * Amounts without a currency count as the result's currency.
 */
object CalcEngine {
    sealed interface Result {
        /** [value] is plain digits with a '.' decimal; [currency] is the code it is in, if any. */
        data class Value(val value: String, val currency: String?) : Result {
            val text: String get() = if (currency == null) value else "$value $currency"
        }
        /** Needs a conversion but the exchange rates are not here yet. */
        data object NeedsRates : Result
    }

    private val SYMBOLS = mapOf("$" to "USD", "€" to "EUR", "£" to "GBP", "¥" to "JPY", "zł" to "PLN", "zl" to "PLN", "₴" to "UAH", "₹" to "INR")
    private val TARGET = Regex("""\s+(?:in|to|na|w|=|→)\s*([A-Za-z]{3}|zł|zl|[$€£¥₴₹])\s*$""", RegexOption.IGNORE_CASE)

    /** [rates]: units per 1 EUR (EUR itself may be missing). Null when [input] isn't a full expression. */
    fun evaluate(input: String, rates: Map<String, Double>?): Result? {
        var text = input.trim()
            .replace('×', '*').replace('÷', '/').replace('−', '-').replace('·', '*')
            .replace(',', '.')
        if (text.isEmpty() || text.none { it.isDigit() || it == 'π' }) return null
        var target: String? = null
        TARGET.find(text)?.let { m ->
            target = code(m.groupValues[1]) ?: return null
            text = text.substring(0, m.range.first)
        }
        val known = { c: String -> c == "EUR" || rates == null || rates.containsKey(c) }
        val parser = Parser(text, ::code)
        val tree = runCatching { parser.parse() }.getOrNull() ?: return null
        val used = parser.currencies
        if (used.any { !known(it) } || target?.let(known) == false) return null
        val into = target ?: used.firstOrNull()
        val needsRates = into != null && used.any { it != into }
        if (needsRates && rates == null) return Result.NeedsRates
        val factor = { from: String ->
            if (from == into || rates == null) 1.0 else rate(rates, into!!) / rate(rates, from)
        }
        val value = runCatching { tree.eval(factor) }.getOrNull() ?: return null
        if (value.isNaN() || value.isInfinite()) return null
        return Result.Value(format(value, if (into != null) 2 else 8), into)
    }

    private fun rate(rates: Map<String, Double>, code: String) = if (code == "EUR") 1.0 else rates.getValue(code)

    private fun code(raw: String): String? = SYMBOLS[raw.lowercase()] ?: SYMBOLS[raw] ?: raw.uppercase().takeIf { it.length == 3 && it.all(Char::isLetter) }

    private fun format(value: Double, decimals: Int): String =
        BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

    private sealed interface Node {
        fun eval(f: (String) -> Double): Double
    }
    private class Num(val v: Double) : Node { override fun eval(f: (String) -> Double) = v }
    private class Money(val inner: Node, val currency: String) : Node { override fun eval(f: (String) -> Double) = inner.eval(f) * f(currency) }
    private class Percent(val inner: Node) : Node { override fun eval(f: (String) -> Double) = inner.eval(f) / 100 }
    private class Bin(val op: Char, val a: Node, val b: Node) : Node {
        override fun eval(f: (String) -> Double): Double {
            val x = a.eval(f)
            // a + b% adds b percent of a.
            if ((op == '+' || op == '-') && b is Percent) {
                val p = b.inner.eval(f) / 100 * x
                return if (op == '+') x + p else x - p
            }
            val y = b.eval(f)
            return when (op) {
                '+' -> x + y
                '-' -> x - y
                '*' -> x * y
                '/' -> x / y
                else -> x.pow(y)
            }
        }
    }
    private class Fn(val name: Char, val inner: Node) : Node {
        override fun eval(f: (String) -> Double) = when (name) {
            '√' -> sqrt(inner.eval(f))
            else -> -inner.eval(f)
        }
    }

    private class Parser(private val s: String, private val code: (String) -> String?) {
        private var i = 0
        val currencies = mutableListOf<String>()

        fun parse(): Node {
            val n = expr()
            require(peek() == null)
            return n
        }

        private fun peek(): Char? {
            while (i < s.length && s[i].isWhitespace()) i++
            return s.getOrNull(i)
        }

        private fun expr(): Node {
            var x = term()
            while (true) {
                val c = peek()
                if (c == '+' || c == '-') { i++; x = Bin(c, x, term()) } else return x
            }
        }

        private fun term(): Node {
            var x = power()
            while (true) {
                val c = peek()
                when {
                    c == '*' || c == '/' -> { i++; x = Bin(c, x, power()) }
                    // 2π, 3(4+1), 2√9
                    c == '(' || c == 'π' || c == '√' -> x = Bin('*', x, power())
                    else -> return x
                }
            }
        }

        private fun power(): Node {
            val x = unary()
            if (peek() == '^') { i++; return Bin('^', x, power()) }
            return x
        }

        private fun unary(): Node = when (peek()) {
            '-' -> { i++; Fn('-', unary()) }
            '+' -> { i++; unary() }
            '√' -> { i++; Fn('√', power()) }
            else -> postfix(primary())
        }

        private fun postfix(node: Node): Node {
            var n = node
            while (true) {
                if (peek() == '%') { i++; n = Percent(n); continue }
                val cur = currency() ?: return n
                n = Money(n, cur)
            }
        }

        private fun primary(): Node {
            currency()?.let { cur -> return Money(postfixPercentOnly(primary()), cur) } // $20, € 5
            when (peek()) {
                '(' -> {
                    i++
                    val n = expr()
                    require(peek() == ')')
                    i++
                    return n
                }
                'π' -> { i++; return Num(PI) }
            }
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            require(i > start)
            return Num(s.substring(start, i).toDouble())
        }

        private fun postfixPercentOnly(n: Node): Node = if (peek() == '%') { i++; Percent(n) } else n

        /** A currency at the current position (code, or symbol), consumed. */
        private fun currency(): String? {
            peek() ?: return null
            for (sym in listOf("zł", "zl", "$", "€", "£", "¥", "₴", "₹")) {
                if (s.startsWith(sym, i, ignoreCase = true) && !s.getOrElse(i + sym.length) { ' ' }.isLetter()) {
                    i += sym.length
                    return code(sym)!!.also { currencies += it }
                }
            }
            if (i + 3 <= s.length && s.substring(i, i + 3).all(Char::isLetter) && !s.getOrElse(i + 3) { ' ' }.isLetter()) {
                val c = code(s.substring(i, i + 3)) ?: return null
                i += 3
                currencies += c
                return c
            }
            return null
        }
    }
}
