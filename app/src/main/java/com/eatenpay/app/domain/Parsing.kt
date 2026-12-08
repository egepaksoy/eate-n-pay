package com.eatenpay.app.domain

/** Serbest metinden çıkarılmış tek bir malzeme satırı. */
data class ParsedLine(val amount: Double, val unit: MeasureUnit, val name: String)

object IngredientMatcher {
    private fun containsWord(text: String, word: String): Boolean =
        Regex("(^|[^\\p{L}])" + Regex.escape(word) + "($|[^\\p{L}])").containsMatchIn(text)

    /**
     * Kullanıcının yazdığı isme en uygun katalog kaydını bulur.
     * Öncelik: birebir isim/takma ad > metin içinde geçen en uzun takma ad > kök eşleşmesi.
     */
    fun match(text: String, catalog: List<CatalogItem>): CatalogItem? {
        val t = text.trNorm()
        if (t.isEmpty()) return null
        catalog.firstOrNull { c -> c.name.trNorm() == t || c.aliases.any { it.trNorm() == t } }?.let { return it }

        var best: CatalogItem? = null
        var bestLen = 0
        for (c in catalog) {
            for (a in c.aliases + c.name) {
                val an = a.trNorm()
                if (an.length > bestLen && containsWord(t, an)) {
                    best = c; bestLen = an.length
                }
            }
        }
        if (best != null) return best

        // Türkçe ek almış kelimeler için kök eşleşmesi: "pirincin" -> "pirinç"
        if (t.length >= 4) {
            for (c in catalog) {
                for (a in c.aliases + c.name) {
                    val an = a.trNorm()
                    if (an.length >= 4 && t.startsWith(an.dropLast(1))) return c
                }
            }
        }
        return null
    }
}

object QuickParser {
    private val numberWords = mapOf(
        "yarım" to 0.5, "çeyrek" to 0.25, "bir" to 1.0, "iki" to 2.0, "üç" to 3.0,
        "dört" to 4.0, "beş" to 5.0, "altı" to 6.0, "yedi" to 7.0, "sekiz" to 8.0,
        "dokuz" to 9.0, "on" to 10.0, "buçuk" to 0.5,
    )

    private val numberRegex = Regex("^(\\d+(?:[.,]\\d+)?(?:/\\d+)?)")

    /** "250 gr pirinç, 1 su bardağı süt\n2 yemek kaşığı yağ" gibi metni satırlara böler ve çözer. */
    fun parse(text: String): List<ParsedLine> =
        text.split(Regex("\\n|;|(?<!\\d),|,(?!\\d)|\\s+ve\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { parseLine(it) }

    fun parseLine(line: String): ParsedLine? {
        var s = line.trNorm().trimEnd('.')
        if (s.isEmpty()) return null

        var amount: Double? = null
        var unit: MeasureUnit? = null

        // Miktar önde mi? ("250 gr pirinç") yoksa sonda mı? ("pirinç 250 gr")
        val leading = readAmountAndUnit(s)
        if (leading != null) {
            amount = leading.first; unit = leading.second; s = leading.third
        } else {
            val m = Regex("^(.*?)\\s+(\\d[\\d.,/]*\\s*.*)$").find(s)
            if (m != null) {
                val tail = readAmountAndUnit(m.groupValues[2])
                if (tail != null && tail.third.isEmpty()) {
                    amount = tail.first; unit = tail.second; s = m.groupValues[1]
                }
            }
        }
        val name = s.trim().trim(',', '-', ':').trim()
        if (name.isEmpty()) return null
        val a = amount ?: 1.0
        val u = unit ?: if (amount != null && amount >= 20) MeasureUnit.GRAM else MeasureUnit.ADET
        return ParsedLine(a, u, name)
    }

    /** Baştaki sayı + birimi okur. Dönüş: (miktar, birim|null, kalan metin). */
    private fun readAmountAndUnit(input: String): Triple<Double, MeasureUnit?, String>? {
        var s = input.trim()
        var amount: Double? = null

        val m = numberRegex.find(s)
        if (m != null) {
            amount = parseNumber(m.groupValues[1])
            s = s.substring(m.value.length).trim()
        } else {
            val first = s.substringBefore(' ')
            numberWords[first]?.takeIf { first != "buçuk" }?.let {
                amount = it; s = s.removePrefix(first).trim()
            }
        }
        if (amount == null) return null
        // "1 buçuk", "bir buçuk"
        if (s.startsWith("buçuk")) {
            amount = amount!! + 0.5; s = s.removePrefix("buçuk").trim()
        }

        var unit: MeasureUnit? = null
        for ((alias, u) in MeasureUnit.aliasTable) {
            if (s == alias || s.startsWith("$alias ")) {
                unit = u; s = s.removePrefix(alias).trim(); break
            }
        }
        // "250gr" gibi bitişik yazım numberRegex sonrası "gr pirinç" olarak kalır, yukarıda yakalanır.
        if (s.startsWith("buçuk")) {
            amount = amount!! + 0.5; s = s.removePrefix("buçuk").trim()
        }
        return Triple(amount!!, unit, s)
    }

    private fun parseNumber(raw: String): Double? {
        if (raw.contains('/')) {
            val (a, b) = raw.split('/').map { it.replace(',', '.').toDoubleOrNull() }
            return if (a != null && b != null && b != 0.0) a / b else null
        }
        return raw.replace(',', '.').toDoubleOrNull()
    }
}
