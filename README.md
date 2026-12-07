# Fit Pals

Arkadaşlarla birlikte seri tutulan, 8-bit pixel art maskotlu fitness ve sağlıklı yaşam takip uygulaması (Android, Kotlin + Jetpack Compose).

![Maskot durumları](docs/screenshots/00_mascot_states.png)

| Ana ekran | Lakap sonrası | Öğün asistanı | Salon |
|---|---|---|---|
| ![](docs/screenshots/05_home_all_done.png) | ![](docs/screenshots/03_home.png) | ![](docs/screenshots/08_meal_result.png) | ![](docs/screenshots/10_gym.png) |

| Doğrulanmış görevler + aksesuar | Fotoğrafla öğün | Arkadaşa tepki | Arkadaşın salonu | Haftalık sıralama |
|---|---|---|---|---|
| ![](docs/screenshots/23_home_verified.png) | ![](docs/screenshots/17_photo_meal.png) | ![](docs/screenshots/19_friend_detail.png) | ![](docs/screenshots/20_friend_gym.png) | ![](docs/screenshots/22_leaderboard.png) |

## Özellikler

- **Kurulum:** ad, cinsiyet, yaş, boy, kilo, hareket seviyesi ve hedef sorulur. Günlük kalori ve makro hedefi Mifflin-St Jeor formülüyle hesaplanır; Profil'den elle değiştirilebilir.
- **Maskotlar (kırmızı kutular):** kişiselleştirilebilir (ten, saç rengi, saç stili, tişört), sürekli animasyonlu (nefes, göz kırpma, zıplama, el sallama). Her maskot kutusundan "dışarı bakar"; arkadaşların maskotları yan yana durur.
- **Günlük 4 görev (mavi):** Fitness yaptın mı? · X litre su içtin mi? (erkek 2,5 L, kadın 2 L) · 8 saat uyudun mu? · **Şekerden ve abur cuburdan uzak durdun mu?** (4. soru). Her görev +100 puan.
- **Lakaplar:** ayarlanan saatten sonra (varsayılan 20:00) 2 görevi tamamlamayan kişi lakap alır ve maskotu buna göre değişir: *Obez* (fitness), *Uykucu* (uyku), *Susuz* (su), *Şekerci* (şeker).
- **Yan görevler:** görevler sayfası sağa kaydırılınca açılır. Görev + haftalık sıklık (ör. "Yoga yap, haftada 3"). Her tik +10, haftalık hedef tamamlanınca +50.
- **Seri ve sandıklar:** en az 2 görev yapılan her gün seriyi sürdürür; her 3 günlük seride bir sandık. Arkadaşlarla ekip serisi uzadıkça sandık iyileşir (Bronz → Gümüş ≥3 gün → Altın ≥7 gün). Sandıklar mağazadan puanla da alınabilir.
- **Salon:** sandıktan çıkan ya da mağazadan alınan eşyalar pixel art salona yerleştirilir. Salon büyütülebilir (4 seviye), duvar ve zemin boyanabilir. Nadiren **ekstrem eşyalar** çıkar (yamaç paraşütü, skydive, snowboard, wingsuit, downhill bike, sörf, buz kazması); bunlar vitrinde durur.
- **Takvim:** başarılı günler renkle, sandık kazanılan günler ve beslenme bonusları işaretle gösterilir.
- **Öğün asistanı (yeşil alan):** öğün yazıyla, sesle (Türkçe konuşma tanıma) ya da **tabağın fotoğrafıyla** (kamera/galeri) girilir; yapay zeka kalori ve makroları hesaplar, gerekirse önce detay sorar. Sonuç öğün olarak eklenir. Öğünler ★ ile favorilere alınır; favoriler ve son öğünler "Hızlı ekle"den tek dokunuşla tekrar eklenir. Gün sonunda kalori ±%10 içinde ve makrolar hedefe yakınsa +20 puan.
- **Health Connect ile otomatik doğrulama:** saatin/telefonun kaydettiği uyku (≥7 sa 45 dk), egzersiz (≥20 dk) ve su (hedefin %95'i) ilgili görevi kendiliğinden tikler; doğrulanan görev **+25 bonus** ve "✓ doğrulandı" işareti alır, arkadaşlar da bu işareti görür. Adım hedefli yan görevler (ör. "10.000 adım") adım sayısına ulaşınca tiklenir. Veriler yalnızca okunur ve cihazdan çıkmaz (sadece ✓ işaretleri senkronlanır).
- **Bildirimler:** lakap saatinden 1 saat önce, 2 görevin altındaysan "Seri tehlikede!" hatırlatması (kimin kaç görev yaptığıyla birlikte). Uygulama arka plandayken arkadaş bildirimleri: dürtme, seni ekleme, arkadaşın 4/4 yapması. Profil'den kapatılabilir.
- **Sosyal:** arkadaşa emoji tepkisi / dürtme (👉 🔥 💪 😴 🍩 👏, maskotunun üstünde balon olarak görünür), arkadaşın salonunu ve vitrinini ziyaret, Takvim'de **haftalık sıralama** (doğrulanmış görevler ekstra sayılır).
- **Rozetler:** 13 rozet (ilk görev, kusursuz gün, 7/30 gün seri, ilk ekstrem eşya, 7 gün ekip serisi…), her biri bir kez puan ödülü verir.
- **Maskot aksesuarları:** mağazadan puanla şapka (kep, ter bandı, bere, Viking miğferi, taç) ve gözlük alınır; Profil'den değiştirilir, arkadaşlar da görür.

## Yapay zeka ayarı

Varsayılan sağlayıcı **Google (Gemini)**: API anahtarı gerekmez. Gemini, arkadaş senkronu için kurulan Firebase projesi üzerinden **Firebase AI Logic**'in ücretsiz "Gemini Developer API" kotasıyla çalışır; kullanıcının yapması gereken tek şey Profil → **Google ile bağlan**. (Teknik not: istek Firebase projesi üzerinden gider; Google girişi hesabı kalıcı yapar.)

İstenirse Profil → Yapay Zeka bölümünden kendi API anahtarıyla başka sağlayıcı seçilebilir. **Claude'u Google hesabıyla kullanmanın bir yolu yoktur**; Claude için anahtar gerekir:
- **Claude:** platform.claude.com üzerinden API anahtarı. Varsayılan model `claude-opus-5-5`; daha ucuz kullanım için `claude-haiku-5-5` yazılabilir. Resmi `anthropic-java` SDK'sı kullanılır.
- **Gemini:** aistudio.google.com üzerinden API anahtarı. Varsayılan model `gemini-2.5-flash`.

Anahtar yalnızca cihazda (uygulamanın özel dosyasında) saklanır.

## Arkadaş senkronu (Firebase, ücretsiz Spark planı)

Gerçek arkadaşlar Firebase üzerinden eşleşir: herkesin 6 haneli bir **arkadaş kodu** vardır; biri diğerinin kodunu girince ikisi de birbirini görür. Maskot, isim ve son 30 günün tikleri anlık senkronlanır; ekip serisi ve lakaplar gerçek verilerle hesaplanır.

Yalnızca ücretsiz özellikler kullanılır: **Anonim giriş** (hesap/şifre yok) ve **Cloud Firestore**. Cloud Functions gerekmez, bu yüzden kredi kartı gerektiren Blaze planına geçmek gerekmez. Bir arkadaş grubunun kullanımı ücretsiz kotanın çok altında kalır.

Kurulum (bir kez, grubun bir kişisi yapar; herkes aynı projeyi kullanır):

1. [console.firebase.google.com](https://console.firebase.google.com) → **Proje oluştur** (Google Analytics gerekmez).
2. **Build → Authentication → Get started → Sign-in method**: **Anonymous → Enable** ve **Google → Enable**.
3. **Build → Firestore Database → Create database** (production mode, size yakın bir bölge). **Rules** sekmesine bu depodaki [`firestore.rules`](firestore.rules) içeriğini yapıştırıp **Publish**.
4. **Build → AI Logic → Get started → Gemini Developer API** (Spark planında ücretsiz; öğün asistanı için).
5. **Proje ayarları → Uygulama ekle → Android**, paket adı: `com.couplefitness.app`, **SHA-1**: `F4:9C:63:CC:EE:08:52:08:FC:9C:26:44:7D:8C:CF:D7:0A:22:69:09` (depodaki `app/debug.keystore`; Google girişi için gerekli). `google-services.json` dosyasını indir (Google girişini açtıktan **sonra** indir, yoksa içinde gerekli OAuth istemcisi olmaz).
6. İki yol:
   - **Önerilen:** dosyayı `app/google-services.json` olarak koyup APK'yı derle. Yapılandırma uygulamaya gömülür; arkadaşların hiçbir şey yapıştırmaz, sadece **Profil → Google ile bağlan**'a dokunur. (Dosya `.gitignore`'da, depoya girmez.)
   - Ya da hazır APK'da **Profil → Arkadaş Senkronu** bölümüne dosyanın içeriğini yapıştır → **Bağlan**; aynı içeriği arkadaşlarına da gönder.
7. **Görevler → Arkadaş ekle → Kodla** ile birbirinizin kodunu girin.

Notlar:
- `google-services.json` gizli bir anahtar değildir (her Android uygulamasının içinde bulunur); erişimi güvenlik kuralları korur. Kurallar: herkes yalnızca kendi profilini yazabilir, kodlar başkası tarafından çalınamaz, "beni ekledi/sildi" kutusuna yalnızca ilgili kişi yazabilir.
- Google ile bağlanmadan giriş anonimdir: uygulama silinirse yeni kimlik ve kod oluşur. **Google ile bağlandıysan** yeniden kurulumda aynı Google hesabıyla bağlanınca eski hesabın ve arkadaş kodun geri gelir (arkadaş listesi ve puanlar ise cihazdadır, onlar geri gelmez).
- Senkron açık değilken "Demo" arkadaşlar eklenebilir; bunların ilerlemesi cihazda simüle edilir.

## Bilinen sınırlamalar

- Puanlar, rozetler ve arkadaş listesi yalnızca cihazda tutulur (yedekleme yok). Senkronlanan bilgiler: profil, maskot, son 30 günün tikleri ve ✓ işaretleri, salon.
- Arkadaş bildirimleri uygulama süreci açıkken (arka planda) gelir; uygulama tamamen kapalıyken anlık arkadaş bildirimi göndermek sunucu (Cloud Functions → ücretli Blaze planı) gerektirdiği için yok. Akşam hatırlatması ise uygulama kapalıyken de çalışır (WorkManager, 30 dakikada bir kontrol).
- Health Connect, Android 14+'ta sistemde yerleşiktir; daha eski sürümlerde Play Store'dan "Health Connect" uygulaması kurulmalıdır. Arka planda okuma yapılmaz; veriler uygulama açılınca eşitlenir.
- Gerçek cihazda test edilmedi: Health Connect, Google girişi, kamera ve Firebase AI Logic çağrıları kodlanıp derlendi, ancak bu ortamda gerçek telefon/hesap olmadığından yalnızca sahte veriyle ve emülatörle test edildi.

## Derleme ve test

```bash
./gradlew :app:assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`

```bash
./gradlew :app:testDebugUnitTest
```

Oyun mantığı testleri (`GameTest`: Health Connect doğrulaması, rozetler, sıralama, aksesuarlar, favoriler, hatırlatma), sahte arka uçla iki telefonun arkadaş olup birbirinin tiklerini, salonunu ve tepkilerini gördüğü, Google hesabıyla yeniden kurulumda hesabın geri geldiği senkron testleri (`SyncTest`) ve Robolectric ile her ekranı gerçek verilerle çizen ekran görüntüsü testleri (`ScreenshotTest`). Görüntüleri yeniden üretmek için `-Proborazzi.test.record=true` ekleyin; çıktılar `docs/screenshots/` altına yazılır.

Gerçek Firebase kodunu yerel emülatöre karşı test etmek için:

```bash
npx firebase-tools emulators:start --project demo-fitpals --only auth,firestore
```

```bash
FIREBASE_EMULATOR=127.0.0.1 ./gradlew :app:testDebugUnitTest --tests '*FirebaseEmulatorTest*'
```

Güvenlik kurallarının testleri (emülatör açıkken):

```bash
cd rules-test && npm install && npm test
```
