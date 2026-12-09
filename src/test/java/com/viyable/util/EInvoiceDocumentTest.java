package com.viyable.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A whole document as the portal takes it (ACCOUNTING_PLAN.md §20.17). The made-up GSTINs carry real check characters;
 * the faults are the ones prod's documents held on 2026-12-08 (§20.5).
 */
class EInvoiceDocumentTest {

    private static final String SELLER = "36AABCU9603R1ZO", BUYER = "36AAGCR4375J1ZZ", BUYER_KA = "29AAGCR4375J1ZU";

    private static EInvoiceDocument.Party seller() {
        return new EInvoiceDocument.Party(null, SELLER, "GN Tech Solutions Private Limited", "Plot 12, Road 3", null,
                "Hyderabad", "500081", "36");
    }

    private static EInvoiceDocument.Party buyer() {
        return new EInvoiceDocument.Party("Raitu Agro", BUYER, "Raitu Agro Private Limited", "4-5 Market Road", "Near the yard",
                "Hyderabad", "500086", "36");
    }

    private static EInvoiceDocument.Line tools() {
        return new EInvoiceDocument.Line("Garden spade", "820110", new BigDecimal("10"), "NOS", new BigDecimal("100.00"),
                new BigDecimal("950.00"), new BigDecimal("18"), new BigDecimal("85.50"), new BigDecimal("85.50"),
                BigDecimal.ZERO, new BigDecimal("1121.00"));
    }

    private static EInvoiceDocument.Line cocoPeat() {
        return new EInvoiceDocument.Line("Coco peat 5 kg", "530500", new BigDecimal("4"), "BAG", new BigDecimal("50.00"),
                new BigDecimal("200.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("200.00"));
    }

    private static EInvoiceDocument.Input invoice(List<EInvoiceDocument.Line> lines, String total, String roundOff) {
        return new EInvoiceDocument.Input(EInvoiceDocument.INVOICE, "GNTS/2627/000101", LocalDate.of(2026, 12, 8), seller(),
                buyer(), null, "36", lines, new BigDecimal("1150.00"), new BigDecimal("85.50"), new BigDecimal("85.50"),
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal(roundOff), new BigDecimal(total), null,
                EInvoiceRules.MIN_HSN_DIGITS);
    }

    private static EInvoiceDocument.Input good() {
        return invoice(List.of(tools(), cocoPeat()), "1321.00", "0.00");
    }

    @Test
    void aMixedInvoiceWithAZeroRateLinePasses_andIsSentInThePortalsNames() {
        assertEquals(List.of(), EInvoiceDocument.problems(good()));

        Map<String, Object> r = EInvoiceDocument.request(good());
        assertEquals("1.1", r.get("Version"));
        assertEquals(Map.of("TaxSch", "GST", "SupTyp", "B2B", "RegRev", "N", "IgstOnIntra", "N"), r.get("TranDtls"));
        assertEquals(Map.of("Typ", "INV", "No", "GNTS/2627/000101", "Dt", "08/12/2026"), r.get("DocDtls"));

        Map<?, ?> s = (Map<?, ?>) r.get("SellerDtls");
        assertEquals(SELLER, s.get("Gstin"));
        assertEquals(500081, s.get("Pin"));
        assertFalse(s.containsKey("Addr2"), "an optional text with nothing in it is left out, never sent empty");
        assertFalse(s.containsKey("Pos"));

        Map<?, ?> b = (Map<?, ?>) r.get("BuyerDtls");
        assertEquals("Raitu Agro Private Limited", b.get("LglNm"));
        assertEquals("36", b.get("Pos"));
        assertEquals("Near the yard", b.get("Addr2"));
        assertFalse(r.containsKey("ShipDtls"));
        assertFalse(r.containsKey("PrecDocDtls"));

        List<?> items = (List<?>) r.get("ItemList");
        Map<?, ?> first = (Map<?, ?>) items.get(0);
        assertEquals("1", first.get("SlNo"));
        assertEquals("N", first.get("IsServc"));
        assertEquals("NOS", first.get("Unit"));
        // 10 x 100 = 1000 gross, 950 taxable: the difference is the discount, so TotAmt - Discount = AssAmt exactly
        assertEquals(new BigDecimal("1000.00"), first.get("TotAmt"));
        assertEquals(new BigDecimal("50.00"), first.get("Discount"));
        assertEquals(new BigDecimal("950.00"), first.get("AssAmt"));
        Map<?, ?> second = (Map<?, ?>) items.get(1);
        assertEquals(0, BigDecimal.ZERO.compareTo((BigDecimal) second.get("GstRt")));
        assertFalse(second.containsKey("Discount"));

        Map<?, ?> v = (Map<?, ?>) r.get("ValDtls");
        assertEquals(new BigDecimal("1321.00"), v.get("TotInvVal"));
        assertFalse(v.containsKey("OthChrg"));
        assertFalse(v.containsKey("RndOffAmt"));
    }

    @Test
    void theSchemaVersionFollowsTheDocumentsDay_1point2FromTheFirstOfJanuary2027() {
        assertEquals("1.1", EInvoiceDocument.request(invoiceOn(LocalDate.of(2026, 12, 31))).get("Version"));
        assertEquals("1.2", EInvoiceDocument.request(invoiceOn(LocalDate.of(2027, 1, 1))).get("Version"));
        assertEquals("1.2", EInvoiceDocument.request(invoiceOn(LocalDate.of(2027, 4, 1))).get("Version"));
        assertEquals("1.1", EInvoiceDocument.version(null), "an undated document is refused anyway; it never says 1.2");
    }

    private static EInvoiceDocument.Input invoiceOn(LocalDate day) {
        EInvoiceDocument.Input in = good();
        return new EInvoiceDocument.Input(in.type(), in.number(), day, in.seller(), in.buyer(), in.shipTo(),
                in.placeOfSupply(), in.lines(), in.taxableTotal(), in.cgstTotal(), in.sgstTotal(), in.igstTotal(),
                in.otherCharges(), in.roundOff(), in.total(), in.preceding(), in.minHsnDigits());
    }

    @Test
    void aDocumentWithNoNumberYetIsJudgedOnEverythingElse() {
        EInvoiceDocument.Input unnumbered = good().numbered(null);
        assertEquals(List.of(), EInvoiceDocument.problems(unnumbered));
        assertEquals(List.of("Document number GNTS/2026-27/000055 has 19 characters; an e-invoice takes at most 16."),
                EInvoiceDocument.problems(good().numbered("GNTS/2026-27/000055")));
    }

    /** The scrap buyer of §20.5: the whole address typed in one line, no place, no pincode. */
    @Test
    void aBuyerWithNoPlaceOrPincodeIsNamedInTheSentence() {
        EInvoiceDocument.Party recycler = new EInvoiceDocument.Party("Recycler Company", BUYER, "Recycler Company",
                "Shed 4, Industrial Area, Hyderabad", null, null, null, "36");
        EInvoiceDocument.Input in = new EInvoiceDocument.Input(EInvoiceDocument.INVOICE, null, LocalDate.of(2026, 12, 8),
                seller(), recycler, null, "36", List.of(tools(), cocoPeat()), new BigDecimal("1150.00"),
                new BigDecimal("85.50"), new BigDecimal("85.50"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("1321.00"), null, 6);
        assertEquals(List.of("Recycler Company has no city or town.", "Recycler Company has no pincode."),
                EInvoiceDocument.problems(in));
    }

    @Test
    void aSkuAsHsn_aFourDigitCode_andGoodsWithNoUnitAreEachSaidPerLine() {
        EInvoiceDocument.Line sku = new EInvoiceDocument.Line("Coco peat 5 kg", "GNTS-CP-5KG", new BigDecimal("4"), null,
                new BigDecimal("50.00"), new BigDecimal("200.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("200.00"));
        EInvoiceDocument.Line four = new EInvoiceDocument.Line("Garden spade", "8201", new BigDecimal("10"), "NOS",
                new BigDecimal("100.00"), new BigDecimal("950.00"), new BigDecimal("18"), new BigDecimal("85.50"),
                new BigDecimal("85.50"), BigDecimal.ZERO, new BigDecimal("1121.00"));
        List<String> said = EInvoiceDocument.problems(invoice(List.of(four, sku), "1321.00", "0.00"));
        assertEquals(List.of(
                "Line 1 (Garden spade) has HSN/SAC 8201 with 4 digits; an e-invoice needs at least 6.",
                "Line 2 (Coco peat 5 kg) has \"GNTS-CP-5KG\" as its HSN/SAC, which is not a tariff code (digits only).",
                "Line 2 (Coco peat 5 kg) has no GST unit (UQC); goods need one."), said);
    }

    @Test
    void aServiceNeedsNoQuantityOrUnit() {
        EInvoiceDocument.Line freight = new EInvoiceDocument.Line("Installation", "998719", null, null, new BigDecimal("1321.00"),
                new BigDecimal("1119.49"), new BigDecimal("18"), new BigDecimal("100.75"), new BigDecimal("100.76"),
                BigDecimal.ZERO, new BigDecimal("1321.00"));
        EInvoiceDocument.Input in = invoice(List.of(freight), "1321.00", "0.00");
        assertEquals(List.of(), EInvoiceDocument.problems(in));
        Map<?, ?> item = (Map<?, ?>) ((List<?>) EInvoiceDocument.request(in).get("ItemList")).get(0);
        assertEquals("Y", item.get("IsServc"));
        assertFalse(item.containsKey("Qty"));
        assertFalse(item.containsKey("Unit"));
        assertEquals(item.get("AssAmt"), item.get("TotAmt"), "with no quantity the gross is the taxable value");
    }

    /** 3 x 33.33 = 99.99 against a taxable value of 100.00: the portal refuses a negative discount. */
    @Test
    void whereRoundingPutsTheGrossBelowTheTaxableValue_theGrossIsTheTaxableValue() {
        EInvoiceDocument.Line thirds = new EInvoiceDocument.Line("Seed tray", "392690", new BigDecimal("3"), "NOS",
                new BigDecimal("33.33"), new BigDecimal("100.00"), new BigDecimal("18"), new BigDecimal("9.00"),
                new BigDecimal("9.00"), BigDecimal.ZERO, new BigDecimal("118.00"));
        Map<?, ?> item = (Map<?, ?>) ((List<?>) EInvoiceDocument.request(invoice(List.of(thirds), "118.00", "0.00"))
                .get("ItemList")).get(0);
        assertEquals(new BigDecimal("100.00"), item.get("TotAmt"));
        assertEquals(new BigDecimal("100.00"), item.get("AssAmt"));
        assertFalse(item.containsKey("Discount"));
    }

    @Test
    void aBuyersStateMustBeItsGstinsState() {
        EInvoiceDocument.Party other = new EInvoiceDocument.Party("Raitu Agro", BUYER_KA, "Raitu Agro Private Limited",
                "4-5 Market Road", null, "Hyderabad", "500086", "36");
        EInvoiceDocument.Input in = new EInvoiceDocument.Input(EInvoiceDocument.INVOICE, null, LocalDate.of(2026, 12, 8),
                seller(), other, null, "36", List.of(tools(), cocoPeat()), new BigDecimal("1150.00"), new BigDecimal("85.50"),
                new BigDecimal("85.50"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1321.00"), null, 6);
        assertEquals(List.of("Raitu Agro is in state 36 by its address but its GSTIN (" + BUYER_KA + ") belongs to state 29."),
                EInvoiceDocument.problems(in));
    }

    @Test
    void aTotalThatIsNotItsPartsIsRefused_andRoundingWithinARupeeIsNot() {
        assertEquals(List.of(), EInvoiceDocument.problems(invoice(List.of(tools(), cocoPeat()), "1321.40", "0.40")));
        assertEquals(List.of("The document's total (1400.00) is not its lines, other charges and rounding added up (1321.00)."),
                EInvoiceDocument.problems(invoice(List.of(tools(), cocoPeat()), "1400.00", "0.00")));
    }

    /** TCS on a scrap sale is outside the GST value: it travels as the invoice's other charges. */
    @Test
    void tcsTravelsAsOtherCharges_andRoundOffWhenThereIsOne() {
        EInvoiceDocument.Input g = good();
        EInvoiceDocument.Input scrap = new EInvoiceDocument.Input(g.type(), g.number(), g.date(), g.seller(), g.buyer(), null,
                "36", g.lines(), g.taxableTotal(), g.cgstTotal(), g.sgstTotal(), g.igstTotal(), new BigDecimal("13.21"),
                new BigDecimal("-0.21"), new BigDecimal("1334.00"), null, 6);
        assertEquals(List.of(), EInvoiceDocument.problems(scrap));
        Map<?, ?> v = (Map<?, ?>) EInvoiceDocument.request(scrap).get("ValDtls");
        assertEquals(new BigDecimal("13.21"), v.get("OthChrg"));
        assertEquals(new BigDecimal("-0.21"), v.get("RndOffAmt"));
    }

    @Test
    void aNoteNamesItsInvoice_unlessThatNumberIsOneThePortalCannotTake() {
        EInvoiceDocument.Input g = good();
        EInvoiceDocument.Input note = new EInvoiceDocument.Input(EInvoiceDocument.CREDIT_NOTE, "CN/2627/000003", g.date(),
                g.seller(), g.buyer(), null, "36", g.lines(), g.taxableTotal(), g.cgstTotal(), g.sgstTotal(), g.igstTotal(),
                BigDecimal.ZERO, BigDecimal.ZERO, g.total(),
                new EInvoiceDocument.Preceding("GNTS/2627/000101", LocalDate.of(2026, 12, 1)), 6);
        assertEquals(List.of(), EInvoiceDocument.problems(note));
        assertEquals(List.of(Map.of("InvNo", "GNTS/2627/000101", "InvDt", "01/12/2026")),
                EInvoiceDocument.request(note).get("PrecDocDtls"));

        EInvoiceDocument.Input againstOld = new EInvoiceDocument.Input(EInvoiceDocument.CREDIT_NOTE, "CN/2627/000003",
                g.date(), g.seller(), g.buyer(), null, "36", g.lines(), g.taxableTotal(), g.cgstTotal(), g.sgstTotal(),
                g.igstTotal(), BigDecimal.ZERO, BigDecimal.ZERO, g.total(),
                new EInvoiceDocument.Preceding("GNTS/2026-27/000055", LocalDate.of(2026, 8, 14)), 6);
        assertEquals(List.of(), EInvoiceDocument.problems(againstOld), "the block is optional: an old number is no refusal");
        assertFalse(EInvoiceDocument.request(againstOld).containsKey("PrecDocDtls"));
        assertFalse(EInvoiceDocument.sendable(new EInvoiceDocument.Preceding("A", LocalDate.of(2026, 8, 14))),
                "a preceding number needs two characters");
    }

    @Test
    void goodsSentElsewhereCarryTheDeliveryAddress_underTheBuyersName() {
        EInvoiceDocument.Party site = new EInvoiceDocument.Party(null, null, null, "Farm gate 2, Shamirpet", null, "Medchal",
                "500078", "36");
        EInvoiceDocument.Input g = good();
        EInvoiceDocument.Input in = new EInvoiceDocument.Input(g.type(), g.number(), g.date(), g.seller(), g.buyer(), site,
                "36", g.lines(), g.taxableTotal(), g.cgstTotal(), g.sgstTotal(), g.igstTotal(), BigDecimal.ZERO,
                BigDecimal.ZERO, g.total(), null, 6);
        assertEquals(List.of(), EInvoiceDocument.problems(in));
        Map<?, ?> ship = (Map<?, ?>) EInvoiceDocument.request(in).get("ShipDtls");
        assertEquals("Raitu Agro Private Limited", ship.get("LglNm"));
        assertNull(ship.get("Gstin"));
        assertTrue(ship.containsKey("Pin"));
    }
}
