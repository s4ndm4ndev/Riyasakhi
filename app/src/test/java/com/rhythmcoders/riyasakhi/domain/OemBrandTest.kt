package com.rhythmcoders.riyasakhi.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class OemBrandTest {
    private fun brand(m: String?) = OemBrand.fromManufacturer(m)

    @Test fun xiaomiFamily() {
        assertEquals(OemBrand.XIAOMI, brand("Xiaomi"))
        assertEquals(OemBrand.XIAOMI, brand("Redmi"))
        assertEquals(OemBrand.XIAOMI, brand("POCO"))
    }

    @Test fun otherBrands() {
        assertEquals(OemBrand.OPPO, brand("OPPO"))
        assertEquals(OemBrand.REALME, brand("realme"))
        assertEquals(OemBrand.VIVO, brand("vivo"))
        assertEquals(OemBrand.SAMSUNG, brand("samsung"))
        assertEquals(OemBrand.HUAWEI, brand("HUAWEI"))
        assertEquals(OemBrand.HUAWEI, brand("HONOR"))
    }

    @Test fun unknownAndMissing() {
        assertEquals(OemBrand.OTHER, brand("Google"))
        assertEquals(OemBrand.OTHER, brand(""))
        assertEquals(OemBrand.OTHER, brand(null))
    }
}
