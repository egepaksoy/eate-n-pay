# Yemek Maliyeti (eate-n-pay)

Menüdeki malzemelerin gramajına (veya su bardağı / kaşık / adet ölçüsüne) göre,
marketlerden anlık fiyat çekerek yemeğin maliyetini hesaplayan Android uygulaması.

- Kotlin + Jetpack Compose, minSdk 24
- Fiyat kaynağı: marketfiyati.org.tr arama servisi (ayarlardan değiştirilebilir); internet yoksa tahmini/elle girilen fiyatlar
- Hızlı yazma: `250 gr pirinç, 200 gr tavuk, 2 yemek kaşığı yağ`

Derleme: `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`
