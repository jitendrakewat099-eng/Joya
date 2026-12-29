package com.Lia.assistant

import com.Lia.assistant.core.JoyaSmartToolsMath
import com.Lia.assistant.core.UnitConvertMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JoyaSmartToolsMathTest {

    @Test
    fun calculatorHandlesPrecedenceParenthesesAndDivisionByZero() {
        assertEquals(160.0, JoyaSmartToolsMath.evaluateExpression("(250 + 150) * 2 / 5")!!, 0.01)
        assertEquals(14.0, JoyaSmartToolsMath.evaluateExpression("2 + 3 * 4")!!, 0.01)
        assertNull(JoyaSmartToolsMath.evaluateExpression("10 / 0"))
        assertNull(JoyaSmartToolsMath.evaluateExpression("abc"))
    }

    @Test
    fun billSplitDiscountGstAndUnitConvertAreAccurate() {
        val split = JoyaSmartToolsMath.calculateBillSplit(1000.0, 4, tipPercent = 10.0)
        assertEquals(1100.0, split.totalWithTip, 0.01)
        assertEquals(275.0, split.perPerson, 0.01)

        val disc = JoyaSmartToolsMath.calculateDiscount(500.0, 20.0)
        assertEquals(100.0, disc.savedAmount, 0.01)
        assertEquals(400.0, disc.finalPrice, 0.01)

        val gst = JoyaSmartToolsMath.calculateGst(1000.0, 18.0)
        assertEquals(180.0, gst.gstAmount, 0.01)
        assertEquals(1180.0, gst.totalAmount, 0.01)

        assertEquals(212.0, JoyaSmartToolsMath.convertUnit(100.0, UnitConvertMode.C_TO_F), 0.01)
        assertEquals(6.21, JoyaSmartToolsMath.convertUnit(10.0, UnitConvertMode.KM_TO_MI), 0.01)
    }

    @Test
    fun passwordGeneratorReturnsStrongRequestedLength() {
        val pwd = JoyaSmartToolsMath.generatePassword(length = 16, includeSymbols = true)
        assertNotNull(pwd)
        assertEquals(16, pwd.length)
        assertTrue(pwd.any { it.isLowerCase() })
        assertTrue(pwd.any { it.isUpperCase() })
        assertTrue(pwd.any { it.isDigit() })
    }
}
