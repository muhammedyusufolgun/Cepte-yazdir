# Cepte Yazdır

Android 9 ve üzeri için yerel ağ yazdırma uygulaması. Fotoğrafları (Android tarafından desteklenen resim biçimleri), PDF ve UTF-8 TXT belgelerini Android yazdırma sistemine gönderir.

1. Telefonu ve yazıcıyı aynı ağa bağlayın.
2. Android Ayarları > Yazdırma bölümünde Varsayılan Yazdırma Hizmeti veya yazıcınızın uyumlu hizmetini etkinleştirin.
3. Uygulamadan bir fotoğraf veya belge seçin, **Yazdır** düğmesine dokunun.
4. Sistem önizleme ekranında yazıcıyı, sayfa aralığını, kâğıdı, renk ve kopya ayarlarını seçin.

PDF belgeleri tam sayfa aralığında özgün PDF biçiminde aktarılır. Kısmi sayfa aralıkları yüksek çözünürlüklü PDF olarak işlenir. Word ve Excel dosyalarını önce PDF biçimine dönüştürün. Uygulama kendi sunucusunu kullanmaz; dosyalara yalnızca sistem dosya seçicinin sağladığı erişimle ulaşır.

## Derleme

JDK 17, Android SDK 35 ve Gradle 8.10.2 ile `gradle :app:assembleDebug :app:lintDebug`. GitHub Actions Android APK iş akışı, `Cepte-Yazdir.apk` dosyasını artifact olarak üretir.
