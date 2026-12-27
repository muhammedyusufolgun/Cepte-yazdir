# Cepte Yazdır

Android 9 ve üzeri için yerel ağ yazdırma uygulaması. Fotoğrafları (Android tarafından desteklenen resim biçimleri), PDF, UTF-8 TXT, Word (DOC/DOCX) ve Excel (XLS/XLSX) belgelerini Android yazdırma sistemine gönderir.

1. Telefonu ve yazıcıyı aynı ağa bağlayın.
2. Android Ayarları > Yazdırma bölümünde Varsayılan Yazdırma Hizmeti veya yazıcınızın uyumlu hizmetini etkinleştirin.
3. Uygulamadan bir fotoğraf veya belge seçin, **Yazdır** düğmesine dokunun.
4. Sistem önizleme ekranında yazıcıyı, sayfa aralığını, kâğıdı, renk ve kopya ayarlarını seçin.

PDF belgeleri tam sayfa aralığında özgün PDF biçiminde aktarılır. Kısmi sayfa aralıkları yüksek çözünürlüklü PDF olarak işlenir. Word ve Excel dosyaları telefonda temel baskı düzenine dönüştürülür. Word metni, paragrafları ve tablo metinleri; Excel görünür sayfalarının hücreleri ve kayıtlı formül sonuçları basılır. Yeni Excel dosyalarında tarih ve özel sayı biçimleri ham değer olarak görünebilir. Grafikler, gömülü nesneler, gelişmiş biçimler ve özgün sayfa düzeni bire bir korunmaz; tam görünüm için PDF kullanın. Excel varsayılan olarak yatay A4 açılır. Uygulama kendi sunucusunu kullanmaz; dosyalara yalnızca sistem dosya seçicinin sağladığı erişimle ulaşır.

## Yazıcı ekleme ve USB

- Varsayılan Yazdırma Hizmeti Android'e aittir ve Mopria uyumlu ağ yazıcılarını destekler. Samsung telefonlarda Ayarlar > Bağlantılar > Diğer bağlantı ayarları > Yazdırma menüsündedir.
- Varsayılan hizmeti açın; yazıcının bulunduğu ağı kontrol edin; hizmetin Yazıcı ekle menüsünden gerekiyorsa ve destekleniyorsa IP adresini girin.
- [Mopria uyumlu marka/model listesi](https://mopria.org/certified-products). Gerekirse üreticinin resmî Android yazdırma eklentisini yükleyin.
- USB bağlantısı yalnızca OTG destekli telefon, uyumlu kablo/yazıcı ve USB baskısı sunan Android hizmeti varsa mümkündür. Örneğin [HP USB OTG desteği](https://support.hp.com/tr-tr/document/ish_8030166-8099436-16). Uygulama doğrudan USB sürücüsü içermez.
- Ana ekrandaki USB bağlantısı alanı Android tarafından algılanan USB aygıtlarını, varsa standart yazıcı arabirimini ve USB gücünü gösterir. USB bağlanma işlemi kullanıcı izniyle yazıcıya erişimi doğrular; aygıtı açıp kapatır, baskı verisi göndermez ve doğrudan yazıcı sürücüsü değildir. Samsung Print Service Plugin USB baskısını desteklemez.
- HP Laser 107w için üretici mobil USB OTG baskısı listelemiyor; [HP mobil baskı uyumluluğu](https://support.hp.com/us-en/document/ish_2843711-2427128-16). Wi-Fi Direct veya aynı yerel ağ üzerinden Mopria/HP Print Service Plugin kullanın. Ağ raporundan DIRECT ağ adı ve parolasını alın; [HP Wi-Fi Direct kurulumu](https://support.hp.com/tr-tr/document/ish_2808965-2080591-16).
- Bilgi ekranı ağ yazıcısı ve üretici eklentilerini açıklar. Yazdır düğmesinin altındaki açıklamada Yazıcı ayarları ve Bilgi bağlantıları bulunur.

## Derleme

JDK 17, Android SDK 35 ve Gradle 8.10.2 ile `gradle :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`. GitHub Actions Android APK iş akışı, `Cepte-Yazdir.apk` dosyasını artifact olarak üretir.
