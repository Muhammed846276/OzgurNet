# ÖzgürNet iOS

Android'dekiyle aynı davranan tek uygulama: açılınca tek büyük **AÇ / KAPAT** düğmesi görünür; AÇ, yerel DPI-bypass proxy'sini başlatıp HTTP/HTTPS trafiğini ona yönlendirir.

## Derleme
Bu ortamda imzalı `.ipa` üretilemez; iOS uygulaması **Mac + Xcode + Apple Developer hesabı** gerektirir. Kaynaklar hazır:

```bash
export TEAM_ID=ABCDE12345   # kendi Apple Developer Team ID'niz
./build.sh
```

`build.sh` XcodeGen ile projeyi oluşturur ve Xcode'u açar. Hedef: **OzgurNet**.

## İçerik
- `OzgurNetApp.swift` / `ContentView.swift` — Android ile aynı sade arayüz ve tek düğme.
- `PacketTunnelProvider.swift` — Network Extension tüneli; yerel proxy'yi başlatır ve HTTP/HTTPS proxy ayarlarını `127.0.0.1:8080` yapar.
- `Sources/OzgurNetCore/` — `NWListener` tabanlı yerel proxy çekirdeği.
- `AppIcon.appiconset/` — yeni ÖzgürNet logosu.

## Gereken yetki
App ve extension hedeflerinde `com.apple.developer.networking.vpn.api = allow-vpn` entitlement'ı var. Apple Developer hesabınızda **Network Extension / VPN** yetkisinin etkin olması gerekir. Gerçek cihazda çalıştırmak için imzalama otomatik yapılır.

> Not: Bu tünel HTTP/HTTPS trafiğini yerel proxy'ye yönlendirir; UDP/oyun trafiğini tünel içine almaz (Android sürümündeki Roblox davranışı korunur).
