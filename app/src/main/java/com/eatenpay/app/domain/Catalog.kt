package com.eatenpay.app.domain

/**
 * Malzeme kataloğu kaydı.
 * [keyword]: market fiyat API'sinde aranacak kelime.
 * [defaultPrice]: internet yokken kullanılacak tahmini fiyat ([basis] cinsinden).
 */
data class CatalogItem(
    val id: String,
    val name: String,
    val keyword: String,
    val basis: PriceBasis,
    val physical: Physical,
    val defaultPrice: Double,
    val aliases: List<String> = emptyList(),
    val custom: Boolean = false,
)

/**
 * Yerleşik malzemeler. Fiyatlar yalnızca başlangıç tahminidir; uygulama
 * "Fiyatları güncelle" ile marketlerden anlık fiyat çeker, kullanıcı da elle düzeltebilir.
 * Yoğunluklar 1 su bardağı (200 ml) dolusunun yaklaşık gramına göre seçildi.
 */
object DefaultCatalog {
    private fun kg(
        id: String, name: String, price: Double, density: Double = 1.0,
        keyword: String = name, piece: Double? = null, vararg aliases: String,
    ) = CatalogItem(id, name, keyword, PriceBasis.KG, Physical(density, piece), price, aliases.toList())

    private fun lt(
        id: String, name: String, price: Double, density: Double,
        keyword: String = name, vararg aliases: String,
    ) = CatalogItem(id, name, keyword, PriceBasis.LITER, Physical(density), price, aliases.toList())

    val items: List<CatalogItem> = listOf(
        // Tahıl & bakliyat (1 su bardağı ≈ 170-180 g)
        kg("pirinc", "Pirinç", 85.0, 0.9, "baldo pirinç", null, "pirinç", "pirinci", "baldo", "pilav", "pilavlık"),
        kg("bulgur", "Bulgur", 55.0, 0.85, "pilavlık bulgur", null, "bulgur", "bulguru"),
        kg("makarna", "Makarna", 45.0, 0.5, "makarna", null, "makarna", "spagetti", "erişte"),
        kg("un", "Un", 35.0, 0.55, "buğday unu", null, "un", "unu"),
        kg("mercimek", "Kırmızı Mercimek", 80.0, 0.9, "kırmızı mercimek", null, "mercimek", "kırmızı mercimek"),
        kg("nohut", "Nohut", 95.0, 0.85, "nohut", null, "nohut"),
        kg("kfasulye", "Kuru Fasulye", 110.0, 0.85, "kuru fasulye", null, "kuru fasulye", "fasulye"),
        kg("seker", "Toz Şeker", 45.0, 0.9, "toz şeker", null, "şeker", "toz şeker"),
        kg("tuz", "Tuz", 20.0, 1.2, "sofra tuzu", null, "tuz"),
        // Et & tavuk & yumurta
        kg("tavuk_gogus", "Tavuk Göğüs", 260.0, 1.0, "tavuk göğüs", null, "tavuk", "tavuk göğüs", "tavuk göğsü", "göğüs"),
        kg("tavuk_but", "Tavuk But", 190.0, 1.0, "tavuk but", null, "tavuk but", "but", "baget", "pirzola"),
        kg("kiyma", "Dana Kıyma", 750.0, 1.0, "dana kıyma", null, "kıyma", "dana kıyma"),
        kg("kusbasi", "Dana Kuşbaşı", 850.0, 1.0, "dana kuşbaşı", null, "kuşbaşı", "et", "dana eti"),
        kg("yumurta", "Yumurta", 120.0, 1.0, "yumurta", 60.0, "yumurta"),
        // Yağlar (litre)
        lt("aycicek", "Ayçiçek Yağı", 95.0, 0.92, "ayçiçek yağı", "yağ", "sıvı yağ", "ayçiçek yağı", "ayçiçek"),
        lt("zeytinyagi", "Zeytinyağı", 420.0, 0.92, "zeytinyağı", "zeytinyağı", "zeytin yağı"),
        kg("tereyagi", "Tereyağı", 650.0, 0.95, "tereyağı", null, "tereyağı", "tereyağ"),
        // Süt ürünleri
        lt("sut", "Süt", 42.0, 1.03, "süt", "süt"),
        kg("yogurt", "Yoğurt", 85.0, 1.05, "yoğurt", null, "yoğurt"),
        kg("beyaz_peynir", "Beyaz Peynir", 380.0, 0.5, "beyaz peynir", null, "peynir", "beyaz peynir"),
        kg("kasar", "Kaşar Peyniri", 480.0, 0.45, "kaşar peyniri", null, "kaşar"),
        // Sebze
        kg("sogan", "Kuru Soğan", 30.0, 0.6, "kuru soğan", 110.0, "soğan", "kuru soğan"),
        kg("domates", "Domates", 50.0, 0.6, "domates", 150.0, "domates"),
        kg("patates", "Patates", 30.0, 0.65, "patates", 180.0, "patates"),
        kg("biber", "Sivri Biber", 75.0, 0.4, "sivri biber", 25.0, "biber", "sivri biber", "yeşil biber"),
        kg("sarimsak", "Sarımsak", 220.0, 0.6, "sarımsak", 5.0, "sarımsak"),
        kg("havuc", "Havuç", 30.0, 0.6, "havuç", 80.0, "havuç"),
        kg("salca", "Domates Salçası", 120.0, 1.1, "domates salçası", null, "salça", "domates salçası", "salçası"),
        kg("pul_biber", "Pul Biber", 400.0, 0.45, "pul biber", null, "pul biber"),
        kg("karabiber", "Karabiber", 900.0, 0.5, "karabiber", null, "karabiber"),
    )
}
