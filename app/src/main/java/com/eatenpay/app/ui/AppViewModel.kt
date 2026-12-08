package com.eatenpay.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eatenpay.app.data.ApiSettings
import com.eatenpay.app.data.MarketPriceApi
import com.eatenpay.app.data.Storage
import com.eatenpay.app.domain.CatalogItem
import com.eatenpay.app.domain.CostCalculator
import com.eatenpay.app.domain.DefaultCatalog
import com.eatenpay.app.domain.IngredientMatcher
import com.eatenpay.app.domain.MeasureUnit
import com.eatenpay.app.domain.Menu
import com.eatenpay.app.domain.MenuCost
import com.eatenpay.app.domain.MenuLine
import com.eatenpay.app.domain.Offer
import com.eatenpay.app.domain.Physical
import com.eatenpay.app.domain.PriceAggregator
import com.eatenpay.app.domain.PriceBasis
import com.eatenpay.app.domain.PriceInfo
import com.eatenpay.app.domain.PriceSource
import com.eatenpay.app.domain.PriceStrategy
import com.eatenpay.app.domain.QuickParser
import com.eatenpay.app.domain.trNorm
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiState(
    val draft: Menu,
    val menus: List<Menu>,
    val catalog: List<CatalogItem>,
    val prices: Map<String, PriceInfo>,
    val apiSettings: ApiSettings,
    val strategy: PriceStrategy,
    val refreshing: Boolean = false,
    val message: String? = null,
) {
    val catalogById: Map<String, CatalogItem> get() = catalog.associateBy { it.id }
    val cost: MenuCost get() = CostCalculator.calculate(draft, catalogById, prices)
    fun priceOf(item: CatalogItem): PriceInfo = prices[item.id] ?: PriceInfo(item.defaultPrice, PriceSource.DEFAULT)
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val storage = Storage(app)
    private val api = MarketPriceApi()

    private val _state = MutableStateFlow(
        UiState(
            draft = storage.loadDraft() ?: newMenu(),
            menus = storage.loadMenus(),
            catalog = DefaultCatalog.items + storage.loadCustomItems(),
            prices = storage.loadPrices(),
            apiSettings = storage.loadApiSettings(),
            strategy = storage.loadStrategy(),
        )
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    private fun newMenu() = Menu(System.currentTimeMillis(), "", 1, emptyList())
    private fun nextId() = System.nanoTime()

    // ---------- Menü düzenleme ----------
    private fun updateDraft(f: (Menu) -> Menu) {
        _state.update { it.copy(draft = f(it.draft)) }
        storage.saveDraft(_state.value.draft)
    }

    fun setMenuName(name: String) = updateDraft { it.copy(name = name) }
    fun setServings(n: Int) = updateDraft { it.copy(servings = n.coerceIn(1, 999)) }

    fun addLine(name: String, amount: Double, unit: MeasureUnit, catalogId: String? = null) {
        val item = catalogId?.let { _state.value.catalogById[it] } ?: resolveOrCreate(name)
        updateDraft { it.copy(lines = it.lines + MenuLine(nextId(), item.id, name.ifBlank { item.name }, amount, unit)) }
    }

    fun editLine(lineId: Long, name: String, amount: Double, unit: MeasureUnit, catalogId: String?) {
        val item = catalogId?.let { _state.value.catalogById[it] } ?: resolveOrCreate(name)
        updateDraft { m ->
            m.copy(lines = m.lines.map {
                if (it.id == lineId) it.copy(catalogId = item.id, displayName = name, amount = amount, unit = unit) else it
            })
        }
    }

    fun removeLine(id: Long) = updateDraft { m -> m.copy(lines = m.lines.filterNot { it.id == id }) }

    /** "250 gr pirinç, 200 gr tavuk" gibi metinden toplu ekleme. Eklenen satır sayısını döner. */
    fun quickAdd(text: String): Int {
        val parsed = QuickParser.parse(text)
        parsed.forEach { addLine(it.name.replaceFirstChar { c -> c.titlecase() }, it.amount, it.unit) }
        return parsed.size
    }

    fun newDraft() = updateDraft { newMenu() }

    fun saveDraftAsMenu() {
        val d = _state.value.draft
        val named = if (d.name.isBlank()) d.copy(name = "Menü ${_state.value.menus.size + 1}") else d
        val menus = _state.value.menus.filterNot { it.id == named.id } + named
        storage.saveMenus(menus)
        _state.update { it.copy(menus = menus, draft = named, message = "\"${named.name}\" kaydedildi") }
        storage.saveDraft(named)
    }

    fun openMenu(menu: Menu) = updateDraft { menu }

    fun duplicateMenu(menu: Menu) = updateDraft {
        menu.copy(id = System.currentTimeMillis(), name = menu.name + " (kopya)")
    }

    fun deleteMenu(menu: Menu) {
        val menus = _state.value.menus.filterNot { it.id == menu.id }
        storage.saveMenus(menus)
        _state.update { it.copy(menus = menus) }
    }

    fun costOf(menu: Menu): MenuCost = CostCalculator.calculate(menu, _state.value.catalogById, _state.value.prices)

    // ---------- Katalog ----------
    private fun resolveOrCreate(name: String): CatalogItem {
        IngredientMatcher.match(name, _state.value.catalog)?.let { return it }
        val item = CatalogItem(
            id = "custom_" + nextId(),
            name = name.trim().replaceFirstChar { it.titlecase() },
            keyword = name.trNorm(),
            basis = PriceBasis.KG,
            physical = Physical(1.0, null),
            defaultPrice = 0.0,
            aliases = listOf(name.trNorm()),
            custom = true,
        )
        saveCatalog(_state.value.catalog + item)
        return item
    }

    fun upsertItem(item: CatalogItem) {
        val list = _state.value.catalog
        saveCatalog(if (list.any { it.id == item.id }) list.map { if (it.id == item.id) item else it } else list + item)
    }

    private fun saveCatalog(list: List<CatalogItem>) {
        // Yerleşik kayıtlar da düzenlenebilsin diye: yerleşikten farklı olan her kayıt "custom" listesinde tutulur.
        val defaults = DefaultCatalog.items.associateBy { it.id }
        val merged = DefaultCatalog.items.map { d -> list.firstOrNull { it.id == d.id } ?: d } +
            list.filter { it.id !in defaults }
        storage.saveCustomItems(merged.filter { it.custom || it != defaults[it.id] }.map { it.copy(custom = true) })
        _state.update { it.copy(catalog = merged) }
    }

    fun findItem(text: String): CatalogItem? = IngredientMatcher.match(text, _state.value.catalog)

    // ---------- Fiyatlar ----------
    fun setManualPrice(itemId: String, price: Double) {
        setPrice(itemId, PriceInfo(price, PriceSource.MANUAL, "Elle girildi", System.currentTimeMillis()))
    }

    fun resetPrice(itemId: String) {
        val p = _state.value.prices - itemId
        storage.savePrices(p)
        _state.update { it.copy(prices = p) }
    }

    private fun setPrice(itemId: String, info: PriceInfo) {
        val p = _state.value.prices + (itemId to info)
        storage.savePrices(p)
        _state.update { it.copy(prices = p) }
    }

    fun setStrategy(s: PriceStrategy) {
        storage.saveStrategy(s); _state.update { it.copy(strategy = s) }
    }

    fun setApiSettings(s: ApiSettings) {
        storage.saveApiSettings(s); _state.update { it.copy(apiSettings = s) }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    /** Marketlerde arama yapar, malzemeyle ilgili ürünleri döner. */
    suspend fun searchOffers(item: CatalogItem): Result<List<Offer>> = runCatching {
        val offers = api.search(item.keyword, _state.value.apiSettings)
        // Ürün adı malzemenin tüm kelimelerini içermeli ("göğüs" ~ "göğsü" gibi ekler için son harf esnek).
        fun matches(phrase: String, title: String): Boolean {
            val words = phrase.trNorm().split(' ').filter { it.length > 2 }
            return words.isNotEmpty() && words.all { w -> title.contains(w.dropLast(1)) }
        }
        val byName = offers.filter { matches(item.name, it.title.trNorm()) }
        byName.ifEmpty { offers.filter { matches(item.keyword, it.title.trNorm()) } }
    }

    fun applyOffer(item: CatalogItem, offer: Offer) {
        val unitPrice = PriceAggregator.unitPrice(offer, item) ?: return
        setPrice(item.id, PriceInfo(unitPrice, PriceSource.MARKET, "${offer.market}: ${offer.title}", System.currentTimeMillis()))
    }

    /** Menüdeki (veya verilen) tüm malzemelerin fiyatını marketlerden günceller. */
    fun refreshPrices(itemIds: Collection<String>? = null) {
        if (_state.value.refreshing) return
        val s = _state.value
        val ids = itemIds ?: s.draft.lines.map { it.catalogId }.distinct()
        val items = ids.mapNotNull { s.catalogById[it] }
        if (items.isEmpty()) {
            _state.update { it.copy(message = "Güncellenecek malzeme yok") }
            return
        }
        _state.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            var ok = 0
            val failed = mutableListOf<String>()
            var lastError: String? = null
            for (item in items) {
                val res = searchOffers(item)
                val agg = res.getOrNull()?.let { PriceAggregator.aggregate(it, item, _state.value.strategy) }
                if (agg != null) {
                    val (price, used) = agg
                    val markets = used.map { it.market }.distinct().take(4).joinToString(", ")
                    setPrice(item.id, PriceInfo(price, PriceSource.MARKET,
                        "${used.size} ürün · $markets", System.currentTimeMillis()))
                    ok++
                } else {
                    failed += item.name
                    res.exceptionOrNull()?.let { lastError = it.message ?: it.javaClass.simpleName }
                }
            }
            val msg = buildString {
                append("$ok/${items.size} malzemenin fiyatı güncellendi")
                if (failed.isNotEmpty()) append(". Bulunamadı: ${failed.joinToString(", ")} (kayıtlı fiyat kullanılıyor)")
                lastError?.let { append(". Hata: $it") }
            }
            _state.update { it.copy(refreshing = false, message = msg) }
        }
    }
}
