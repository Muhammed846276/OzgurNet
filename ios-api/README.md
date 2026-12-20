# OzgurNet iOS API (Swift Package)

`OzgurNetCore`, yerel DPI-bypass proxy çekirdeğini Swift API olarak sunar.

## Neden sadece API?
iOS’ta sistem geneli trafik yakalamak için **Network Extension (Packet Tunnel / NEAppProxyProvider)** ve Apple’dan ilgili yetki (entitlement) + Xcode imzalama gerekir. Bu ortamda imzalı iOS uygulaması üretmek mümkün değil; bu yüzden yeniden kullanılabilir çekirdek API verildi.

## Kullanım
```swift
import OzgurNetCore

let proxy = OzgurNetProxy(config: .init(host: "127.0.0.1", port: 8080, split: 1))
try proxy.start()
// ... sistem/proxy trafiğini 127.0.0.1:8080'e yönlendirin (Network Extension içinde)
// proxy.stop()
```

## Entegrasyon fikri
- Bir `NEAppProxyProvider` içinde `OzgurNetProxy` başlatılır.
- Uygulama/extension trafiği yerel proxy’ye yönlendirilir.
- Çekirdek ilk payload’ı parçalara bölerek basit DPI incelemesini zorlaştırır.

> Not: Gerçek bir iOS VPN/Proxy uygulaması için Apple Developer hesabı, Network Extension yetkisi ve Xcode projesi gerekir.
