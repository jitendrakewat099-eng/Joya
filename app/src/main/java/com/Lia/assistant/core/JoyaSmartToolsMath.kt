package com.Lia.assistant.core

import java.security.SecureRandom
import kotlin.math.roundToInt

enum class UnitConvertMode(val label: String, val fromUnit: String, val toUnit: String) {
    KM_TO_MI("km → mi", "km", "mi"),
    MI_TO_KM("mi → km", "mi", "km"),
    KG_TO_LB("kg → lb", "kg", "lb"),
    LB_TO_KG("lb → kg", "lb", "kg"),
    C_TO_F("°C → °F", "°C", "°F"),
    F_TO_C("°F → °C", "°F", "°C"),
    M_TO_FT("m → ft", "m", "ft"),
    FT_TO_M("ft → m", "ft", "m")
}

data class BillSplitResult(val totalWithTip: Double, val perPerson: Double)
data class DiscountResult(val savedAmount: Double, val finalPrice: Double)
data class GstResult(val gstAmount: Double, val totalAmount: Double)

object JoyaSmartToolsMath {
    private val secureRandom = SecureRandom()
    private const val LOWER = "abcdefghjkmnpqrstuvwxyz"
    private const val UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ"
    private const val DIGITS = "23456789"
    private const val SYMBOLS = "@#\$%&*!?+-"

    fun calculateBillSplit(total: Double, people: Int, tipPercent: Double = 0.0): BillSplitResult {
        val safeTotal = total.coerceAtLeast(0.0)
        val safePeople = people.coerceAtLeast(1)
        val safeTip = tipPercent.coerceIn(0.0, 100.0)
        val withTip = safeTotal * (1.0 + safeTip / 100.0)
        return BillSplitResult(
            totalWithTip = round2(withTip),
            perPerson = round2(withTip / safePeople)
        )
    }

    fun calculateDiscount(price: Double, discountPercent: Double): DiscountResult {
        val safePrice = price.coerceAtLeast(0.0)
        val safePct = discountPercent.coerceIn(0.0, 100.0)
        val saved = safePrice * (safePct / 100.0)
        return DiscountResult(
            savedAmount = round2(saved),
            finalPrice = round2(safePrice - saved)
        )
    }

    fun calculateGst(amount: Double, ratePercent: Double): GstResult {
        val safeAmount = amount.coerceAtLeast(0.0)
        val safeRate = ratePercent.coerceIn(0.0, 100.0)
        val gst = safeAmount * (safeRate / 100.0)
        return GstResult(
            gstAmount = round2(gst),
            totalAmount = round2(safeAmount + gst)
        )
    }

    fun calculateSimpleInterest(principal: Double, ratePercent: Double, years: Double): Double {
        val p = principal.coerceAtLeast(0.0)
        val r = ratePercent.coerceAtLeast(0.0)
        val t = years.coerceAtLeast(0.0)
        return round2((p * r * t) / 100.0)
    }

    fun convertUnit(value: Double, mode: UnitConvertMode): Double {
        val out = when (mode) {
            UnitConvertMode.KM_TO_MI -> value * 0.621371
            UnitConvertMode.MI_TO_KM -> value * 1.60934
            UnitConvertMode.KG_TO_LB -> value * 2.20462
            UnitConvertMode.LB_TO_KG -> value / 2.20462
            UnitConvertMode.C_TO_F -> (value * 9.0 / 5.0) + 32.0
            UnitConvertMode.F_TO_C -> (value - 32.0) * 5.0 / 9.0
            UnitConvertMode.M_TO_FT -> value * 3.28084
            UnitConvertMode.FT_TO_M -> value / 3.28084
        }
        return round2(out)
    }

    fun generatePassword(length: Int = 14, includeSymbols: Boolean = true): String {
        val safeLen = length.coerceIn(8, 32)
        val pool = LOWER + UPPER + DIGITS + if (includeSymbols) SYMBOLS else ""
        val chars = CharArray(safeLen)
        chars[0] = LOWER[secureRandom.nextInt(LOWER.length)]
        chars[1] = UPPER[secureRandom.nextInt(UPPER.length)]
        chars[2] = DIGITS[secureRandom.nextInt(DIGITS.length)]
        val start = if (includeSymbols) {
            chars[3] = SYMBOLS[secureRandom.nextInt(SYMBOLS.length)]
            4
        } else {
            3
        }
        for (i in start until safeLen) {
            chars[i] = pool[secureRandom.nextInt(pool.length)]
        }
        // Fisher-Yates shuffle
        for (i in chars.lastIndex downTo 1) {
            val j = secureRandom.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }
        return String(chars)
    }

    /**
     * Safe recursive-descent arithmetic evaluator supporting +, -, *, /, and parentheses.
     * Returns null for invalid input or division by zero.
     */
    fun evaluateExpression(raw: String): Double? {
        val expr = raw.replace("×", "*").replace("÷", "/").replace(" ", "")
        if (expr.isEmpty()) return null
        return runCatching {
            val parser = ExprParser(expr)
            val value = parser.parseExpression()
            if (!parser.isAtEnd() || value.isNaN() || value.isInfinite()) null else round2(value)
        }.getOrNull()
    }

    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0

    private class ExprParser(private val s: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= s.length

        fun parseExpression(): Double {
            var x = parseTerm()
            while (pos < s.length) {
                x = when (s[pos]) {
                    '+' -> { pos++; x + parseTerm() }
                    '-' -> { pos++; x - parseTerm() }
                    else -> return x
                }
            }
            return x
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (pos < s.length) {
                x = when (s[pos]) {
                    '*' -> { pos++; x * parseFactor() }
                    '/' -> {
                        pos++
                        val d = parseFactor()
                        if (d == 0.0) throw ArithmeticException("div0")
                        x / d
                    }
                    else -> return x
                }
            }
            return x
        }

        private fun parseFactor(): Double {
            if (pos >= s.length) throw IllegalArgumentException("eof")
            return when (val ch = s[pos]) {
                '+' -> { pos++; parseFactor() }
                '-' -> { pos++; -parseFactor() }
                '(' -> {
                    pos++
                    val inside = parseExpression()
                    if (pos >= s.length || s[pos] != ')') throw IllegalArgumentException("paren")
                    pos++
                    inside
                }
                else -> {
                    if (!ch.isDigit() && ch != '.') throw IllegalArgumentException("char")
                    val start = pos
                    var dots = 0
                    while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) {
                        if (s[pos] == '.') dots++
                        if (dots > 1) throw IllegalArgumentException("dot")
                        pos++
                    }
                    s.substring(start, pos).toDouble()
                }
            }
        }
    }
}
