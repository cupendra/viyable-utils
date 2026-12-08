package com.viyable.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The IRP's single-field rules (ACCOUNTING_PLAN.md §20.2), each with the value prod actually held on 2026-12-08. */
class EInvoiceRulesTest {

    @Test
    void theNumberFormatInUseSinceNovemberIsRegistrable() {
        assertNull(EInvoiceRules.documentNumberProblem("GNTS/2627/000006"));
        assertNull(EInvoiceRules.documentNumberProblem("CN/2627/000001"));
        assertNull(EInvoiceRules.documentNumberProblem("1"));
    }

    /** Every B2B document of August 2026 was numbered like this: 19 characters. */
    @Test
    void theOldLongNumbersAreRefusedWithTheirLength() {
        assertEquals("Document number GNTS/2026-27/000055 has 19 characters; an e-invoice takes at most 16.",
                EInvoiceRules.documentNumberProblem("GNTS/2026-27/000055"));
    }

    @Test
    void aNumberMayNotStartWithZeroSlashOrDash_norHoldLowerCase() {
        assertNotNull(EInvoiceRules.documentNumberProblem("0001"));
        assertNotNull(EInvoiceRules.documentNumberProblem("/A1"));
        assertNotNull(EInvoiceRules.documentNumberProblem("-A1"));
        assertNotNull(EInvoiceRules.documentNumberProblem("gnts/1"));
        assertNotNull(EInvoiceRules.documentNumberProblem("A 1"));
        assertEquals("The document has no number.", EInvoiceRules.documentNumberProblem(" "));
    }

    @Test
    void anHsnIsFourSixOrEightDigits_andSixAtLeastForAFirmThatMustEInvoice() {
        assertNull(EInvoiceRules.hsnProblem("820100", EInvoiceRules.MIN_HSN_DIGITS));
        assertNull(EInvoiceRules.hsnProblem("82010000", EInvoiceRules.MIN_HSN_DIGITS));
        assertNull(EInvoiceRules.hsnProblem("8201", 4));
        assertEquals("has HSN/SAC 8201 with 4 digits; an e-invoice needs at least 6",
                EInvoiceRules.hsnProblem("8201", EInvoiceRules.MIN_HSN_DIGITS));
        assertEquals("has HSN/SAC 82010, which has 5 digits; a code has 4, 6 or 8", EInvoiceRules.hsnProblem("82010", 4));
        assertEquals("has no HSN/SAC code", EInvoiceRules.hsnProblem(null, 4));
    }

    /** One product in prod carries its SKU where the HSN belongs. */
    @Test
    void aSkuIsNotATariffCode() {
        assertEquals("has \"GNTS-CP-5KG\" as its HSN/SAC, which is not a tariff code (digits only)",
                EInvoiceRules.hsnProblem("GNTS-CP-5KG", 4));
    }

    @Test
    void chapterNinetyNineIsAService() {
        assertTrue(EInvoiceRules.isService("998599"));
        assertFalse(EInvoiceRules.isService("8201"));
        assertFalse(EInvoiceRules.isService(null));
    }

    @Test
    void aPincodeIsSixDigitsNotStartingWithZero() {
        assertNull(EInvoiceRules.pincodeProblem("500086"));
        assertEquals("has no pincode", EInvoiceRules.pincodeProblem(null));
        assertNotNull(EInvoiceRules.pincodeProblem("050008"));
        assertNotNull(EInvoiceRules.pincodeProblem("50008"));
        assertNotNull(EInvoiceRules.pincodeProblem("5000861"));
    }

    @Test
    void namesAddressesAndPlacesHaveTheSchemasLengths() {
        assertNull(EInvoiceRules.legalNameProblem("Raitu Agro Private Limited"));
        assertEquals("has a legal name of 2 characters; an e-invoice needs at least 3", EInvoiceRules.legalNameProblem("RA"));
        assertEquals("has no legal name", EInvoiceRules.legalNameProblem(""));
        assertNull(EInvoiceRules.addressLineProblem("7"));
        assertEquals("has an address of 101 characters; an e-invoice takes at most 100",
                EInvoiceRules.addressLineProblem("x".repeat(101)));
        assertNull(EInvoiceRules.placeProblem("Hyderabad"));
        assertEquals("has no city or town", EInvoiceRules.placeProblem(null));
        assertNotNull(EInvoiceRules.placeProblem("x".repeat(51)));
    }

    @Test
    void noTextFieldTakesADoubleQuoteOrABackslash() {
        assertNotNull(EInvoiceRules.addressLineProblem("Plot 7 \"Sunrise\""));
        assertNotNull(EInvoiceRules.legalNameProblem("A\\B Traders"));
    }
}
