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

Açıldığında Android'dekiyle aynı arayüz gelir: büyük **AÇ / KAPAT** düğmesi. Terminal, komut veya ayar yok. KAPAT eski proxy ayarını geri yükler.

## Kaynaklar
- `android/` — Android VpnService uygulaması
- `electron/` — Windows / macOS / Linux masaüstü uygulaması (gerçek pencere, terminal yok)
- `releases/` — derlenmiş dosyalar

## Lisans
MIT
