# Salon Qeyd (Android)

Maşının Android ekranında (head unit) salon kamerasını arxa planda fasiləsiz yazan tətbiq.
Videodakı "Uni Z Register" tətbiqinin funksiyalarına uyğun olaraq sıfırdan yazılıb.

## Funksiyalar

- **Qeydi başlat / Qeydi dayandır** düymələri və canlı taymer
- **Kamera mənbəyi:** Salon və ya Face ID / DMS (əlavə olaraq kamera ID-ni əl ilə yazmaq olar)
- **Video hissəsinin müddəti:** 1 / 3 / 5 dəqiqə (video avtomatik hissələrə bölünür)
- **Yaddaş limiti:** 512 MB / 1 GB / 1.5 GB / 2 GB. Limit dolanda ən köhnə videolar silinir (dövri qeyd)
- **Səsi də videoya yaz** (mikrofon)
- **Cihaz açılanda avtomatik başlat**
- **Arxa plana keç:** qeyd davam edir, daimi bildiriş göstərilir (bildirişdən də dayandırmaq olar)
- **Çəkiliş videolarına bax:** siyahı, daxili pleyer, uzun basaraq silmə

Videolar bu qovluqda saxlanır:
`Android/data/az.salonqeyd.app/files/Movies/SalonQeyd/` (fayl adı: `SALON_20261219_002300.mp4`)

## APK-nı yığmaq

Bu layihə hələ kompilyasiya edilməyib, APK yoxdur. Üç yoldan biri ilə yığın:

### 1. Android Studio (ən asan)
1. Android Studio-nu açın, **Open** ilə bu qovluğu seçin.
2. Gradle sinxronizasiyası bitəndən sonra **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
3. APK: `app/build/outputs/apk/debug/app-debug.apk`

### 2. Komanda sətri
JDK 17 və Android SDK (platform 34) quraşdırılıb, `ANDROID_HOME` təyin olunubsa:

```
./gradlew assembleDebug
```

### 3. GitHub Actions (kompüterdə heç nə quraşdırmadan)
1. Bu qovluğu GitHub-da yeni repozitoriyaya yükləyin (`main` branch).
2. **Actions** bölməsində "APK yığ" işi işləyəcək.
3. İş bitəndə **SalonQeyd-debug-apk** artefaktını yükləyin; içində `app-debug.apk` var.

## Maşına quraşdırmaq

- APK-nı USB fleşlə ekrana köçürüb fayl menecerindən açın, və ya
- `adb install app-debug.apk`

İlk dəfə açanda kamera (və səs yazılacaqsa mikrofon) icazəsini verin.

## Vacib qeydlər

- **Test olunmayıb.** Kod Android SDK olmayan mühitdə yazılıb, real cihazda və ya emulyatorda işə salınmayıb. İlk yığımda kiçik xəta çıxa bilər.
- **Kamera seçimi təxminidir.** Tətbiq "Salon" üçün birinci, "Face ID / DMS" üçün ikinci kameranı götürür. Maşınınızda salon kamerası başqa ID-dədirsə, ayarlarda **Kamera ID** sahəsinə düzgün nömrəni yazın. Aşkarlanan ID-lər həmin sahənin altında göstərilir.
- **Root tələb olunmur.** Orijinal tətbiq "Superuser" icazəsi alırdı. Bu versiya yalnız standart Android kamera API-sindən istifadə edir. Maşının firmware-i salon kamerasını üçüncü tərəf tətbiqlərə bağlayırsa, bu tətbiq onu aça bilməyəcək.
- **Hissələr arasında boşluq:** hər hissə bitəndə növbətisi başlayana qədər təxminən bir saniyəlik fasilə ola bilər.
- **Avtomatik başlatma** cihazın firmware-indən asılıdır. Sistem arxa planda kamera xidmətinin başlamasına icazə verməsə, tətbiq özü açılıb qeydi başladır.
- Salonda başqa adamlar varsa, onları qeyddən xəbərdar edin.

## Adı və ID-ni dəyişmək

- Tətbiqin adı: `app/src/main/res/values/strings.xml`
- Paket adı (`applicationId`): `app/build.gradle`
