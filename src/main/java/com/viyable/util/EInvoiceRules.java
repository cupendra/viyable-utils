package com.viyable.util;

import java.util.regex.Pattern;

/**
 * <b>What the Invoice Registration Portal (IRP) refuses, said before it is asked</b> (ACCOUNTING_PLAN.md §20.2, §20.7).
 *
 * <p>An e-invoice is registered by sending the document to the IRP, which answers with an IRN or a refusal. A refusal
 * after the document has its number is expensive: the number is spent. So every rule the IRP publishes about a single
 * field is repeated here, and a firm's data is judged against it <b>before</b> a number is drawn (OMS) and ahead of
 * time on the readiness list (firmland). Each method returns the problem as a sentence, or null.
 *
 * <p><b>Where each rule comes from.</b> NIC's published schema for IRN generation (INV-01, API version 1.1) and its
 * validations, read 2026-12-08 at einv-apisandbox.nic.in/version1.03/generate-irn.html: the document-number shape, the
 * HSN lengths, the pincode range, the lengths of a legal name, an address line and a place, and the two characters no
 * text field may hold. ⚠ They are the IRP's rules, not GST's.
 *
 * <p>⚠ <b>Lower case in a document number is refused here although NIC's schema pattern lets it through.</b> NIC's own
 * page on the IRN says capitals only, and the two disagree; every number Firmland issues is in capitals, so the
 * stricter reading costs nothing and cannot be the wrong side of the disagreement.
 *
 * <p>⚠ <b>Passing here proves the SHAPE only.</b> Whether an HSN is on the IRP's list, a GSTIN is active on the
 * document's day or a pincode lies in the state is the IRP's to say, and it says so in its answer.
 *
 * <p>⚠ Pure rules on what is handed in: no list of codes, rates or states lives here (viyable-utils is never a data
 * store).
 */
public final class EInvoiceRules {

    private EInvoiceRules() {
    }

    /** The fewest HSN digits an e-invoice may carry from a firm that must issue them (turnover above ₹5 crore). */
    public static final int MIN_HSN_DIGITS = 6;

    /** 1–16 characters; capitals, digits, {@code /} and {@code -}; not starting with {@code 0}, {@code /} or {@code -}. */
    private static final Pattern DOCUMENT_NUMBER = Pattern.compile("[A-Z1-9][A-Z0-9/-]{0,15}");
    private static final Pattern DIGITS = Pattern.compile("[0-9]+");
    private static final Pattern PINCODE = Pattern.compile("[1-9][0-9]{5}");

    /**
     * A document number the IRP will register. Stricter than GST's own rule in two ways: no lower case, and the first
     * character is a capital letter or a digit other than 0.
     */
    public static String documentNumberProblem(String number) {
        if (FieldRules.blank(number)) {
            return "The document has no number.";
        }
        String n = number.trim();
        if (n.length() > DocumentNumberPattern.GST_MAX_LENGTH) {
            return "Document number " + n + " has " + n.length() + " characters; an e-invoice takes at most "
                    + DocumentNumberPattern.GST_MAX_LENGTH + ".";
        }
        if (!DOCUMENT_NUMBER.matcher(n).matches()) {
            return "Document number " + n + " cannot be registered as an e-invoice: it may hold capital letters, digits, "
                    + "/ and - only, and must start with a capital letter or a digit other than 0.";
        }
        return null;
    }

    /**
     * An HSN or SAC as an e-invoice carries it: digits only, 4, 6 or 8 of them, and at least {@code minDigits}
     * ({@link #MIN_HSN_DIGITS} for a firm that must e-invoice).
     */
    public static String hsnProblem(String hsn, int minDigits) {
        if (FieldRules.blank(hsn)) {
            return "has no HSN/SAC code";
        }
        String h = hsn.trim();
        if (!DIGITS.matcher(h).matches()) {
            return "has \"" + h + "\" as its HSN/SAC, which is not a tariff code (digits only)";
        }
        if (h.length() != 4 && h.length() != 6 && h.length() != 8) {
            return "has HSN/SAC " + h + ", which has " + h.length() + " digits; a code has 4, 6 or 8";
        }
        if (h.length() < minDigits) {
            return "has HSN/SAC " + h + " with " + h.length() + " digits; an e-invoice needs at least " + minDigits;
        }
        return null;
    }

    /** Whether a line is a service: its code is from chapter 99 (a SAC). Goods need a quantity and a unit; a service does not. */
    public static boolean isService(String hsn) {
        return hsn != null && hsn.trim().startsWith("99");
    }

    /** An Indian pincode: six digits, the first not 0. */
    public static String pincodeProblem(String pincode) {
        if (FieldRules.blank(pincode)) {
            return "has no pincode";
        }
        return PINCODE.matcher(pincode.trim()).matches() ? null
                : "has \"" + pincode.trim() + "\" as its pincode, which is not six digits";
    }

    /** A party's legal name: 3 to 100 characters. */
    public static String legalNameProblem(String name) {
        return lengthBetween(name, 3, 100, "legal name");
    }

    /** The first address line (building, street): 1 to 100 characters. */
    public static String addressLineProblem(String line) {
        return lengthBetween(line, 1, 100, "address");
    }

    /**
     * The place (city, town or village): 3 to 50 characters. (The schema lets a BUYER's place run to 100; 50 is the
     * seller's limit and is used for both, so one address is valid on either side of a document.)
     */
    public static String placeProblem(String place) {
        return lengthBetween(place, 3, 50, "city or town");
    }

    private static String lengthBetween(String value, int min, int max, String what) {
        if (FieldRules.blank(value)) {
            return "has no " + what;
        }
        if (value.indexOf('"') >= 0 || value.indexOf('\\') >= 0) {
            return "has " + a(what) + " holding a double quote or a backslash, which an e-invoice does not take";
        }
        int length = value.trim().length();
        if (length < min) {
            return "has " + a(what) + " of " + length + " characters; an e-invoice needs at least " + min;
        }
        if (length > max) {
            return "has " + a(what) + " of " + length + " characters; an e-invoice takes at most " + max;
        }
        return null;
    }

    private static String a(String what) {
        return ("aeiou".indexOf(what.charAt(0)) >= 0 ? "an " : "a ") + what;
    }
}
