# ÖzgürNet Masaüstü

Windows / macOS / Linux için **tek uygulama**. Başlatıcıya tıklayınca yerel proxy kurulur, işletim sisteminin HTTP/HTTPS proxy ayarı yapılır ve tarayıcıda Android'deki gibi büyük **AÇ / KAPAT** ekranı açılır.

## Başlatma

| İşletim sistemi | Dosya |
|---|---|
| Windows | `start_windows.bat` |
| macOS | `start_macos.command` |
| Linux | `start_linux.sh` |

Python 3 gerekir (harici paket yok). Tarayıcı kendiliğinden açılmazsa `http://127.0.0.1:8081` adresini açın.

## Ne yapar?
- `127.0.0.1:8080` üzerinde yerel DPI-bypass proxy başlatır.
- İlk giden paketi byte byte parçalara bölerek basit DPI incelemesini zorlaştırır.
- AÇ ile sistem proxy'sini ayarlar, KAPAT ile **eski ayarını geri yükler**.
- Kontrol ekranı `127.0.0.1:8081` üzerinde çalışır ve proxy'ye dahil edilmez.

## Notlar
- macOS'ta sistem proxy ayarı için yönetici izni istenebilir; uygulama bunu ekranda bildirir.
- Linux'ta GNOME `gsettings` yoksa otomatik ayar yapılamaz; ekranda uyarı gösterilir ve tarayıcıyı `127.0.0.1:8080` olarak ayarlamanız söylenir.
- Bu bir IP gizleme aracı değildir; uzak sunucu kullanmaz.
- İleri ayar: `OZGURNET_PROXY_PORT` ve `OZGURNET_CONTROL_PORT` ortam değişkenleriyle portlar değiştirilebilir.
