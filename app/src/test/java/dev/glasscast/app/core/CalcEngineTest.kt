package dev.glasscast.app.core

import dev.glasscast.app.core.CalcEngine.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalcEngineTest {
    // Units per EUR.
    private val rates = mapOf("USD" to 1.25, "PLN" to 5.0, "EUR" to 1.0, "GBP" to 0.8)

    private fun v(input: String) = (CalcEngine.evaluate(input, rates) as? Result.Value)?.text

    @Test fun plainMaths() {
        assertEquals("14", v("2 + 3 × 4"))
        assertEquals("2.5", v("5 ÷ 2"))
        assertEquals("3", v("√9"))
        assertEquals("-1", v("2 − 3"))
        assertEquals("1.5", v("1,5"))
        assertEquals("20", v("2(3 + 7)"))
    }

    @Test fun percentages() {
        assertEquals("110", v("100 + 10%"))
        assertEquals("90", v("100 - 10%"))
        assertEquals("20", v("200 * 10%"))
    }

    @Test fun currencyConversion() {
        // 100 * 23 USD = 2300 USD = 1840 EUR = 9200 PLN
        assertEquals("9200 PLN", v("100 * 23 USD in PLN"))
        assertEquals("9200 PLN", v("100 * 23 usd to pln"))
        assertEquals("40 USD", v("$20 + 16 EUR"))
        assertEquals("10 EUR", v("50 zł in EUR"))
        assertEquals("15 USD", v("15 USD"))
    }

    @Test fun needsRatesWithoutThem() {
        assertEquals(Result.NeedsRates, CalcEngine.evaluate("10 USD in PLN", null))
        assertEquals("5", (CalcEngine.evaluate("2+3", null) as Result.Value).text)
    }

    @Test fun incomplete() {
        assertNull(CalcEngine.evaluate("2 +", rates))
        assertNull(CalcEngine.evaluate("10 XYZ in PLN", rates))
        assertNull(CalcEngine.evaluate("hello", rates))
    }
}

class CastCurrencyTest {
    @Test fun searchConvertsCurrencies() {
        val rates = mapOf("USD" to 1.25, "PLN" to 5.0, "EUR" to 1.0)
        val calc = CommandEngine.search("100 PLN in USD", emptyList(), emptyList(), emptyList(), includeWeb = false, rates = rates)
            .filterIsInstance<CastResult.Calculation>().single()
        assertEquals("25 USD", calc.answer)
        // A bare amount isn't a calculation.
        assertEquals(0, CommandEngine.search("15 USD", emptyList(), emptyList(), emptyList(), includeWeb = false, rates = rates)
            .filterIsInstance<CastResult.Calculation>().size)
    }
}
