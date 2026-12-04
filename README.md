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

## Arkadaş senkronu (Firebase, ücretsiz Spark planı)

Gerçek arkadaşlar Firebase üzerinden eşleşir: herkesin 6 haneli bir **arkadaş kodu** vardır; biri diğerinin kodunu girince ikisi de birbirini görür. Maskot, isim ve son 30 günün tikleri anlık senkronlanır; ekip serisi ve lakaplar gerçek verilerle hesaplanır.

Yalnızca ücretsiz özellikler kullanılır: **Anonim giriş** (hesap/şifre yok) ve **Cloud Firestore**. Cloud Functions gerekmez, bu yüzden kredi kartı gerektiren Blaze planına geçmek gerekmez. Bir arkadaş grubunun kullanımı ücretsiz kotanın çok altında kalır.

Kurulum (bir kez, grubun bir kişisi yapar; herkes aynı projeyi kullanır):

1. [console.firebase.google.com](https://console.firebase.google.com) → **Proje oluştur** (Google Analytics gerekmez).
2. **Build → Authentication → Get started → Sign-in method → Anonymous → Enable**.
3. **Build → Firestore Database → Create database** (production mode, size yakın bir bölge). **Rules** sekmesine bu depodaki [`firestore.rules`](firestore.rules) içeriğini yapıştırıp **Publish**.
4. **Proje ayarları → Uygulama ekle → Android**, paket adı: `com.couplefitness.app`. İndirilen `google-services.json` dosyasının **içeriğini** kopyala.
5. Uygulamada **Profil → Arkadaş Senkronu** bölümüne yapıştır → **Bağlan**. Aynı içeriği arkadaşlarına da gönder.
6. **Görevler → Arkadaş ekle → Kodla** ile birbirinizin kodunu girin.

Notlar:
- `google-services.json` gizli bir anahtar değildir (her Android uygulamasının içinde bulunur); erişimi güvenlik kuralları korur. Kurallar: herkes yalnızca kendi profilini yazabilir, kodlar başkası tarafından çalınamaz, "beni ekledi/sildi" kutusuna yalnızca ilgili kişi yazabilir.
- Giriş anonim olduğu için uygulama silinip yeniden kurulursa yeni bir kimlik ve kod oluşur; arkadaşların seni yeniden eklemesi gerekir.
- Senkron açık değilken "Demo" arkadaşlar eklenebilir; bunların ilerlemesi cihazda simüle edilir.

## Bilinen sınırlamalar

- Bildirim/hatırlatıcı yok.
- Puanlar, salon ve sandıklar yalnızca cihazda tutulur (yedekleme yok); senkronlanan sadece arkadaşların gördüğü bilgilerdir.

## Derleme ve test

```bash
./gradlew :app:assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`

```bash
./gradlew :app:testDebugUnitTest
```

Oyun mantığı testleri (`GameTest`), sahte arka uçla iki telefonun arkadaş olup birbirinin tiklerini gördüğü senkron testleri (`SyncTest`) ve Robolectric ile her ekranı gerçek verilerle çizen ekran görüntüsü testleri (`ScreenshotTest`). Görüntüleri yeniden üretmek için `-Proborazzi.test.record=true` ekleyin; çıktılar `docs/screenshots/` altına yazılır.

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
