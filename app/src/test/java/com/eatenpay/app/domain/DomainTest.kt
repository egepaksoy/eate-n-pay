package com.eatenpay.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DomainTest {
    private val catalog = DefaultCatalog.items
    private fun item(id: String) = catalog.first { it.id == id }

    @Test fun suBardagiPirincGrama() {
        // 1 su bardağı = 200 ml, pirinç yoğunluğu 0.9 -> 180 g
        assertEquals(0.18, Converter.toBasis(1.0, MeasureUnit.SU_BARDAGI, PriceBasis.KG, item("pirinc").physical)!!, 1e-9)
    }

    @Test fun gramYagLitreye() {
        // 92 g ayçiçek yağı = 100 ml = 0.1 L
        assertEquals(0.1, Converter.toBasis(92.0, MeasureUnit.GRAM, PriceBasis.LITER, item("aycicek").physical)!!, 1e-9)
        // 2 yemek kaşığı = 30 ml
        assertEquals(0.03, Converter.toBasis(2.0, MeasureUnit.YEMEK_KASIGI, PriceBasis.LITER, item("aycicek").physical)!!, 1e-9)
    }

    @Test fun adetCevirme() {
        assertEquals(0.18, Converter.toBasis(3.0, MeasureUnit.ADET, PriceBasis.KG, item("yumurta").physical)!!, 1e-9)
        assertNull(Converter.toBasis(3.0, MeasureUnit.ADET, PriceBasis.KG, item("pirinc").physical))
    }

    @Test fun hizliYazmaAyristirma() {
        val r = QuickParser.parse("250 gr pirinç, 200 gram tavuk\n2 yemek kaşığı sıvı yağ; yarım su bardağı süt, 1,5 kg patates ve 3 yumurta")
        assertEquals(6, r.size)
        assertEquals(ParsedLine(250.0, MeasureUnit.GRAM, "pirinç"), r[0])
        assertEquals(ParsedLine(200.0, MeasureUnit.GRAM, "tavuk"), r[1])
        assertEquals(ParsedLine(2.0, MeasureUnit.YEMEK_KASIGI, "sıvı yağ"), r[2])
        assertEquals(ParsedLine(0.5, MeasureUnit.SU_BARDAGI, "süt"), r[3])
        assertEquals(ParsedLine(1.5, MeasureUnit.KILOGRAM, "patates"), r[4])
        assertEquals(ParsedLine(3.0, MeasureUnit.ADET, "yumurta"), r[5])
    }

    @Test fun bitisikVeSondaMiktar() {
        assertEquals(ParsedLine(250.0, MeasureUnit.GRAM, "pirinç"), QuickParser.parseLine("250gr pirinç"))
        assertEquals(ParsedLine(200.0, MeasureUnit.GRAM, "tavuk göğüs"), QuickParser.parseLine("Tavuk göğüs 200 gr"))
        assertEquals(ParsedLine(1.5, MeasureUnit.SU_BARDAGI, "bulgur"), QuickParser.parseLine("1 buçuk su bardağı bulgur"))
    }

    @Test fun katalogEslesme() {
        assertEquals("pirinc", IngredientMatcher.match("pilav", catalog)?.id)
        assertEquals("tavuk_gogus", IngredientMatcher.match("tavuk", catalog)?.id)
        assertEquals("tavuk_but", IngredientMatcher.match("tavuk but", catalog)?.id)
        assertEquals("aycicek", IngredientMatcher.match("sıvı yağ", catalog)?.id)
        assertEquals("aycicek", IngredientMatcher.match("yağ", catalog)?.id)
        assertEquals("tereyagi", IngredientMatcher.match("tereyağı", catalog)?.id)
        assertEquals("zeytinyagi", IngredientMatcher.match("Zeytinyağı", catalog)?.id)
        assertEquals("salca", IngredientMatcher.match("domates salçası", catalog)?.id)
        assertNull(IngredientMatcher.match("ejder meyvesi", catalog))
    }

    @Test fun paketOkuma() {
        assertEquals(2.5 to MeasureUnit.KILOGRAM, PackParser.parse("Reis Baldo Pirinç 2,5 Kg"))
        assertEquals(5.0 to MeasureUnit.LITER, PackParser.parse("Yudum Ayçiçek Yağı 5 L"))
        assertEquals(30.0 to MeasureUnit.ADET, PackParser.parse("Yumurta 30'lu M"))
        assertEquals(1000.0 to MeasureUnit.GRAM, PackParser.parse("Makarna 4 x 250 g"))
    }

    @Test fun fiyatToplama() {
        val pirinc = item("pirinc")
        val offers = listOf(
            Offer("Baldo Pirinç", "BIM", 80.0, 1.0, MeasureUnit.KILOGRAM),      // 80/kg
            Offer("Baldo Pirinç", "A101", 220.0, 2.5, MeasureUnit.KILOGRAM),    // 88/kg
            Offer("Baldo Pirinç", "MIGROS", 50.0, 500.0, MeasureUnit.GRAM),     // 100/kg
            Offer("Hatalı", "X", 1.0, 1.0, MeasureUnit.KILOGRAM),               // aykırı, ayıklanmalı
        )
        val (min, _) = PriceAggregator.aggregate(offers, pirinc, PriceStrategy.CHEAPEST)!!
        val (med, used) = PriceAggregator.aggregate(offers, pirinc, PriceStrategy.MEDIAN)!!
        assertEquals(80.0, min, 1e-9)
        assertEquals(88.0, med, 1e-9)
        assertEquals(3, used.size)
    }

    @Test fun menuMaliyeti() {
        val menu = Menu(1, "Tavuklu pilav", 2, listOf(
            MenuLine(1, "pirinc", "Pirinç", 250.0, MeasureUnit.GRAM),
            MenuLine(2, "tavuk_gogus", "Tavuk", 200.0, MeasureUnit.GRAM),
            MenuLine(3, "aycicek", "Yağ", 2.0, MeasureUnit.YEMEK_KASIGI),
        ))
        val prices = mapOf(
            "pirinc" to PriceInfo(80.0, PriceSource.MARKET),
            "tavuk_gogus" to PriceInfo(250.0, PriceSource.MARKET),
            "aycicek" to PriceInfo(100.0, PriceSource.MARKET),
        )
        val c = CostCalculator.calculate(menu, catalog.associateBy { it.id }, prices)
        // 0.25*80 + 0.2*250 + 0.03*100 = 20 + 50 + 3 = 73
        assertEquals(73.0, c.total, 1e-9)
        assertEquals(36.5, c.perServing, 1e-9)
        assertNotNull(c.lines[2].cost)
    }
}
