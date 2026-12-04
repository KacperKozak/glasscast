package dev.glasscast.app.core

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.pow

/**
 * Lightweight, zero-dependency math expression evaluator for instant Tinycast-style calculations.
 * Supports +, -, *, /, ^, %, parentheses, and unary signs.
 */
object MathEvaluator {
    private val allowedChars = Regex("""^[\d\s+\-*/^%().,]+$""")

    fun evaluate(raw: String): String? {
        val cleaned = raw.trim().replace(',', '.').replace('×', '*').replace('÷', '/')
        if (cleaned.isEmpty() || !allowedChars.matches(cleaned)) return null
        // Require at least one operator or parenthesis so plain numbers don't trigger calc card
        if (!cleaned.any { it in "+-*/^%()" }) return null
        // Must contain at least one digit
        if (!cleaned.any { it.isDigit() }) return null

        return try {
            val parser = Parser(cleaned)
            val result = parser.parseExpression()
            if (parser.hasMore() || result.isNaN() || result.isInfinite()) return null
            formatResult(result)
        } catch (_: Exception) {
            null
        }
    }

    private fun formatResult(value: Double): String {
        val bd = BigDecimal.valueOf(value).setScale(6, RoundingMode.HALF_UP).stripTrailingZeros()
        return bd.toPlainString()
    }

    private class Parser(private val input: String) {
        private var pos = 0

        fun hasMore(): Boolean {
            skipSpaces()
            return pos < input.length
        }

        private fun skipSpaces() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }

        private fun peek(): Char? {
            skipSpaces()
            return if (pos < input.length) input[pos] else null
        }

        fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                when (peek()) {
                    '+' -> { pos++; x += parseTerm() }
                    '-' -> { pos++; x -= parseTerm() }
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parsePower()
            while (true) {
                when (peek()) {
                    '*' -> { pos++; x *= parsePower() }
                    '/' -> { pos++; x /= parsePower() }
                    '%' -> { pos++; x %= parsePower() }
                    else -> return x
                }
            }
        }

        private fun parsePower(): Double {
            var x = parseUnary()
            if (peek() == '^') {
                pos++
                x = x.pow(parsePower())
            }
            return x
        }

        private fun parseUnary(): Double {
            return when (peek()) {
                '+' -> { pos++; parseUnary() }
                '-' -> { pos++; -parseUnary() }
                else -> parsePrimary()
            }
        }

        private fun parsePrimary(): Double {
            skipSpaces()
            if (peek() == '(') {
                pos++
                val v = parseExpression()
                if (peek() != ')') throw IllegalArgumentException("Missing ')'")
                pos++
                return v
            }
            val start = pos
            while (pos < input.length && (input[pos].isDigit() || input[pos] == '.')) pos++
            if (start == pos) throw IllegalArgumentException("Expected number")
            return input.substring(start, pos).toDouble()
        }
    }
}
