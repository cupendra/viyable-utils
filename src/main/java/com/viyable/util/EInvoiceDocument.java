package com.viyable.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * <b>One document as the Invoice Registration Portal takes it</b> (NIC's INV-01, schema version 1.1, and 1.2 for documents dated from 1 Jan 2027; ACCOUNTING_PLAN.md
 * §20.2, §20.17): the request, and what in the document the portal is sure to refuse, said before it is asked.
 *
 * <p>Pure: it works on the values handed in and holds nothing. The issuer (OMS for sales documents; the accounting
 * service for a self-invoice, later) reads its own frozen document into an {@link Input}; {@link #problems} judges it
 * with {@link EInvoiceRules}, and {@link #request} gives the body to send. The same input always gives the same body,
 * so what was judged is what is sent.
 *
 * <p><b>What it deliberately does not do</b> (said on the screens where it matters): exports, SEZ and deemed exports
 * (the supply type is always {@code B2B}), reverse charge (always {@code N}), cess, and the e-way bill.
 *
 * <p>⚠ <b>An optional text sent empty fails the portal's schema</b>, so nothing optional is ever put in blank: the key
 * is left out.
 *
 * <p>⚠ <b>A line's {@code TotAmt − Discount} must equal its {@code AssAmt} exactly.</b> The gross is quantity × price
 * and the discount is whatever separates that from the taxable value the document printed; where rounding would make
 * the discount negative, the gross is the taxable value and the discount is nothing.
 */
public final class EInvoiceDocument {

    private EInvoiceDocument() {
    }

    public static final String INVOICE = "INV";
    public static final String CREDIT_NOTE = "CRN";
    public static final String DEBIT_NOTE = "DBN";

    /**
     * The first day whose documents are sent as schema version 1.2 (Notification 05/2026-CT, para 67; ACCOUNTING_PLAN.md
     * §20.21 D7): the version becomes "1.2" and the supply-type list grows (RCMDOM, RCMIMP, SEZWPA, SEZWPNA). Nothing we
     * send changes shape: we send B2B only.
     */
    public static final LocalDate VERSION_1_2_FROM = LocalDate.of(2027, 1, 1);

    /**
     * The schema version for a document of {@code day}: "1.2" from {@link #VERSION_1_2_FROM}, else "1.1". It follows the
     * DOCUMENT's day (owner, §20.22), so a document's request does not change with the day it happens to be sent.
     */
    public static String version(LocalDate day) {
        return day != null && !day.isBefore(VERSION_1_2_FROM) ? "1.2" : "1.1";
    }

    /** The portal takes at most this many lines in one document. */
    public static final int MAX_LINES = 1000;

    private static final DateTimeFormatter PORTAL_DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT);
    private static final BigDecimal ROUND_OFF_LIMIT = new BigDecimal("99.99");
    private static final BigDecimal ONE_RUPEE = BigDecimal.ONE;

    /**
     * A party as the portal needs it.
     *
     * @param called       how a sentence names this party ("Raitu Agro"); the legal name when null
     * @param addressLine2 optional; sent only when it has at least three characters (the schema's minimum)
     * @param stateCode    two digits; for a registered party it must be its GSTIN's first two
     */
    public record Party(String called, String gstin, String legalName, String addressLine, String addressLine2,
                        String place, String pincode, String stateCode) {
    }

    /**
     * One line, with the figures the document printed.
     *
     * @param quantity null for a service that states none
     * @param taxable  the line's taxable value (after its share of any discount)
     * @param total    taxable + the three taxes
     */
    public record Line(String name, String hsn, BigDecimal quantity, String uqc, BigDecimal unitPrice,
                       BigDecimal taxable, BigDecimal ratePercent, BigDecimal cgst, BigDecimal sgst, BigDecimal igst,
                       BigDecimal total) {
    }

    /** The invoice a credit or debit note is against. Sent only when its number is one the portal takes here. */
    public record Preceding(String number, LocalDate date) {
    }

    /**
     * @param type          {@link #INVOICE}, {@link #CREDIT_NOTE} or {@link #DEBIT_NOTE}
     * @param number        null while the document has no number yet (judged before one is drawn)
     * @param date          the document's day, in the firm's zone
     * @param shipTo        null when the goods go to the buyer's own address
     * @param placeOfSupply the two-digit state code
     * @param otherCharges  invoice-level charges outside the GST value (TCS under income tax on a scrap sale)
     * @param minHsnDigits  the fewest HSN digits this firm's lines may carry ({@link EInvoiceRules#MIN_HSN_DIGITS})
     */
    public record Input(String type, String number, LocalDate date, Party seller, Party buyer, Party shipTo,
                        String placeOfSupply, List<Line> lines, BigDecimal taxableTotal, BigDecimal cgstTotal,
                        BigDecimal sgstTotal, BigDecimal igstTotal, BigDecimal otherCharges, BigDecimal roundOff,
                        BigDecimal total, Preceding preceding, int minHsnDigits) {

        /** The same document, now numbered. */
        public Input numbered(String drawn) {
            return new Input(type, drawn, date, seller, buyer, shipTo, placeOfSupply, lines, taxableTotal, cgstTotal,
                    sgstTotal, igstTotal, otherCharges, roundOff, total, preceding, minHsnDigits);
        }
    }

    // ── the judgement ────────────────────────────────────────────────────────────────────────────────────────

    /**
     * What the portal is sure to refuse in {@code in}, as sentences in the order a person would put them right; empty
     * when nothing is. A document with no number yet is not judged on its number.
     */
    public static List<String> problems(Input in) {
        List<String> out = new ArrayList<>();
        if (in == null) {
            out.add("There is no document to register.");
            return out;
        }
        if (!INVOICE.equals(in.type()) && !CREDIT_NOTE.equals(in.type()) && !DEBIT_NOTE.equals(in.type())) {
            out.add("Only a tax invoice, a credit note or a debit note is registered as an e-invoice.");
        }
        if (in.number() != null) {
            add(out, EInvoiceRules.documentNumberProblem(in.number()));
        }
        if (in.date() == null) {
            out.add("The document has no date.");
        }
        party(out, "Your firm", in.seller(), true);
        party(out, in.buyer() == null ? "The buyer" : named(in.buyer(), "The buyer"), in.buyer(), true);
        if (in.shipTo() != null) {
            party(out, "The delivery address", in.shipTo(), false);
        }
        if (!stateCode(in.placeOfSupply())) {
            out.add("The document does not say its place of supply (the state the goods or service go to).");
        }
        lines(out, in);
        totals(out, in);
        return out;
    }

    private static void party(List<String> out, String called, Party p, boolean registered) {
        if (p == null) {
            out.add(called + " is not named on the document.");
            return;
        }
        if (registered) {
            if (FieldRules.blank(p.gstin())) {
                out.add(called + " has no GSTIN.");
            } else {
                String wrong = FieldRules.gstinProblem(p.gstin());
                if (wrong != null) {
                    out.add(called + ": " + wrong);
                }
            }
            sentence(out, called, EInvoiceRules.legalNameProblem(p.legalName()));
        }
        sentence(out, called, EInvoiceRules.addressLineProblem(p.addressLine()));
        sentence(out, called, EInvoiceRules.placeProblem(p.place()));
        sentence(out, called, EInvoiceRules.pincodeProblem(p.pincode()));
        if (!stateCode(p.stateCode())) {
            out.add(called + " has no state.");
        } else if (registered && !FieldRules.blank(p.gstin()) && p.gstin().trim().length() >= 2
                && !p.gstin().trim().startsWith(p.stateCode().trim())) {
            out.add(called + " is in state " + p.stateCode().trim() + " by its address but its GSTIN ("
                    + p.gstin().trim() + ") belongs to state " + p.gstin().trim().substring(0, 2) + ".");
        }
    }

    private static void lines(List<String> out, Input in) {
        List<Line> lines = in.lines();
        if (lines == null || lines.isEmpty()) {
            out.add("The document has no lines.");
            return;
        }
        if (lines.size() > MAX_LINES) {
            out.add("The document has " + lines.size() + " lines; an e-invoice takes at most " + MAX_LINES + ".");
        }
        for (int i = 0; i < lines.size(); i++) {
            Line l = lines.get(i);
            String called = "Line " + (i + 1) + (FieldRules.blank(l.name()) ? "" : " (" + l.name().trim() + ")");
            sentence(out, called, EInvoiceRules.hsnProblem(l.hsn(), in.minHsnDigits()));
            if (!EInvoiceRules.isService(l.hsn())) {
                if (l.quantity() == null || l.quantity().signum() <= 0) {
                    out.add(called + " has no quantity; goods need one.");
                }
                if (FieldRules.blank(l.uqc())) {
                    out.add(called + " has no GST unit (UQC); goods need one.");
                } else if (GstUqc.of(l.uqc()) == null) {
                    out.add(called + " has \"" + l.uqc().trim() + "\" as its unit, which is not one of GST's unit codes.");
                }
            }
            if (l.unitPrice() == null || l.unitPrice().signum() < 0) {
                out.add(called + " has no price.");
            }
            if (l.ratePercent() == null || l.ratePercent().signum() < 0) {
                out.add(called + " has no GST rate.");
            }
            if (l.name() != null && (l.name().indexOf('"') >= 0 || l.name().indexOf('\\') >= 0)) {
                out.add(called + " has a double quote or a backslash in its name, which an e-invoice does not take.");
            }
        }
    }

    private static void totals(List<String> out, Input in) {
        if (in.total() == null) {
            out.add("The document has no total.");
            return;
        }
        BigDecimal round = money(in.roundOff());
        if (round.abs().compareTo(ROUND_OFF_LIMIT) > 0) {
            out.add("The document is rounded by " + round.toPlainString() + "; an e-invoice takes at most 99.99 either way.");
        }
        if (in.lines() == null || in.lines().isEmpty()) {
            return;
        }
        BigDecimal sum = BigDecimal.ZERO;
        for (Line l : in.lines()) {
            sum = sum.add(money(l.total()));
        }
        BigDecimal expected = sum.add(money(in.otherCharges())).add(round);
        if (expected.subtract(money(in.total())).abs().compareTo(ONE_RUPEE) > 0) {
            out.add("The document's total (" + money(in.total()).toPlainString() + ") is not its lines, other charges and"
                    + " rounding added up (" + expected.toPlainString() + ").");
        }
    }

    // ── the request ──────────────────────────────────────────────────────────────────────────────────────────

    /** The body to send, in the portal's own names. Call it for a document {@link #problems} found nothing wrong with. */
    public static Map<String, Object> request(Input in) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("Version", version(in.date()));

        Map<String, Object> tran = new LinkedHashMap<>();
        tran.put("TaxSch", "GST");
        tran.put("SupTyp", "B2B");
        tran.put("RegRev", "N");
        tran.put("IgstOnIntra", "N");
        r.put("TranDtls", tran);

        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("Typ", in.type());
        doc.put("No", in.number() == null ? null : in.number().trim());
        doc.put("Dt", in.date() == null ? null : PORTAL_DAY.format(in.date()));
        r.put("DocDtls", doc);

        r.put("SellerDtls", party(in.seller(), null));
        r.put("BuyerDtls", party(in.buyer(), in.placeOfSupply()));
        if (in.shipTo() != null) {
            Map<String, Object> ship = party(in.shipTo(), null);
            if (FieldRules.blank(in.shipTo().legalName())) {
                ship.put("LglNm", in.buyer() == null ? null : text(in.buyer().legalName()));
            }
            r.put("ShipDtls", ship);
        }

        List<Map<String, Object>> items = new ArrayList<>();
        List<Line> lines = in.lines() == null ? List.of() : in.lines();
        for (int i = 0; i < lines.size(); i++) {
            items.add(item(i + 1, lines.get(i)));
        }
        r.put("ItemList", items);

        Map<String, Object> val = new LinkedHashMap<>();
        val.put("AssVal", money(in.taxableTotal()));
        val.put("CgstVal", money(in.cgstTotal()));
        val.put("SgstVal", money(in.sgstTotal()));
        val.put("IgstVal", money(in.igstTotal()));
        if (money(in.otherCharges()).signum() != 0) {
            val.put("OthChrg", money(in.otherCharges()));
        }
        if (money(in.roundOff()).signum() != 0) {
            val.put("RndOffAmt", money(in.roundOff()));
        }
        val.put("TotInvVal", money(in.total()));
        r.put("ValDtls", val);

        if (!INVOICE.equals(in.type()) && sendable(in.preceding())) {
            Map<String, Object> prec = new LinkedHashMap<>();
            prec.put("InvNo", in.preceding().number().trim());
            prec.put("InvDt", PORTAL_DAY.format(in.preceding().date()));
            r.put("PrecDocDtls", List.of(prec));
        }
        return r;
    }

    /**
     * Whether a note may name its invoice to the portal: the number has 2 to 16 characters in the portal's alphabet.
     * (An invoice numbered before the 16-character formats cannot be named; the block is optional, so it is left out.)
     */
    public static boolean sendable(Preceding p) {
        return p != null && p.date() != null && p.number() != null && p.number().trim().length() >= 2
                && EInvoiceRules.documentNumberProblem(p.number()) == null;
    }

    private static Map<String, Object> party(Party p, String placeOfSupply) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (p == null) {
            return m;
        }
        if (!FieldRules.blank(p.gstin())) {
            m.put("Gstin", p.gstin().trim().toUpperCase(Locale.ROOT));
        }
        if (!FieldRules.blank(p.legalName())) {
            m.put("LglNm", text(p.legalName()));
        }
        if (placeOfSupply != null) {
            m.put("Pos", placeOfSupply.trim());
        }
        m.put("Addr1", text(p.addressLine()));
        if (p.addressLine2() != null && p.addressLine2().trim().length() >= 3) {
            m.put("Addr2", cut(text(p.addressLine2()), 100));
        }
        m.put("Loc", text(p.place()));
        m.put("Pin", pin(p.pincode()));
        m.put("Stcd", p.stateCode() == null ? null : p.stateCode().trim());
        return m;
    }

    private static Map<String, Object> item(int no, Line l) {
        boolean service = EInvoiceRules.isService(l.hsn());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("SlNo", String.valueOf(no));
        if (l.name() != null && l.name().trim().length() >= 3) {
            m.put("PrdDesc", cut(text(l.name()), 300));
        }
        m.put("IsServc", service ? "Y" : "N");
        m.put("HsnCd", l.hsn() == null ? null : l.hsn().trim());
        boolean counted = l.quantity() != null && l.quantity().signum() > 0;
        if (counted) {
            m.put("Qty", l.quantity().setScale(3, RoundingMode.HALF_UP));
        }
        GstUqc unit = GstUqc.of(l.uqc());
        if (unit != null) {
            m.put("Unit", unit.code());
        }
        BigDecimal taxable = money(l.taxable());
        BigDecimal price = l.unitPrice() == null ? BigDecimal.ZERO : l.unitPrice().setScale(3, RoundingMode.HALF_UP);
        BigDecimal gross = counted ? l.quantity().multiply(price).setScale(2, RoundingMode.HALF_UP) : taxable;
        if (gross.compareTo(taxable) < 0) {
            gross = taxable;
        }
        m.put("UnitPrice", price);
        m.put("TotAmt", gross);
        if (gross.compareTo(taxable) > 0) {
            m.put("Discount", gross.subtract(taxable));
        }
        m.put("AssAmt", taxable);
        m.put("GstRt", l.ratePercent() == null ? BigDecimal.ZERO : l.ratePercent().setScale(3, RoundingMode.HALF_UP));
        m.put("IgstAmt", money(l.igst()));
        m.put("CgstAmt", money(l.cgst()));
        m.put("SgstAmt", money(l.sgst()));
        m.put("TotItemVal", money(l.total()));
        return m;
    }

    // ── small things ─────────────────────────────────────────────────────────────────────────────────────────

    private static String named(Party p, String otherwise) {
        if (!FieldRules.blank(p.called())) {
            return p.called().trim();
        }
        return FieldRules.blank(p.legalName()) ? otherwise : p.legalName().trim();
    }

    private static void sentence(List<String> out, String called, String problem) {
        if (problem != null) {
            out.add(called + " " + problem + ".");
        }
    }

    private static void add(List<String> out, String problem) {
        if (problem != null) {
            out.add(problem);
        }
    }

    private static boolean stateCode(String code) {
        return code != null && code.trim().matches("[0-9]{2}");
    }

    private static BigDecimal money(BigDecimal v) {
        return (v == null ? BigDecimal.ZERO : v).setScale(2, RoundingMode.HALF_UP);
    }

    private static String text(String v) {
        return v == null ? null : v.trim().replaceAll("\\s+", " ");
    }

    private static String cut(String v, int max) {
        return v == null || v.length() <= max ? v : v.substring(0, max);
    }

    private static Object pin(String pincode) {
        if (pincode == null) {
            return null;
        }
        try {
            return Integer.valueOf(pincode.trim());
        } catch (NumberFormatException notDigits) {
            return pincode.trim();
        }
    }
}
