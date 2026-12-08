package com.eatenpay.app.domain

import java.util.Locale

val TR: Locale = Locale.forLanguageTag("tr-TR")

fun String.trNorm(): String = this.trim().lowercase(TR).replace(Regex("\\s+"), " ")

/** Bir ölçünün türü: ağırlık, hacim veya adet. */
enum class Dimension { MASS, VOLUME, PIECE }

/**
 * Kullanıcının girebileceği ölçü birimleri.
 * [factor]: MASS için gram, VOLUME için mililitre, PIECE için adet karşılığı.
 */
enum class MeasureUnit(
    val label: String,
    val dimension: Dimension,
    val factor: Double,
    val aliases: List<String>,
) {
    GRAM("gr", Dimension.MASS, 1.0, listOf("g", "gr", "grm", "gram", "gramı", "gramlık")),
    KILOGRAM("kg", Dimension.MASS, 1000.0, listOf("kg", "kilo", "kilogram", "kiloluk")),
    MILLILITER("ml", Dimension.VOLUME, 1.0, listOf("ml", "mililitre", "mlt")),
    LITER("litre", Dimension.VOLUME, 1000.0, listOf("l", "lt", "litre", "litrelik")),
    SU_BARDAGI("su bardağı", Dimension.VOLUME, 200.0, listOf("su bardağı", "su bardak", "sb", "bardak", "bardağı")),
    CAY_BARDAGI("çay bardağı", Dimension.VOLUME, 100.0, listOf("çay bardağı", "çay bardak", "çb")),
    YEMEK_KASIGI("yemek kaşığı", Dimension.VOLUME, 15.0, listOf("yemek kaşığı", "yemek kaşık", "yk", "ykş")),
    TATLI_KASIGI("tatlı kaşığı", Dimension.VOLUME, 10.0, listOf("tatlı kaşığı", "tatlı kaşık", "tk")),
    CAY_KASIGI("çay kaşığı", Dimension.VOLUME, 5.0, listOf("çay kaşığı", "çay kaşık", "çk")),
    ADET("adet", Dimension.PIECE, 1.0, listOf("adet", "tane", "ad")),
    ;

    companion object {
        /** Uzun takma adlar önce denensin diye sıralı liste. */
        val aliasTable: List<Pair<String, MeasureUnit>> =
            entries.flatMap { u -> u.aliases.map { it to u } }.sortedByDescending { it.first.length }
    }
}

/** Fiyatın hangi birim üzerinden tutulduğu: ₺/kg, ₺/litre veya ₺/adet. */
enum class PriceBasis(val label: String) {
    KG("kg"), LITER("litre"), PIECE("adet")
}

/**
 * Bir malzemenin fiziksel özellikleri. Su bardağı/kaşık gibi hacim ölçülerinin
 * gramaja çevrilmesi için yoğunluk (g/ml), adet için tane ağırlığı (g) kullanılır.
 */
data class Physical(
    val densityGPerMl: Double = 1.0,
    val gramsPerPiece: Double? = null,
)

object Converter {
    /**
     * [amount] [unit] miktarını, malzemenin [basis] fiyat birimine çevirir.
     * Örn. 1 su bardağı pirinç (yoğunluk 0.9) -> 0.18 kg.
     * Çevrilemiyorsa (ör. adet bilgisi olmayan bir malzeme için "adet") null döner.
     */
    fun toBasis(amount: Double, unit: MeasureUnit, basis: PriceBasis, phys: Physical): Double? {
        val raw = amount * unit.factor
        val density = if (phys.densityGPerMl > 0) phys.densityGPerMl else 1.0
        // Önce grama çevir (her şeyin ortak paydası)
        val grams: Double? = when (unit.dimension) {
            Dimension.MASS -> raw
            Dimension.VOLUME -> raw * density
            Dimension.PIECE -> phys.gramsPerPiece?.let { raw * it }
        }
        return when (basis) {
            PriceBasis.KG -> grams?.div(1000.0)
            PriceBasis.LITER -> when (unit.dimension) {
                Dimension.VOLUME -> raw / 1000.0
                else -> grams?.let { it / density / 1000.0 }
            }
            PriceBasis.PIECE -> when (unit.dimension) {
                Dimension.PIECE -> raw
                else -> {
                    val gpp = phys.gramsPerPiece ?: return null
                    grams?.div(gpp)
                }
            }
        }
    }

    /** Gram karşılığı (bilgi amaçlı gösterim için). */
    fun toGrams(amount: Double, unit: MeasureUnit, phys: Physical): Double? =
        toBasis(amount, unit, PriceBasis.KG, phys)?.times(1000.0)
}

fun formatTl(v: Double): String = String.format(TR, "%,.2f ₺", v)

fun formatQty(v: Double): String =
    if (v == Math.floor(v) && v < 1e9) v.toLong().toString()
    else String.format(TR, "%.2f", v).trimEnd('0').trimEnd(',')
