package com.eatenpay.app.data

import android.content.Context
import com.eatenpay.app.domain.CatalogItem
import com.eatenpay.app.domain.Menu
import com.eatenpay.app.domain.MenuLine
import com.eatenpay.app.domain.MeasureUnit
import com.eatenpay.app.domain.Physical
import com.eatenpay.app.domain.PriceBasis
import com.eatenpay.app.domain.PriceInfo
import com.eatenpay.app.domain.PriceSource
import com.eatenpay.app.domain.PriceStrategy
import org.json.JSONArray
import org.json.JSONObject

/** Basit, bağımlılıksız kalıcı depolama (SharedPreferences + JSON). */
class Storage(context: Context) {
    private val prefs = context.getSharedPreferences("eatenpay", Context.MODE_PRIVATE)

    // ---- Menüler ----
    fun loadMenus(): List<Menu> = readArray("menus").map { menuFrom(it) }

    fun saveMenus(menus: List<Menu>) =
        prefs.edit().putString("menus", JSONArray(menus.map { menuTo(it) }).toString()).apply()

    fun loadDraft(): Menu? = prefs.getString("draft", null)?.let { runCatching { menuFrom(JSONObject(it)) }.getOrNull() }

    fun saveDraft(menu: Menu) = prefs.edit().putString("draft", menuTo(menu).toString()).apply()

    // ---- Fiyatlar ----
    fun loadPrices(): Map<String, PriceInfo> {
        val o = prefs.getString("prices", null)?.let { JSONObject(it) } ?: return emptyMap()
        return o.keys().asSequence().associateWith { k ->
            val p = o.getJSONObject(k)
            PriceInfo(
                p.getDouble("price"),
                runCatching { PriceSource.valueOf(p.getString("source")) }.getOrDefault(PriceSource.MANUAL),
                p.optString("detail"),
                p.optLong("updatedAt"),
            )
        }
    }

    fun savePrices(prices: Map<String, PriceInfo>) {
        val o = JSONObject()
        prices.forEach { (k, v) ->
            o.put(k, JSONObject().put("price", v.price).put("source", v.source.name)
                .put("detail", v.detail).put("updatedAt", v.updatedAt))
        }
        prefs.edit().putString("prices", o.toString()).apply()
    }

    // ---- Kullanıcının eklediği / düzenlediği malzemeler ----
    fun loadCustomItems(): List<CatalogItem> = readArray("custom_items").map {
        CatalogItem(
            id = it.getString("id"),
            name = it.getString("name"),
            keyword = it.optString("keyword", it.getString("name")),
            basis = runCatching { PriceBasis.valueOf(it.getString("basis")) }.getOrDefault(PriceBasis.KG),
            physical = Physical(
                it.optDouble("density", 1.0),
                if (it.has("gpp")) it.getDouble("gpp") else null,
            ),
            defaultPrice = it.optDouble("defaultPrice", 0.0),
            aliases = it.optJSONArray("aliases")?.let { a -> (0 until a.length()).map { i -> a.getString(i) } } ?: emptyList(),
            custom = true,
        )
    }

    fun saveCustomItems(items: List<CatalogItem>) {
        val arr = JSONArray(items.map { c ->
            JSONObject().put("id", c.id).put("name", c.name).put("keyword", c.keyword)
                .put("basis", c.basis.name).put("density", c.physical.densityGPerMl)
                .put("defaultPrice", c.defaultPrice).put("aliases", JSONArray(c.aliases))
                .apply { c.physical.gramsPerPiece?.let { put("gpp", it) } }
        })
        prefs.edit().putString("custom_items", arr.toString()).apply()
    }

    // ---- Ayarlar ----
    fun loadApiSettings() = ApiSettings(
        endpoint = prefs.getString("endpoint", null) ?: ApiSettings.DEFAULT_ENDPOINT,
        latitude = prefs.getFloat("lat", 41.0082f).toDouble(),
        longitude = prefs.getFloat("lon", 28.9784f).toDouble(),
        distanceKm = prefs.getInt("dist", 5),
    )

    fun saveApiSettings(s: ApiSettings) = prefs.edit()
        .putString("endpoint", s.endpoint).putFloat("lat", s.latitude.toFloat())
        .putFloat("lon", s.longitude.toFloat()).putInt("dist", s.distanceKm).apply()

    fun loadStrategy(): PriceStrategy =
        runCatching { PriceStrategy.valueOf(prefs.getString("strategy", "")!!) }.getOrDefault(PriceStrategy.MEDIAN)

    fun saveStrategy(s: PriceStrategy) = prefs.edit().putString("strategy", s.name).apply()

    // ---- yardımcılar ----
    private fun readArray(key: String): List<JSONObject> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
    }

    private fun menuTo(m: Menu) = JSONObject()
        .put("id", m.id).put("name", m.name).put("servings", m.servings)
        .put("lines", JSONArray(m.lines.map { l ->
            JSONObject().put("id", l.id).put("catalogId", l.catalogId).put("name", l.displayName)
                .put("amount", l.amount).put("unit", l.unit.name)
        }))

    private fun menuFrom(o: JSONObject): Menu {
        val arr = o.optJSONArray("lines") ?: JSONArray()
        return Menu(
            id = o.getLong("id"),
            name = o.optString("name"),
            servings = o.optInt("servings", 1),
            lines = (0 until arr.length()).map { i ->
                val l = arr.getJSONObject(i)
                MenuLine(
                    l.getLong("id"), l.getString("catalogId"), l.optString("name"),
                    l.getDouble("amount"),
                    runCatching { MeasureUnit.valueOf(l.getString("unit")) }.getOrDefault(MeasureUnit.GRAM),
                )
            },
        )
    }
}
