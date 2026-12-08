package com.eatenpay.app.data

import com.eatenpay.app.domain.MeasureUnit
import com.eatenpay.app.domain.Offer
import com.eatenpay.app.domain.PackParser
import com.eatenpay.app.domain.TR
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class ApiSettings(
    val endpoint: String = DEFAULT_ENDPOINT,
    val latitude: Double = 41.0082,   // İstanbul
    val longitude: Double = 28.9784,
    val distanceKm: Int = 5,
) {
    companion object {
        /** T.C. Ticaret Bakanlığı / TÜBİTAK "Market Fiyatı" servisi (marketfiyati.org.tr). */
        const val DEFAULT_ENDPOINT = "https://api.marketfiyati.org.tr/api/v2/search"
    }
}

/**
 * marketfiyati.org.tr arama servisine bağlanır. Bu servis BİM, A101, ŞOK, Migros,
 * CarrefourSA, Tarım Kredi vb. zincirlerin şube bazlı güncel raf fiyatlarını toplar.
 *
 * Yanıt beklenen biçim (alanlar eksik olabilir, savunmacı okunur):
 * { "content": [ { "title": "...", "refinedQuantityUnit": "KG", "refinedVolumeOrWeight": "1",
 *     "productDepotInfoList": [ { "price": 59.9, "marketAdi": "bim", "depotName": "..." } ] } ] }
 */
class MarketPriceApi {

    suspend fun search(keyword: String, settings: ApiSettings): List<Offer> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("keywords", keyword)
            put("pages", 0)
            put("size", 24)
            put("latitude", settings.latitude)
            put("longitude", settings.longitude)
            put("distance", settings.distanceKm)
        }
        val conn = (URL(settings.endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 20_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("Sunucu yanıtı: HTTP $code")
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parse(text)
        } finally {
            conn.disconnect()
        }
    }

    fun parse(json: String): List<Offer> {
        val root = JSONObject(json)
        val content: JSONArray = root.optJSONArray("content")
            ?: root.optJSONArray("products")
            ?: root.optJSONArray("data")
            ?: return emptyList()
        val out = mutableListOf<Offer>()
        for (i in 0 until content.length()) {
            val p = content.optJSONObject(i) ?: continue
            val title = p.optString("title").ifBlank { p.optString("name") }
            val pack = packOf(p, title) ?: continue
            val depots = p.optJSONArray("productDepotInfoList") ?: p.optJSONArray("depots")
            if (depots == null || depots.length() == 0) {
                val price = p.optDouble("price", Double.NaN)
                if (!price.isNaN()) out += Offer(title, p.optString("market", "?"), price, pack.first, pack.second)
                continue
            }
            // Aynı ürün için en ucuz şubeyi al
            var best: Offer? = null
            for (j in 0 until depots.length()) {
                val d = depots.optJSONObject(j) ?: continue
                val price = d.optDouble("price", Double.NaN)
                if (price.isNaN() || price <= 0) continue
                val market = d.optString("marketAdi").ifBlank { d.optString("depotName", "?") }
                if (best == null || price < best.price) {
                    best = Offer(title, market.uppercase(TR), price, pack.first, pack.second)
                }
            }
            best?.let { out += it }
        }
        return out
    }

    private fun packOf(p: JSONObject, title: String): Pair<Double, MeasureUnit>? {
        val unit = p.optString("refinedQuantityUnit")
        val amount = p.optString("refinedVolumeOrWeight")
        if (unit.isNotBlank() && amount.isNotBlank()) {
            PackParser.unitOf(amount, unit)?.let { return it }
        }
        return PackParser.parse(title)
    }
}
