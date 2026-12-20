# ÖzgürNet

Tek dokunuşla çalışan, yerel (sunucusuz) DPI-bypass aracı.  
Trafiği uzak bir sunucuya göndermeden, cihazın içindeki yerel proxy üzerinden geçirir ve bağlantının ilk paketini parçalara bölerek basit DPI engellerini aşmayı dener.

> Not: Bu proje sansür/engelleme koşullarına göre her ağda çalışmayabilir. Yalnızca yasal ve meşru kullanım için tasarlanmıştır.

## Platformlar

| Platform | Durum | Konum |
|---|---|---|
| Android (VPN modu, tek tuş) | Hazır | [`android/`](android/) |
| Windows / Linux / macOS (yerel proxy, GUI + CLI) | Hazır | [`desktop/`](desktop/) |
| iOS (Swift Package API / çekirdek) | API hazır (uygulama değil) | [`ios-api/`](ios-api/) |

## Android
- VpnService tabanlı yerel VPN (uzak sunucu yok).
- Sadece HTTP/HTTPS trafiği yerel proxy’ye yönlendirilir; oyun/UDP trafiği etkilenmez.
- DNS’e dokunmaz (Özel DNS / Private DNS ile uyumlu).
- Tek tuş: **AÇ / KAPAT**.

Derleme (bu repo ortamındaki araçla): `bash build-apk.sh android` (Bkz. `android/` notları) veya kendi Android ortamınızda kaynakları derleyin.

## Masaüstü (Windows / Linux / macOS)
Python 3 ile çalışan yerel proxy.

```bash
cd desktop
python ozgurnet.py --port 8080 --split 1
```

Sonra sistem/tarayıcı HTTP & HTTPS proxy’sini `127.0.0.1:8080` olarak ayarlayın.

Tek tuşlu arayüz:
```bash
python ozgurnet_gui.py
```

- `--split 1` en agresif parçalama (varsayılan). Bazı ağlarda `2` veya `4` denenebilir.
- Windows’ta `.bat`, Linux/macOS’ta `.sh` başlatıcıları mevcuttur.

## iOS (API)
`ios-api/` içinde Swift Package olarak çekirdek DPI-fragment proxy bulunur (`OzgurNetCore`).  
iOS’ta tam VPN uygulaması yapmak Apple **Network Extension (Packet Tunnel / NEAppProxyProvider)** yetkisi ve Xcode imzalama gerektirir; bu repoda bu yetkiyi gerektirmeyen çekirdek API sağlanır. Bu API, bir Network Extension içinde yerel proxy olarak kullanılmak üzere tasarlanmıştır.

## Nasıl çalışır
1. Cihazda `127.0.0.1` üzerinde yerel bir proxy başlar.
2. HTTP `CONNECT` / HTTP istekleri bu proxy’ye gelir.
3. Proxy hedefe bağlanır, ilk giden payload’u küçük parçalara bölerek gönderir.
4. Böylece bazı DPI sistemlerinin SNI/Host incelemesi zorlaşır.

## Güvenlik / Sınırlar
- Uzak sunucu yok, trafik üçüncü bir servise gitmez.
- Bir VPN/anonymizer değildir; IP gizlemez.
- Yalnızca basit DPI’larda işe yarayabilir.

## Lisans
MIT
