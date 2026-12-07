package com.viyable.util;

import java.math.BigDecimal;
import java.util.List;
import java.util.regex.Pattern;

/**
 * <b>What a typed field may contain — one definition, for the server and the screens.</b>
 *
 * <p><b>⚠⚠ EVERY SCREEN AND EVERY ENDPOINT USES THIS, WITHOUT BEING ASKED</b> (owner, 2026-09-18). A new form validates
 * through it; a new endpoint refuses through it. Relax a rule only when the input genuinely needs it — a field that
 * really does take a 13-digit phone number, say — and then say so where the exception is made, rather than writing a
 * looser copy of the rule beside it.
 *
 * <p>⚠⚠ ITS TWIN IS {@code field-rules.js} — in firmland at {@code static/assets/js/field-rules.js}, and wherever else
 * a browser form applies these rules. THE TWO MUST SAY THE SAME THING, wording included. A form that refuses what the
 * endpoint accepts is a second opinion the person cannot appeal to; a form that accepts what the endpoint refuses turns
 * a typo into a failed save carrying a message from three layers down. When a rule changes here, change it there, and
 * the other way round. firmland's {@code FieldRulesJsTest} RUNS that file and compares its answers with these, case by
 * case — the check that makes the pairing real rather than a promise in a comment.
 *
 * <p><b>⚠ A RULE SPEAKS ONLY ABOUT A VALUE SOMEBODY SUPPLIED.</b> Every method treats null or blank as "nothing to
 * judge" and returns no problem. Whether a field is REQUIRED is the caller's question, asked separately — most of
 * these fields are optional, and a rule that also meant "required" would make them all mandatory by accident.
 *
 * <p>⚠ Each method returns the PROBLEM as a sentence, or null when there is none, so a caller collects them in the
 * order the person reads the form rather than throwing on the first.
 */
public final class FieldRules {

    private FieldRules() {
    }

    /**
     * ⚠ EXACTLY TEN DIGITS, AND NOTHING ELSE (owner, 2026-09-18). It was "7 to 15 digits, brackets and + allowed",
     * which let "+91 99029 00119" and a 15-digit number through and stored the punctuation as typed — so the same
     * number could be held two ways and match neither a search nor another record. All five people in production
     * already have ten bare digits.
     */
    public static final int PHONE_DIGITS = 10;

    /**
     * ⚠ Still not a grammar — an address is proved by SENDING to it — but the characters are pinned: a local part, an
     * at, a domain with a dot and a two-letter-or-longer ending. "Ra@ra.c!@#!@#" used to pass.
     */
    private static final Pattern EMAIL =
            Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}");

    /**
     * <b>⚠⚠ A NAME IS LETTERS, and the punctuation names really carry</b> (owner, 2026-09-18: the form accepted
     * "Upendr a@!@3123123^&%&%&#$%"). Letters in ANY script, spaces, and {@code . ' -} for Dr. Rao, O'Brien and
     * Jean-Luc. Digits and symbols are refused: this is somebody's name, and it is printed on their offer.
     */
    private static final Pattern NAME = Pattern.compile("\\p{L}[\\p{L}\\p{M}\\s.'\\-]*");

    /**
     * Ordinary typed text — a job title, a place. Letters, digits, spaces and the punctuation those carry:
     * {@code Sr. Engineer (Backend)}, {@code Hyderabad - Unit 2}, {@code Sales & Marketing}.
     *
     * <p>⚠ Wider than a name on purpose, and still not "anything": @, #, $, ^, % and the rest belong in no job title
     * and are how a form becomes a place to paste junk.
     */
    private static final Pattern TEXT = Pattern.compile("[\\p{L}\\p{M}\\p{N}\\s.,'&()/\\-]+");

    private static final Pattern DIGITS_ONLY = Pattern.compile("\\d+");
    private static final Pattern IFSC = Pattern.compile("[A-Z]{4}0[A-Z0-9]{6}");

    public static boolean blank(String value) {
        return value == null || value.trim().isEmpty();
    }

    /** ⚠ {@code what} names the field as the person sees it, so a refusal says which box to look at. */
    public static String nameProblem(String value, String what) {
        if (blank(value)) {
            return null;
        }
        return NAME.matcher(value.trim()).matches() ? null : "That does not look like " + what + ".";
    }

    /**
     * Ordinary text: a designation, a work location, a label.
     *
     * <p>⚠ Every free-text field gets this unless it is genuinely prose (a note). A box that accepts anything is one
     * somebody eventually pastes a stack trace into, and it prints on a document afterwards.
     */
    public static String textProblem(String value, String what) {
        if (blank(value)) {
            return null;
        }
        return TEXT.matcher(value.trim()).matches()
                ? null
                : what + " can use letters, numbers and . , ' & ( ) / - only.";
    }

    public static String emailProblem(String value) {
        if (blank(value)) {
            return null;
        }
        return EMAIL.matcher(value.trim()).matches() ? null : "That email address does not look right.";
    }

    /**
     * ⚠ No stripping of spaces or brackets first: they are not allowed, so accepting them here and cleaning them up
     * silently would store one number in several shapes.
     */
    public static String phoneProblem(String value) {
        if (blank(value)) {
            return null;
        }
        String typed = value.trim();
        if (!DIGITS_ONLY.matcher(typed).matches()) {
            return "A phone number is digits only, with no spaces or symbols.";
        }
        return typed.length() == PHONE_DIGITS ? null : "A phone number is " + PHONE_DIGITS + " digits.";
    }

    /**
     * <b>An HSN or SAC code: 4, 6 or 8 digits</b> — the shapes GST notifies (CBIC 78/2020-CT: 4 digits up to ₹5 crore
     * turnover, 6 above, 8 on exports). It prints as the HSN column on every tax invoice, so an SKU typed here
     * (found 2026-11-03: {@code GNTS-SMS-01}) prints as a tariff code that does not exist.
     *
     * <p>⚠ Blank is no problem here: a B2C invoice from a firm under ₹5 crore may leave it out. Requiring it is the
     * caller's call.
     */
    public static String hsnProblem(String value) {
        if (blank(value)) {
            return null;
        }
        String typed = value.trim();
        if (!DIGITS_ONLY.matcher(typed).matches()) {
            return "An HSN or SAC code is digits only.";
        }
        int n = typed.length();
        return n == 4 || n == 6 || n == 8 ? null : "An HSN or SAC code is 4, 6 or 8 digits.";
    }

    /**
     * <b>An Indian bank account number: 9 to 18 digits</b>, the lengths the banks issue. Spaces are refused rather than
     * stripped, as for a phone number, so one account is never stored in two shapes.
     *
     * <p>⚠ Blank is no problem here: a firm may add the account before it has the number to hand.
     */
    public static String bankAccountProblem(String value) {
        if (blank(value)) {
            return null;
        }
        String typed = value.trim();
        if (!DIGITS_ONLY.matcher(typed).matches()) {
            return "A bank account number is digits only.";
        }
        return typed.length() >= 9 && typed.length() <= 18 ? null : "A bank account number is 9 to 18 digits.";
    }

    /**
     * <b>An IFSC: 11 characters — four capital letters, a zero, then six capital letters or digits</b> (RBI's format).
     * Capitals only, so one branch is never stored in two shapes. Blank is no problem here, as above.
     */
    public static String ifscProblem(String value) {
        if (blank(value)) {
            return null;
        }
        return IFSC.matcher(value.trim()).matches() ? null
                : "An IFSC is 11 characters: four capital letters, a zero, then six capital letters or digits.";
    }

    private static final Pattern GSTIN_CHARS = Pattern.compile("[A-Z0-9]+");
    /** 2 digits of state, the 10-character PAN, the entity character, Z, a check character. */
    private static final Pattern GSTIN = Pattern.compile("[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]");
    private static final String GSTIN_ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";

    /**
     * <b>A GSTIN: 15 characters, and its last one is a check character over the other fourteen</b> (ACCOUNTING_PLAN.md
     * §19.5 F1). Two digits of state, the ten-character PAN, an entity character, {@code Z}, the check character. Capitals
     * only, so one registration is never stored in two shapes.
     *
     * <p>⚠ THE CHECK CHARACTER IS WHAT CATCHES A TYPO. A GSTIN with one character wrong still has the right form; a tax
     * return naming it is refused by the portal weeks later. The check is GSTN's own: each of the first fourteen
     * characters is valued 0–35 ({@code 0-9A-Z}), weighted 1, 2, 1, 2 …, each product reduced to quotient + remainder
     * by 36 and summed; the check character is {@code (36 − sum mod 36) mod 36}.
     *
     * <p>⚠ It proves the number is well formed, never that it is registered or whose it is. Blank is no problem here.
     */
    public static String gstinProblem(String value) {
        if (blank(value)) {
            return null;
        }
        String typed = value.trim();
        if (!GSTIN_CHARS.matcher(typed).matches()) {
            return "A GSTIN takes capital letters A to Z and digits only.";
        }
        if (!GSTIN.matcher(typed).matches()) {
            return "That GSTIN is not in the right form: 15 characters, like 36AAGCG5678K1Z0.";
        }
        return typed.charAt(14) == gstinCheckCharacter(typed) ? null
                : "That GSTIN's last character does not match the rest, so one of its characters is mistyped.";
    }

    /** As {@link #GSTIN}, with {@code C} where an ordinary registration has {@code Z}; on the PAN, or on a TAN. */
    private static final Pattern TCS_GSTIN =
            Pattern.compile("[0-9]{2}([A-Z]{5}[0-9]{4}[A-Z]|[A-Z]{4}[0-9]{5}[A-Z])[1-9A-Z]C[0-9A-Z]");

    /**
     * <b>The GSTIN of a registration as a tax collector at source</b> (s.52: an e-commerce operator), ACCOUNTING_PLAN.md
     * §19.14: as a GSTIN, but its fourteenth character is {@code C}, not {@code Z}, and it may be built on a TAN.
     *
     * <p>⚠ A DIFFERENT REGISTRATION FROM THE SAME BUSINESS'S ORDINARY GSTIN, and the two are not interchangeable: GSTN's
     * offline tool V3.2.4 accepts a Table 14 row naming {@code 36AABCF1234A1CQ} and refuses the same row naming
     * {@code 36AABCF1234A1ZF} (tested 2026-12-07). So the ordinary form is refused here, in a sentence that says why.
     * Blank is no problem here.
     */
    public static String tcsGstinProblem(String value) {
        if (blank(value)) {
            return null;
        }
        String typed = value.trim();
        if (!GSTIN_CHARS.matcher(typed).matches()) {
            return "A GSTIN takes capital letters A to Z and digits only.";
        }
        if (GSTIN.matcher(typed).matches()) {
            return "That is an ordinary GSTIN. A TCS registration has its own, with C as the fourteenth character, like 36AABCF1234A1CQ.";
        }
        if (!TCS_GSTIN.matcher(typed).matches()) {
            return "That is not a TCS registration's GSTIN: 15 characters with C as the fourteenth, like 36AABCF1234A1CQ.";
        }
        return typed.charAt(14) == gstinCheckCharacter(typed) ? null
                : "That GSTIN's last character does not match the rest, so one of its characters is mistyped.";
    }

    /** The check character for a GSTIN's first fourteen characters (each one of {@code 0-9A-Z}). */
    static char gstinCheckCharacter(String gstin) {
        int sum = 0;
        for (int i = 0; i < 14; i++) {
            int product = GSTIN_ALPHABET.indexOf(gstin.charAt(i)) * (i % 2 == 0 ? 1 : 2);
            sum += product / 36 + product % 36;
        }
        return GSTIN_ALPHABET.charAt((36 - sum % 36) % 36);
    }

    private static final Pattern NUMBER_CODE_CHARS = Pattern.compile("[A-Z0-9]+");

    /**
     * <b>The firm's own code in its document numbers</b> ({@code GNTS} in {@code GNTS/2627/000005}),
     * ACCOUNTING_PLAN.md §17.13.7–9: capital letters and digits, starting with a letter, at most {@code maxLength}.
     * Capitals only, so one code is never stored in two shapes.
     *
     * <p>⚠⚠ NEITHER THE LIMIT NOR THE RESERVED CODES ARE HELD HERE — both are data (owner rule 2026-11-25: viyable-utils
     * is never a data store). {@code maxLength} is the smallest {@link DocumentNumberPattern#roomForFirmCode} over every
     * offered pattern, so no offered format can overflow 16 characters with any code this accepts; {@code reserved}
     * maps each document type's code to its name, from firmland's catalogue. A code equal to a type's code is refused
     * because an invoice numbered with it would read as that type ({@code CN/2627/000005} as a credit note).
     *
     * @param reserved document code → type name ("CN" → "Credit note"); may be empty, never null
     */
    public static String numberCodeProblem(String value, int maxLength, java.util.Map<String, String> reserved) {
        if (blank(value)) {
            return null;
        }
        String code = value.trim();
        if (!NUMBER_CODE_CHARS.matcher(code).matches()) {
            return "Your code takes capital letters A to Z and digits only.";
        }
        if (!Character.isLetter(code.charAt(0))) {
            return "Your code starts with a letter.";
        }
        if (code.length() > maxLength) {
            return "Your code is at most " + maxLength + " characters, so every document number fits GST's limit of "
                    + DocumentNumberPattern.GST_MAX_LENGTH + "; this is " + code.length() + ".";
        }
        String type = reserved.get(code);
        if (type != null) {
            return code + " is the code for a " + Character.toLowerCase(type.charAt(0)) + type.substring(1)
                    + ", so a number carrying it would read as one. Choose another code.";
        }
        return null;
    }

    /**
     * ⚠ Says the limit AND the length, because "too long" about a 1,000-character note is not actionable.
     *
     * <p>⚠ The sentence after the field's name is word-for-word the one field-rules.js shows under the box — the screen
     * cannot name the field it is already sitting under, and the server must, since its message arrives alone.
     */
    public static String lengthProblem(String value, int max, String what) {
        if (value == null || value.length() <= max) {
            return null;
        }
        return what + " — the limit is " + max + " characters; this is " + value.length() + ".";
    }

    /**
     * A money figure the column can actually hold.
     *
     * <p>⚠⚠ THE PRECISION IS PART OF THE RULE. These land in {@code DECIMAL(15,2)}: more than thirteen digits before
     * the point, or more than two after, is a database error at save time — a 500 that names no field — rather than
     * the sentence below.
     */
    public static String amountProblem(BigDecimal value, String what, int wholeDigits, int decimals) {
        if (value == null) {
            return null;
        }
        if (value.signum() < 0) {
            return what + " cannot be negative.";
        }
        if (value.scale() > decimals) {
            return what + " has more than " + decimals + " decimal places.";
        }
        if (value.precision() - value.scale() > wholeDigits) {
            return what + " is too large.";
        }
        return null;
    }

    /** The shape every {@code DECIMAL(15,2)} money column in this product takes. */
    public static String moneyProblem(BigDecimal value, String what) {
        return amountProblem(value, what, 13, 2);
    }

    /** ⚠ Adds only the problems that exist, so a caller can pass everything it has and read the list afterwards. */
    public static void collect(List<String> problems, String... found) {
        for (String problem : found) {
            if (problem != null) {
                problems.add(problem);
            }
        }
    }
}
