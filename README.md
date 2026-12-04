# Fit Pals

Arkadaşlarla birlikte seri tutulan, 8-bit pixel art maskotlu fitness ve sağlıklı yaşam takip uygulaması (Android, Kotlin + Jetpack Compose).

![Maskot durumları](docs/screenshots/00_mascot_states.png)

| Ana ekran | Lakap sonrası | Öğün asistanı | Salon |
|---|---|---|---|
| ![](docs/screenshots/05_home_all_done.png) | ![](docs/screenshots/03_home.png) | ![](docs/screenshots/08_meal_result.png) | ![](docs/screenshots/10_gym.png) |

## Özellikler

- **Kurulum:** ad, cinsiyet, yaş, boy, kilo, hareket seviyesi ve hedef sorulur. Günlük kalori ve makro hedefi Mifflin-St Jeor formülüyle hesaplanır; Profil'den elle değiştirilebilir.
- **Maskotlar (kırmızı kutular):** kişiselleştirilebilir (ten, saç rengi, saç stili, tişört), sürekli animasyonlu (nefes, göz kırpma, zıplama, el sallama). Her maskot kutusundan "dışarı bakar"; arkadaşların maskotları yan yana durur.
- **Günlük 4 görev (mavi):** Fitness yaptın mı? · X litre su içtin mi? (erkek 2,5 L, kadın 2 L) · 8 saat uyudun mu? · **Şekerden ve abur cuburdan uzak durdun mu?** (4. soru). Her görev +100 puan.
- **Lakaplar:** ayarlanan saatten sonra (varsayılan 20:00) 2 görevi tamamlamayan kişi lakap alır ve maskotu buna göre değişir: *Obez* (fitness), *Uykucu* (uyku), *Susuz* (su), *Şekerci* (şeker).
- **Yan görevler:** görevler sayfası sağa kaydırılınca açılır. Görev + haftalık sıklık (ör. "Yoga yap, haftada 3"). Her tik +10, haftalık hedef tamamlanınca +50.
- **Seri ve sandıklar:** en az 2 görev yapılan her gün seriyi sürdürür; her 3 günlük seride bir sandık. Arkadaşlarla ekip serisi uzadıkça sandık iyileşir (Bronz → Gümüş ≥3 gün → Altın ≥7 gün). Sandıklar mağazadan puanla da alınabilir.
- **Salon:** sandıktan çıkan ya da mağazadan alınan eşyalar pixel art salona yerleştirilir. Salon büyütülebilir (4 seviye), duvar ve zemin boyanabilir. Nadiren **ekstrem eşyalar** çıkar (yamaç paraşütü, skydive, snowboard, wingsuit, downhill bike, sörf, buz kazması); bunlar vitrinde durur.
- **Takvim:** başarılı günler renkle, sandık kazanılan günler ve beslenme bonusları işaretle gösterilir.
- **Öğün asistanı (yeşil alan):** öğün yazıyla ya da sesle (Türkçe konuşma tanıma) girilir; Claude ya da Gemini kalori ve makroları hesaplar, gerekirse önce detay sorar. Sonuç öğün olarak eklenir. Gün sonunda kalori ±%10 içinde ve makrolar hedefe yakınsa +20 puan.

## Yapay zeka ayarı

Profil → Yapay Zeka bölümünden sağlayıcı seçilir ve API anahtarı girilir:
- **Claude:** platform.claude.com üzerinden API anahtarı. Varsayılan model `claude-opus-5-5`; daha ucuz kullanım için `claude-haiku-5-5` yazılabilir. Resmi `anthropic-java` SDK'sı kullanılır.
- **Gemini:** aistudio.google.com üzerinden API anahtarı. Varsayılan model `gemini-2.5-flash`.

Anahtar yalnızca cihazda (uygulamanın özel dosyasında) saklanır.

## Bilinen sınırlamalar

- **Arkadaş senkronu yok:** sunucu olmadığı için arkadaşların görev durumu cihazda simüle edilir (her arkadaş için tarihe göre sabit, gün içinde yavaş yavaş açılan sonuçlar). Gerçek senkron için bir sunucu (ör. Firebase Auth + Firestore) bağlanması gerekir; ilgili yer `domain/Game.kt` içindeki `FriendSim`.
- Bildirim/hatırlatıcı yok.

## Derleme ve test

```bash
./gradlew :app:assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`

```bash
./gradlew :app:testDebugUnitTest
```

Oyun mantığı testleri (`GameTest`) ve Robolectric ile her ekranı gerçek verilerle çizen ekran görüntüsü testleri (`ScreenshotTest`). Görüntüleri yeniden üretmek için `-Proborazzi.test.record=true` ekleyin; çıktılar `docs/screenshots/` altına yazılır.
