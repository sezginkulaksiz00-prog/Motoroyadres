package com.motoroy.adres

import org.junit.Assert.*
import org.junit.Test

class ReceiptPrecisionUnitTest {
    @Test fun notesAreNotAddressEvenWhenTheyContainStreetsAndNumbers() {
        val p = ReceiptPrecision.parse("""
            Sipariş No: 1011
            Adres:
            Kemalpaşa Mahallesi 35. Sokak No: 12 Daire 4
            Serdivan Sakarya
            Not: 53. Sokak No: 99, kapıda arayın
            Telefon: 05551234567
        """.trimIndent())
        assertTrue(p.plausible)
        assertTrue(p.address.contains("35. Sokak"))
        assertTrue(p.address.contains("No: 12"))
        assertFalse(p.address.contains("99"))
        assertFalse(p.address.contains("53. Sokak"))
        assertTrue(p.deliveryInstructions.contains("53. Sokak"))
        assertFalse(ReceiptPrecision.streetOnlyQuery(p.address).contains("No:"))
        assertFalse(ReceiptPrecision.streetOnlyQuery(p.address).contains("Daire"))
    }
    @Test fun inlineNoteDoesNotChangeTheDoorNumber() {
        val p = ReceiptPrecision.parse("Adres: Cumhuriyet Mah. Atatürk Blv. No:9, Adapazarı, Sakarya  Tarif: Valilik arkası No: 41")
        assertTrue(p.plausible)
        assertTrue(p.address.contains("No:9"))
        assertFalse(p.address.contains("41"))
        assertTrue(p.deliveryInstructions.contains("Valilik"))
    }
    @Test fun noteOnlyReceiptDoesNotInventAnAddress() {
        val p = ReceiptPrecision.parse("Not: 35. Sk No:57\nTarif: Sokağın sonu")
        assertFalse(p.plausible)
        assertTrue(p.address.isBlank())
    }
    @Test fun missingNumberFallsBackToStreet() {
        val p = ReceiptPrecision.parse("Adres:\nArabacıalanı Mah. Şehitler Cd, Serdivan Sakarya\nNot: Dış kapı No:98")
        assertTrue(p.plausible)
        assertFalse(p.address.contains("98"))
        assertFalse(ReceiptPrecision.streetOnlyQuery(p.address).contains("98"))
    }
    @Test fun wrongDistrictCannotBeAcceptedAsSameDoor() {
        assertFalse(ReceiptPrecision.corroboratedDoor("35. Sokak No:12 Serdivan",
            "35. Sk No:12 Adapazarı"))
        assertTrue(ReceiptPrecision.corroboratedDoor("35. Sokak No:12 Serdivan",
            "35. Sk No:12 Serdivan"))
    }
}
