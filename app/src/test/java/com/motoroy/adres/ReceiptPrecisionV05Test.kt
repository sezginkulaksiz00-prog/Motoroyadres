package com.motoroy.adres

import org.junit.Assert.*
import org.junit.Test

/** Synthetic OCR fixture matching the structure of a noisy receipt; no real customer PII. */
class ReceiptPrecisionV05Test {
    @Test fun noisyReceiptFindsCorrectStreetDoorAndSeparatesCustomer() {
        val raw = """
            892,00 TL 5390001234: Ayşe DemirAyşe Demir Hillside Trio - Kampus 720,00 TL
            892,00 TL 5390001234: Ayşe DemirAyşe Demir Hillside Trio - Kampus 720,00 TL
            /menu 556,00 TL 844,00 TL 959. Sokak, No:Esentepe mh. 959 Sk. No:1
            Serdivan.Sakarya, Giris:1, 390,00 TL Plindan asagi inerken 3 villa yan yana ev
        """.trimIndent()
        val parsed = ReceiptPrecision.parse(raw)
        assertEquals("Esentepe Mahallesi, 959. Sokak, No:1, Serdivan, Sakarya", parsed.address)
        assertEquals("05390001234", parsed.phone)
        assertEquals("Ayşe Demir", parsed.customerName)
        assertTrue(parsed.deliveryInstructions.contains("villa"))
        assertFalse(parsed.address.contains("TL"))
        assertFalse(parsed.address.contains("Hillside"))
        assertFalse(parsed.address.contains("Giris"))
    }

    @Test fun noBuildingNumberDoesNotBorrowNumberFromNotes() {
        val p = ReceiptPrecision.parse("Adres: Esentepe Mah. 959 Sk., Serdivan Sakarya\nNot: 42. Sokak No:88, kapıda ara")
        assertTrue(p.plausible)
        assertFalse(p.address.contains("No:"))
        assertFalse(ReceiptPrecision.streetOnlyQuery(p.address).contains("88"))
    }

    @Test fun unlabelledNotesAreNotAddresses() {
        val p = ReceiptPrecision.parse("Not: 35. Sokak No:99\nTarif: apartmanın arkası")
        assertFalse(p.plausible)
        assertTrue(p.address.isBlank())
    }
}