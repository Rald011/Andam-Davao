package com.example.andamdavao

import com.example.andamdavao.utils.normalizePhone
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneUtilsTest {

    @Test
    fun keepsLeadingPlusAndDigits() {
        assertEquals("+639171234567", normalizePhone(" +63 917 123 4567 "))
        assertEquals("0822952387", normalizePhone("(082) 295-2387"))
        assertEquals("911", normalizePhone("911"))
    }

    @Test
    fun dropsEverythingElse() {
        assertEquals("", normalizePhone("+"))
        assertEquals("", normalizePhone("no digits"))
    }
}
