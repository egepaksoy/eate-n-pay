package com.eatenpay.app.domain

/** Menüdeki bir satır: "250 gr Pirinç". */
data class MenuLine(
    val id: Long,
    val catalogId: String,
    val displayName: String,
    val amount: Double,
    val unit: MeasureUnit,
)

data class Menu(
    val id: Long,
    val name: String,
    val servings: Int,
    val lines: List<MenuLine>,
)

/** Bir malzemenin güncel fiyat bilgisi ([CatalogItem.basis] cinsinden). */
data class PriceInfo(
    val price: Double,
    val source: PriceSource,
    val detail: String = "",
    val updatedAt: Long = 0L,
)

enum class PriceSource(val label: String) {
    DEFAULT("Tahmini"), MARKET("Market"), MANUAL("Elle")
}

/** Marketten gelen tek bir ürün teklifi. */
data class Offer(
    val title: String,
    val market: String,
    val price: Double,
    val packAmount: Double,
    val packUnit: MeasureUnit,
)

enum class PriceStrategy(val label: String) { CHEAPEST("En ucuz"), MEDIAN("Ortalama (medyan)") }

object PriceAggregator {
    /** Teklifin, malzemenin fiyat birimine göre birim fiyatı (ör. ₺/kg). */
    fun unitPrice(offer: Offer, item: CatalogItem): Double? {
        val qty = Converter.toBasis(offer.packAmount, offer.packUnit, item.basis, item.physical) ?: return null
        if (qty <= 0 || offer.price <= 0) return null
        return offer.price / qty
    }

    /**
     * Teklifleri birim fiyata çevirir, aykırı değerleri ayıklar ve stratejiye göre tek fiyat döner.
     * Aykırı: medyanın 1/4'ünden az veya 4 katından fazla olanlar (yanlış paket bilgisi vb.).
     */
    fun aggregate(offers: List<Offer>, item: CatalogItem, strategy: PriceStrategy): Pair<Double, List<Offer>>? {
        val priced = offers.mapNotNull { o -> unitPrice(o, item)?.let { o to it } }
        if (priced.isEmpty()) return null
        val med = median(priced.map { it.second })
        val sane = priced.filter { it.second in (med / 4)..(med * 4) }.sortedBy { it.second }
        if (sane.isEmpty()) return null
        val value = when (strategy) {
            PriceStrategy.CHEAPEST -> sane.first().second
            PriceStrategy.MEDIAN -> median(sane.map { it.second })
        }
        return value to sane.map { it.first }
    }

    fun median(values: List<Double>): Double {
        val s = values.sorted()
        val n = s.size
        return if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2
    }
}

/** Paket bilgisini ürün adından okur: "Baldo Pirinç 2,5 Kg", "Ayçiçek Yağı 5 L", "Yumurta 30'lu". */
object PackParser {
    private val pack = Regex(
        "(\\d+(?:[.,]\\d+)?)\\s*(kg|gr|g|lt|l|ml|cl)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val multi = Regex("(\\d+)\\s*[x×*]\\s*(\\d+(?:[.,]\\d+)?)\\s*(kg|gr|g|lt|l|ml|cl)\\b", RegexOption.IGNORE_CASE)
    private val pieces = Regex("(\\d+)\\s*('?\\s*l[iıuü]|adet)\\b", RegexOption.IGNORE_CASE)

    fun parse(title: String): Pair<Double, MeasureUnit>? {
        val t = title.lowercase(TR)
        multi.find(t)?.let { m ->
            val count = m.groupValues[1].toDouble()
            val one = unitOf(m.groupValues[2], m.groupValues[3]) ?: return@let
            return one.first * count to one.second
        }
        pack.findAll(t).lastOrNull()?.let { m ->
            return unitOf(m.groupValues[1], m.groupValues[2])
        }
        pieces.find(t)?.let { m -> return m.groupValues[1].toDouble() to MeasureUnit.ADET }
        return null
    }

    /** API'nin "KG"/"GR"/"L"/"ML"/"ADET" gibi birim kodlarını çözer. */
    fun unitOf(amountRaw: String, unitRaw: String): Pair<Double, MeasureUnit>? {
        val a = amountRaw.replace(',', '.').toDoubleOrNull() ?: return null
        return when (unitRaw.trim().lowercase(TR)) {
            "kg", "kilogram" -> a to MeasureUnit.KILOGRAM
            "g", "gr", "gram" -> a to MeasureUnit.GRAM
            "l", "lt", "litre" -> a to MeasureUnit.LITER
            "ml" -> a to MeasureUnit.MILLILITER
            "cl" -> a * 10 to MeasureUnit.MILLILITER
            "adet", "ad", "piece" -> a to MeasureUnit.ADET
            else -> null
        }
    }
}

data class LineCost(val line: MenuLine, val quantityInBasis: Double?, val cost: Double?)

data class MenuCost(val lines: List<LineCost>, val total: Double, val perServing: Double, val missing: Int)

object CostCalculator {
    fun calculate(
        menu: Menu,
        catalog: Map<String, CatalogItem>,
        prices: Map<String, PriceInfo>,
    ): MenuCost {
        val costs = menu.lines.map { line ->
            val item = catalog[line.catalogId]
            if (item == null) {
                LineCost(line, null, null)
            } else {
                val qty = Converter.toBasis(line.amount, line.unit, item.basis, item.physical)
                val price = prices[item.id]?.price ?: item.defaultPrice
                LineCost(line, qty, if (qty != null && price > 0) qty * price else null)
            }
        }
        val total = costs.sumOf { it.cost ?: 0.0 }
        val servings = menu.servings.coerceAtLeast(1)
        return MenuCost(costs, total, total / servings, costs.count { it.cost == null })
    }
}
