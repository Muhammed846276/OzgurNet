# Otomatik imzalı IPA derleme

`ios/build-ios.workflow.yml.example`, macOS runner üzerinde ÖzgürNet'i derleyip imzalar ve IPA'yı seçtiğin GitHub Release'e yükler.

## 1. GitHub Secrets

Repo → **Settings → Secrets and variables → Actions → New repository secret**:

| Secret | Ne |
|---|---|
| `APPLE_TEAM_ID` | Apple Developer Team ID (ör. `ABCDE12345`) |
| `IOS_SIGNING_CERT_P12_BASE64` | Distribution sertifikasının `.p12` dosyası, base64 (satır sonları yok) |
| `IOS_SIGNING_CERT_PASSWORD` | `.p12` parolası |
| `IOS_APP_PROFILE_BASE64` | Ana uygulama provisioning profile, base64 |
| `IOS_APP_PROFILE_NAME` | Profilin **adı** (ör. `OzgurNet App`) |
| `IOS_TUNNEL_PROFILE_BASE64` | Network Extension için provisioning profile, base64 |
| `IOS_TUNNEL_PROFILE_NAME` | O profilin adı (ör. `OzgurNet Tunnel`) |
| `IOS_CODE_SIGN_IDENTITY` *(opsiyonel)* | Varsayılan: `iPhone Distribution` |

Mac'te base64 üretmek için:

```bash
base64 -i sertifika.p12 | tr -d '\n'
base64 -i OzgurNet_App.mobileprovision | tr -d '\n'
base64 -i OzgurNet_Tunnel.mobileprovision | tr -d '\n'
```

Profil bundle ID'leri şu olmalı:
- `com.buddyapps.ozgurnet`
- `com.buddyapps.ozgurnet.tunnel`

Her iki profil de **Network Extension / VPN** yetkisini içermeli. Ad-hoc dağıtımda cihaz UDID'si profile ekli olmalı.

## 2. Çalıştırma

GitHub → **Actions → Build iOS IPA → Run workflow**:

- `release_tag`: `v2.1.0`
- `method`: `ad-hoc` (sideload/AltStore) veya `app-store` (TestFlight)

Bittiğinde `OzgurNet-2.1.0.ipa` release'e eklenir.

> Bu workflow secret'lar olmadan çalışmaz; imza olmadan iPhone'a kurulabilir IPA üretmek mümkün değildir.
