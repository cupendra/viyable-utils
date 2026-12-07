package com.viyable.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The one definition of what a typed field may hold.
 *
 * <p>⚠ The proof that the BROWSER twin still agrees with these lives beside that file, in firmland's
 * {@code FieldRulesJsTest}: it runs {@code field-rules.js} under node and compares its answers with these, case by
 * case. A sentence changed here and not there is caught by that test, not by this one.
 */
class FieldRulesTest {

    /** ⚠ Blank is never a rule's business: required-ness is asked separately, and most fields are optional. */
    @Test
    void nothingTypedIsNothingToJudge() {
        assertNull(FieldRules.phoneProblem(null));
        assertNull(FieldRules.phoneProblem("  "));
        assertNull(FieldRules.emailProblem(""));
        assertNull(FieldRules.nameProblem(null, "a name"));
        assertNull(FieldRules.lengthProblem(null, 10, "The notes"));
        assertNull(FieldRules.moneyProblem(null, "The salary"));
    }

    /**
     * <b>⚠⚠ TEN DIGITS, AND NOTHING BUT DIGITS</b> (owner, 2026-09-18). The punctuation forms are refused rather than
     * quietly stripped: accepting "+91 99029 00119" and storing "9902900119" means the same number is held two ways
     * across the product, matching neither a search nor another record.
     */
    @Test
    void anHsnIsFourSixOrEightDigits() {
        assertNull(FieldRules.hsnProblem(null));
        assertNull(FieldRules.hsnProblem("0709"));
        assertNull(FieldRules.hsnProblem("070990"));
        assertNull(FieldRules.hsnProblem("07099010"));
        assertEquals("An HSN or SAC code is digits only.", FieldRules.hsnProblem("GNTS-SMS-01"));
        assertEquals("An HSN or SAC code is 4, 6 or 8 digits.", FieldRules.hsnProblem("123"));
        assertEquals("An HSN or SAC code is 4, 6 or 8 digits.", FieldRules.hsnProblem("07099"));
    }

    @Test
    void aphoneNumberIsTenBareDigits() {
        assertNull(FieldRules.phoneProblem("9902900119"));
        assertNull(FieldRules.phoneProblem("  9902900119  "), "trimmed before judging");

        assertEquals("A phone number is 10 digits.", FieldRules.phoneProblem("99029001"));
        assertEquals("A phone number is 10 digits.", FieldRules.phoneProblem("6754328123123123131321"));
        assertEquals("A phone number is digits only, with no spaces or symbols.",
                FieldRules.phoneProblem("+91 99029 00119"));
        assertEquals("A phone number is digits only, with no spaces or symbols.",
                FieldRules.phoneProblem("(990) 290-0119"));
    }

    @Test
    void anemailLooksLikeOneOrIsRefused() {
        assertNull(FieldRules.emailProblem("raghu@example.com"));
        assertNull(FieldRules.emailProblem("first.last+tag@sub.example.co.in"));
        assertEquals("That email address does not look right.",
                FieldRules.emailProblem("12309183012313123131!@#!@#!@#!@#"));
        assertEquals("That email address does not look right.", FieldRules.emailProblem("asha@example"));
        // ⚠ Owner's screenshot, 2026-09-18: this reached the form and was accepted by the looser pattern.
        assertEquals("That email address does not look right.", FieldRules.emailProblem("Ra@ra.c!@#!@#"));
    }

    /**
     * <b>⚠⚠ A NAME IS LETTERS AND THE PUNCTUATION NAMES CARRY</b> — not "contains a letter somewhere", which let
     * "Upendr a@!@3123123^&%&%&#$%" through the offer form (owner, 2026-09-18).
     */
    @Test
    void anameIsLettersInAnyScriptWithTheirPunctuation() {
        assertNull(FieldRules.nameProblem("Asha Rao", "a name"));
        assertNull(FieldRules.nameProblem("ಅಶಾ", "a name"), "any script — a name need not be English");
        assertNull(FieldRules.nameProblem("Dr. Rao", "a name"));
        assertNull(FieldRules.nameProblem("O'Brien", "a name"));
        assertNull(FieldRules.nameProblem("Jean-Luc", "a name"));

        assertEquals("That does not look like a name.", FieldRules.nameProblem("12345", "a name"));
        assertEquals("That does not look like a name.",
                FieldRules.nameProblem("Upendr a@!@3123123^&%&%&#$%", "a name"));
        assertEquals("That does not look like a name.", FieldRules.nameProblem("Asha 3", "a name"),
                "digits belong in no name");
        assertEquals("That does not look like a name.", FieldRules.nameProblem("'Asha", "a name"),
                "and it starts with a letter");
    }

    /** Ordinary typed text: wider than a name, still not anything. */
    @Test
    void atextFieldTakesThePunctuationItsContentCarries() {
        assertNull(FieldRules.textProblem("Sr. Engineer (Backend)", "The designation"));
        assertNull(FieldRules.textProblem("Hyderabad - Unit 2", "The work location"));
        assertNull(FieldRules.textProblem("Sales & Marketing", "The designation"));

        assertEquals("The designation can use letters, numbers and . , ' & ( ) / - only.",
                FieldRules.textProblem("Engineer @#$%^", "The designation"));
    }

    /** ⚠ The limit AND the length: "too long" about a 1,000-character note is not actionable. */
    @Test
    void alengthProblemSaysBothNumbers() {
        assertNull(FieldRules.lengthProblem("N".repeat(10), 10, "The notes"));
        assertEquals("The notes — the limit is 10 characters; this is 11.",
                FieldRules.lengthProblem("N".repeat(11), 10, "The notes"));
    }

    /**
     * <b>⚠⚠ THE PRECISION IS PART OF THE RULE.</b> A money figure lands in DECIMAL(15,2): more than thirteen whole
     * digits or more than two decimals is a database error at save time — a 500 naming no field — instead of a
     * sentence somebody can act on.
     */
    @Test
    void amoneyFigureFitsItsColumn() {
        assertNull(FieldRules.moneyProblem(new BigDecimal("40000.50"), "The salary"));
        assertNull(FieldRules.moneyProblem(new BigDecimal("9999999999999.99"), "The salary"), "the largest that fits");
        assertEquals("The salary cannot be negative.", FieldRules.moneyProblem(new BigDecimal("-1"), "The salary"));
        assertEquals("The salary has more than 2 decimal places.",
                FieldRules.moneyProblem(new BigDecimal("40000.123"), "The salary"));
        assertEquals("The salary is too large.",
                FieldRules.moneyProblem(new BigDecimal("10000000000000"), "The salary"));
    }

    @Test
    void collectKeepsOnlyTheProblemsThatExist() {
        List<String> problems = new ArrayList<>();
        FieldRules.collect(problems, null, "A problem.", null, "Another.");
        assertEquals(List.of("A problem.", "Another."), problems);
    }

    @org.junit.jupiter.api.Test
    void aBankAccountNumberIsNineToEighteenDigits() {
        org.junit.jupiter.api.Assertions.assertNull(FieldRules.bankAccountProblem("123456789"));
        org.junit.jupiter.api.Assertions.assertNull(FieldRules.bankAccountProblem("123456789012345678"));
        org.junit.jupiter.api.Assertions.assertNull(FieldRules.bankAccountProblem(""));
        org.junit.jupiter.api.Assertions.assertEquals("A bank account number is digits only.",
                FieldRules.bankAccountProblem("1234 5678 9012"));
        org.junit.jupiter.api.Assertions.assertEquals("A bank account number is 9 to 18 digits.",
                FieldRules.bankAccountProblem("12345678"));
        org.junit.jupiter.api.Assertions.assertEquals("A bank account number is 9 to 18 digits.",
                FieldRules.bankAccountProblem("1234567890123456789"));
    }

    @org.junit.jupiter.api.Test
    void anIfscIsFourLettersAZeroAndSixMore() {
        org.junit.jupiter.api.Assertions.assertNull(FieldRules.ifscProblem("HDFC0001234"));
        org.junit.jupiter.api.Assertions.assertNull(FieldRules.ifscProblem("SBIN0ABC123"));
        org.junit.jupiter.api.Assertions.assertNull(FieldRules.ifscProblem(" "));
        String sentence = "An IFSC is 11 characters: four capital letters, a zero, then six capital letters or digits.";
        org.junit.jupiter.api.Assertions.assertEquals(sentence, FieldRules.ifscProblem("hdfc0001234"));
        org.junit.jupiter.api.Assertions.assertEquals(sentence, FieldRules.ifscProblem("HDFC1001234"));
        org.junit.jupiter.api.Assertions.assertEquals(sentence, FieldRules.ifscProblem("HDFC000123"));
    }

    /** ACCOUNTING_PLAN.md §19.5 F1. 27AAPFU0939F1ZV is the worked example GSTN's own documents use. */
    @org.junit.jupiter.api.Test
    void aTcsRegistrationsGstinHasCWhereAnOrdinaryOneHasZ() {
        org.junit.jupiter.api.Assertions.assertNull(FieldRules.tcsGstinProblem("36AABCF1234A1CQ"), "GSTN's tool takes this one in Table 14");
        org.junit.jupiter.api.Assertions.assertNull(FieldRules.tcsGstinProblem(" 36AABCF1234A1CQ "));
        org.junit.jupiter.api.Assertions.assertNull(FieldRules.tcsGstinProblem(""));
        org.junit.jupiter.api.Assertions.assertNull(FieldRules.tcsGstinProblem(
                "36HYDF01234A1C" + FieldRules.gstinCheckCharacter("36HYDF01234A1C")), "built on a TAN");
        org.junit.jupiter.api.Assertions.assertEquals("That is an ordinary GSTIN. A TCS registration has its own, with C as the "
                + "fourteenth character, like 36AABCF1234A1CQ.", FieldRules.tcsGstinProblem("36AABCF1234A1ZF"),
                "the same business's ordinary registration: GSTN's tool refuses it in Table 14");
        org.junit.jupiter.api.Assertions.assertEquals("That GSTIN's last character does not match the rest, so one of its "
                + "characters is mistyped.", FieldRules.tcsGstinProblem("36AABCF1234A1CR"));
        String form = "That is not a TCS registration's GSTIN: 15 characters with C as the fourteenth, like 36AABCF1234A1CQ.";
        org.junit.jupiter.api.Assertions.assertEquals(form, FieldRules.tcsGstinProblem("36AABCF1234A1DQ"), "D is a TDS deductor's");
        org.junit.jupiter.api.Assertions.assertEquals(form, FieldRules.tcsGstinProblem("36AABCF1234A1C"));
        org.junit.jupiter.api.Assertions.assertEquals("A GSTIN takes capital letters A to Z and digits only.",
                FieldRules.tcsGstinProblem("36aabcf1234a1cq"));
        org.junit.jupiter.api.Assertions.assertNotNull(FieldRules.gstinProblem("36AABCF1234A1CQ"), "and it is not an ordinary GSTIN");
    }

    @Test
    void aGstinIsFifteenCharactersAndItsLastOneChecksTheRest() {
        org.junit.jupiter.api.Assertions.assertNull(FieldRules.gstinProblem("27AAPFU0939F1ZV"));
        org.junit.jupiter.api.Assertions.assertNull(FieldRules.gstinProblem("36AAGCG5678K1Z0"));
        org.junit.jupiter.api.Assertions.assertNull(FieldRules.gstinProblem(" 36AAGCG5678K1Z0 "));
        org.junit.jupiter.api.Assertions.assertNull(FieldRules.gstinProblem(" "));
        String mistyped = "That GSTIN's last character does not match the rest, so one of its characters is mistyped.";
        org.junit.jupiter.api.Assertions.assertEquals(mistyped, FieldRules.gstinProblem("27AAPFU0939F1ZU"), "the check character");
        org.junit.jupiter.api.Assertions.assertEquals(mistyped, FieldRules.gstinProblem("27AAPFU0938F1ZV"), "one digit of the PAN");
        org.junit.jupiter.api.Assertions.assertEquals(mistyped, FieldRules.gstinProblem("37AAGCG5678K1Z0"), "the state");
        String form = "That GSTIN is not in the right form: 15 characters, like 36AAGCG5678K1Z0.";
        org.junit.jupiter.api.Assertions.assertEquals(form, FieldRules.gstinProblem("36AAGCG5678K1Z"));
        org.junit.jupiter.api.Assertions.assertEquals(form, FieldRules.gstinProblem("36AAGCG5678K1Z00"));
        org.junit.jupiter.api.Assertions.assertEquals(form, FieldRules.gstinProblem("36AAGCG5678K1X0"), "the fourteenth is Z");
        org.junit.jupiter.api.Assertions.assertEquals(form, FieldRules.gstinProblem("AAGCG5678K1Z036"));
        String chars = "A GSTIN takes capital letters A to Z and digits only.";
        org.junit.jupiter.api.Assertions.assertEquals(chars, FieldRules.gstinProblem("36aagcg5678k1z0"));
        org.junit.jupiter.api.Assertions.assertEquals(chars, FieldRules.gstinProblem("36-AAGCG5678K-1Z0"));
    }

    /**
     * The firm's code in its document numbers (ACCOUNTING_PLAN.md §17.13.9). ⚠ The limit and the reserved codes are
     * handed in (data, from firmland's catalogue), never held by the rule.
     */
    @Test
    void aNumberCodeIsCapitalsAndDigitsFromALetterWithinTheLimitAndNoTypesCode() {
        java.util.Map<String, String> reserved = java.util.Map.of("CN", "Credit note", "SCR", "Scrap invoice");
        assertNull(FieldRules.numberCodeProblem(null, 4, reserved));
        assertNull(FieldRules.numberCodeProblem(" ", 4, reserved));
        assertNull(FieldRules.numberCodeProblem("GNTS", 4, reserved));
        assertNull(FieldRules.numberCodeProblem("AFX2", 4, reserved));
        assertNull(FieldRules.numberCodeProblem("G", 4, reserved));
        assertEquals("Your code takes capital letters A to Z and digits only.",
                FieldRules.numberCodeProblem("gnts", 4, reserved));
        assertEquals("Your code takes capital letters A to Z and digits only.",
                FieldRules.numberCodeProblem("G-1", 4, reserved));
        assertEquals("Your code starts with a letter.", FieldRules.numberCodeProblem("1ABC", 4, reserved));
        assertEquals("Your code is at most 4 characters, so every document number fits GST's limit of 16; this is 5.",
                FieldRules.numberCodeProblem("ABCDE", 4, reserved));
        assertEquals("CN is the code for a credit note, so a number carrying it would read as one. Choose another code.",
                FieldRules.numberCodeProblem("CN", 4, reserved));
        assertNull(FieldRules.numberCodeProblem("CN", 4, java.util.Map.of()));
    }
}
