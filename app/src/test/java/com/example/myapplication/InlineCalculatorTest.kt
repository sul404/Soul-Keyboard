package com.example.myapplication

import com.example.myapplication.calculator.InlineCalculator
import org.junit.Assert.*
import org.junit.Test

class InlineCalculatorTest {
    @Test fun arithmeticPreservesPrecedenceDecimalsAndAcceptedSymbols() {
        fun answer(value: String) = InlineCalculator.evaluate(value)?.display
        assertEquals(InlineCalculator.Result("25", "=25"), InlineCalculator.evaluate("5×5"))
        assertEquals(InlineCalculator.Result("25", "25"), InlineCalculator.evaluate("5×5="))
        assertEquals("16", answer("2(3+5)"))
        assertEquals("9", answer("(8÷2)+٥"))
        assertEquals("0.125", answer("١٢٫٥٪"))
        assertEquals("0.3", answer("0.1+0.2"))
        assertEquals("0.25", answer("1⁄4"))
    }

    @Test fun solvesSingleVariableWithoutOfferingDuplicateAlreadySolvedAnswers() {
        assertEquals(InlineCalculator.Result("x=4", " x=4"), InlineCalculator.evaluate("9=3x-3"))
        assertEquals("x=3", InlineCalculator.evaluate("9=3x")?.display)
        assertEquals("y=6", InlineCalculator.evaluate("y/3+1=3")?.display)
        assertEquals("x=0", InlineCalculator.evaluate("3x=0")?.display)
        assertEquals("x=-3", InlineCalculator.evaluate("9=-3x")?.display)
        listOf("x=3", "3xy=9", "x*x=9", "x=1/0", "x=x+1", "3x=3x", "x=2y").forEach { assertNull(it, InlineCalculator.evaluate(it)) }
    }

    @Test fun spacesAndOrdinaryTextDoNotProduceResultsAndTheCaretCanReturn() {
        listOf("52", "-52", "01234567890", "2026.12", "abc5×5", "5×", "5×5=25",
            "(3+5", "5× 5", "٤÷٠", "(23)", "5..0", "1+2$").forEach { assertNull(it, InlineCalculator.evaluate(it)) }
        assertNull(InlineCalculator.atCursor("5×5 ", ""))
        assertNull(InlineCalculator.atCursor("code5×5", ""))
        assertNull(InlineCalculator.atCursor("9".repeat(74), "+2"))
        val returned = InlineCalculator.atCursor("memo 5×", "5 next")
        assertEquals(InlineCalculator.Formula("5×", "5"), returned)
        assertEquals("25", InlineCalculator.evaluate(returned!!.text)?.display)
    }
}
