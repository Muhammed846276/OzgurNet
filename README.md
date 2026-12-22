# ÖzgürNet

Android, Windows, macOS ve Linux için tek dokunuşlu, sunucusuz DPI-bypass uygulaması. Uzak sunucu yok; trafik cihazın içindeki yerel proxy'den geçer ve ilk paket parçalara bölünerek basit DPI engelleri zorlaştırılır.

> Yalnızca yasal ve meşru kullanım içindir. IP gizlemez, anonymizer değildir.

## İndirilebilir uygulamalar

**[GitHub Releases](https://github.com/Muhammed846276/OzgurNet/releases)** sayfasından işletim sistemine uygun dosyayı indir:

| İşletim sistemi | Dosya | Kurulum |
|---|---|---|
| Windows | `OzgurNet-2.1.0-windows-installer.exe` | Tek dosya: çift tık, kurulur ve açılır |
| macOS (Intel) | `OzgurNet-2.1.0-macos-x64.tar.gz` | Çıkar, `OzgurNet.app`'i Uygulamalar'a sürükle |
| macOS (Apple Silicon) | `OzgurNet-2.1.0-macos-arm64.tar.gz` | Çıkar, `OzgurNet.app`'i Uygulamalar'a sürükle |
| Linux (Debian/Ubuntu) | `OzgurNet_2.1.0_amd64.deb` | `sudo apt install ./OzgurNet_2.1.0_amd64.deb` |
| Linux (genel) | `OzgurNet-2.1.0-linux-x64.tar.gz` | Çıkar, `OzgurNet`'i çalıştır |
| Android | `OzgurNet-2.1.0.apk` | Kur, AÇ/KAPAT |

Masaüstü uygulamasında büyük **AÇ / KAPAT** düğmesi vardır; terminal, komut veya ayar yoktur ve KAPAT eski proxy ayarını geri yükler.

Android uygulamasında ortada cam/su damlası efektli dönen güç logosu bulunur: kapalıyken yeşil/yukarı, açıkken kırmızı/aşağı döner ve dokununca dalga yayılır; tek dokunuşla açılır ve kapanır. Ayrıca **Hızlı Ayarlar** panelinden ekleyebileceğin tek dokunuşlu `ÖzgürNet` kutucuğu vardır.

Yeni sürüm yayınlandığında uygulama 6 saatte bir arka planda kontrol eder ve ekrana bildirim + uygulama içi şerit düşürür; **Güncelle** ile APK tek dokunuşla iner, Android bitince yüklemeyi sunar (sessiz otomatik kurulum Android'in izin kuralları gereği yapılamaz).

## Kaynaklar
- `android/` — Android VpnService uygulaması
- `electron/` — Windows / macOS / Linux masaüstü uygulaması (gerçek pencere, terminal yok)
- `releases/` — derlenmiş dosyalar

## Android / Play Store notu

`FOREGROUND_SERVICE_SPECIAL_USE` ve `foregroundServiceType="specialUse"` korunuyor: hedef SDK 36'da foreground servis türü zorunlu ve Android'de VPN için ayrı bir tür yok. `systemExempted` sistem uygulamaları/özel entegrasyonlar için ayrıldığından bu uygulama için uygun değil.

Play Store'a yüklerken **Policy › App content › Foreground service types** sayfasında `specialUse` türünü beyan et ve manifest'teki `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` gerekçesini gir; aksi halde başvuru reddedilebilir.

## Lisans
MIT
