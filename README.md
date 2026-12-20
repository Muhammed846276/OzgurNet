# ÖzgürNet

Android, Windows, macOS, Linux ve iOS için tek dokunuşlu, sunucusuz DPI-bypass aracı. Uzak sunucu yok; trafik cihazın içindeki yerel proxy'den geçer ve ilk paket parçalara bölünerek basit DPI engelleri zorlaştırılır.

> Yalnızca yasal ve meşru kullanım içindir. IP gizlemez, anonymizer değildir.

## Platformlar

| Platform | Tek uygulama | Konum |
|---|---|---|
| Android | Kurulu APK (VPN modu, AÇ/KAPAT) | [`android/`](android/) |
| Windows | `start_windows.bat` | [`desktop/`](desktop/) |
| macOS | `start_macos.command` | [`desktop/`](desktop/) |
| Linux | `start_linux.sh` | [`desktop/`](desktop/) |
| iOS | Xcode projesi (AÇ/KAPAT + Network Extension) | [`ios/`](ios/) |

## Android
VpnService ile yerel VPN. Yalnızca HTTP/HTTPS yerel proxy'den geçer, UDP/oyun trafiği etkilenmez. DNS'e dokunmaz (Özel DNS uyumlu). Tek tuş: **AÇ / KAPAT**.

## Masaüstü (Windows / macOS / Linux)
Başlatıcı dosyasına tıklayın: yerel proxy kurulur, sistem HTTP/HTTPS proxy'si ayarlanır ve tarayıcıda Android'deki gibi büyük **AÇ / KAPAT** ekranı gelir. KAPAT, önceki proxy ayarını geri yükler.

```bash
# örnek (Linux/macOS)
./start_linux.sh
# veya macOS
./start_macos.command
# Windows: start_windows.bat dosyasına çift tık
```

Kontrol adresi: `http://127.0.0.1:8081`

## iOS
Aynı arayüz + `NETunnelProviderManager` tabanlı Network Extension. Kaynak hazır; imzalı `.ipa` için Mac/Xcode/Apple Developer gerekir:

```bash
cd ios
TEAM_ID=ABCDE12345 ./build.sh
```

## Nasıl çalışır?
1. Cihazda `127.0.0.1:8080` yerel proxy açılır.
2. HTTP `CONNECT` ve HTTP istekleri bu proxy'ye gelir.
3. Proxy hedefe bağlanır, ilk payload'u küçük parçalara bölerek gönderir.
4. Sistem/uygulama HTTP & HTTPS proxy'si bu adrese yönlendirilir.

## Lisans
MIT
