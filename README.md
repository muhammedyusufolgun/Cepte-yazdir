# Cepte Yazdır

Android 9 ve üzeri için yerel ağ yazdırma uygulaması. Fotoğrafları (Android tarafından desteklenen resim biçimleri), PDF ve UTF-8 TXT belgelerini Android yazdırma sistemine gönderir.

1. Telefonu ve yazıcıyı aynı ağa bağlayın.
2. Android Ayarları > Yazdırma bölümünde Varsayılan Yazdırma Hizmeti veya yazıcınızın uyumlu hizmetini etkinleştirin.
3. Uygulamadan bir fotoğraf veya belge seçin, **Yazdır** düğmesine dokunun.
4. Sistem önizleme ekranında yazıcıyı, sayfa aralığını, kâğıdı, renk ve kopya ayarlarını seçin.

PDF belgeleri tam sayfa aralığında özgün PDF biçiminde aktarılır. Kısmi sayfa aralıkları yüksek çözünürlüklü PDF olarak işlenir. Word ve Excel dosyalarını önce PDF biçimine dönüştürün. Uygulama kendi sunucusunu kullanmaz; dosyalara yalnızca sistem dosya seçicinin sağladığı erişimle ulaşır.

## Yazıcı ekleme ve USB

- Varsayılan Yazdırma Hizmeti Android'e aittir ve Mopria uyumlu ağ yazıcılarını destekler. Samsung telefonlarda Ayarlar > Bağlantılar > Diğer bağlantı ayarları > Yazdırma menüsündedir.
- Varsayılan hizmeti açın; yazıcının bulunduğu ağı kontrol edin; hizmetin Yazıcı ekle menüsünden gerekiyorsa ve destekleniyorsa IP adresini girin.
- [Mopria uyumlu marka/model listesi](https://mopria.org/certified-products). Gerekirse üreticinin resmî Android yazdırma eklentisini yükleyin.
- USB bağlantısı yalnızca OTG destekli telefon, uyumlu kablo/yazıcı ve USB baskısı sunan Android hizmeti varsa mümkündür. Örneğin [HP USB OTG desteği](https://support.hp.com/tr-tr/document/ish_8030166-8099436-16). Uygulama doğrudan USB sürücüsü içermez.
- Uygulamanın Bilgi ekranında bu adımlar vardır. Yazıcı ayarları bağlantısı aynı satırdan Android yazdırma ayarlarını açar.

## Derleme

JDK 17, Android SDK 35 ve Gradle 8.10.2 ile `gradle :app:assembleDebug :app:lintDebug`. GitHub Actions Android APK iş akışı, `Cepte-Yazdir.apk` dosyasını artifact olarak üretir.
