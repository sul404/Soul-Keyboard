package com.example.myapplication.calculator

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Bounded, local expression parser. Each term is a constant plus one linear coefficient. */
internal object InlineCalculator {
    const val CONTEXT_LIMIT = 74
    private val precision = MathContext(28, RoundingMode.HALF_EVEN)
    private val displayPrecision = MathContext(12, RoundingMode.HALF_EVEN)
    private val hundred = BigDecimal("100")
    private val solved = Regex("[xy]=[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)")

    data class Formula(val left: String, val right: String) {
        val text get() = left + right
    }

    data class Result(val display: String, val insertion: String)

    fun atCursor(before: String, after: String): Formula? {
        val left = before.takeLastWhile { !it.isWhitespace() }
        val right = after.takeWhile { !it.isWhitespace() }
        if (left.isEmpty() || left.length + right.length > CONTEXT_LIMIT - 2) return null
        val formula = Formula(left, right)
        return formula.takeIf { it.text.all { ch -> normalized(ch) != null } }
    }

    fun evaluate(raw: String): Result? {
        if (raw.length !in 2..(CONTEXT_LIMIT - 2)) return null
        val input = buildString(raw.length) { for (ch in raw) append(normalized(ch) ?: return null) }
        if (input.none { it in "+-*/%(=" } ||
            input.none { it in '0'..'9' } || solved.matches(input)) return null
        return try {
            val parser = Parser(input)
            val left = parser.expression()
            if (parser.take('=')) {
                if (parser.ended()) {
                    require(parser.variable == null && parser.usedOperation)
                    val value = formatted(left.constant)
                    Result(value, value)
                } else {
                    val right = parser.expression()
                    val variable = parser.variable ?: return null
                    require(parser.ended())
                    val coefficient = left.coefficient.subtract(right.coefficient, precision)
                    val answer = right.constant.subtract(left.constant, precision).divide(coefficient, precision)
                    val value = "$variable=${formatted(answer)}"
                    Result(value, " $value")
                }
            } else {
                require(parser.ended() && parser.variable == null && parser.usedOperation)
                val value = formatted(left.constant)
                Result(value, "=$value")
            }
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: ArithmeticException) {
            null
        }
    }

    private fun formatted(value: BigDecimal): String {
        val rounded = value.round(displayPrecision).stripTrailingZeros()
        val plain = rounded.toPlainString()
        return if (plain.length <= 15) plain else rounded.toEngineeringString()
    }

    private fun normalized(ch: Char): Char? = when (ch) {
        in '0'..'9', '+', '-', '*', '/', '%', '(', ')', '=', '.', 'x', 'y' -> ch
        in '٠'..'٩' -> '0' + (ch - '٠')
        in '۰'..'۹' -> '0' + (ch - '۰')
        'X', 'Y' -> ch.lowercaseChar()
        '×' -> '*'
        '÷', '⁄', '∕' -> '/'
        '−' -> '-'
        '٪', '％' -> '%'
        '٫' -> '.'
        else -> null
    }

    private data class Linear(val constant: BigDecimal, val coefficient: BigDecimal = BigDecimal.ZERO) {
        fun plus(other: Linear) = Linear(constant.add(other.constant, precision), coefficient.add(other.coefficient, precision))
        fun negate() = Linear(constant.negate(), coefficient.negate())
        fun times(other: Linear): Linear {
            require(coefficient.signum() == 0 || other.coefficient.signum() == 0)
            return Linear(constant.multiply(other.constant, precision),
                constant.multiply(other.coefficient, precision).add(coefficient.multiply(other.constant, precision), precision))
        }
        fun divide(other: Linear): Linear {
            require(other.coefficient.signum() == 0)
            return Linear(constant.divide(other.constant, precision), coefficient.divide(other.constant, precision))
        }
    }

    private class Parser(private val input: String) {
        private var index = 0
        private var depth = 0
        var variable: Char? = null
            private set
        var usedOperation = false
            private set

        fun ended() = index == input.length
        private fun peek() = input.getOrNull(index)
        fun take(ch: Char): Boolean {
            if (peek() != ch) return false
            index++
            return true
        }

        fun expression(): Linear {
            var result = product()
            while (true) {
                val subtract = when {
                    take('+') -> false
                    take('-') -> true
                    else -> return result
                }
                usedOperation = true
                val term = product()
                result = result.plus(if (subtract) term.negate() else term)
            }
        }

        private fun product(): Linear {
            var result = unary()
            while (true) {
                val divide = when {
                    take('/') -> true
                    take('*') || peek() == '(' || peek() == 'x' || peek() == 'y' -> false
                    else -> return result
                }
                usedOperation = true
                val factor = unary()
                result = if (divide) result.divide(factor) else result.times(factor)
            }
        }

        private fun unary(): Linear {
            var negative = false
            while (true) {
                if (take('-')) negative = !negative
                else if (!take('+')) break
            }
            var value = atom()
            if (take('%')) {
                usedOperation = true
                value = value.divide(Linear(hundred))
            }
            return if (negative) value.negate() else value
        }

        private fun atom(): Linear {
            val ch = peek()
            if (ch == 'x' || ch == 'y') {
                require(variable == null || variable == ch)
                variable = ch
                index++
                return Linear(BigDecimal.ZERO, BigDecimal.ONE)
            }
            if (take('(')) {
                require(++depth <= 16)
                val value = expression()
                require(take(')'))
                depth--
                return value
            }
            val start = index
            while (peek()?.let { it in '0'..'9' } == true) index++
            if (take('.')) while (peek()?.let { it in '0'..'9' } == true) index++
            require(index > start)
            return Linear(input.substring(start, index).toBigDecimal(precision))
        }
    }
}
