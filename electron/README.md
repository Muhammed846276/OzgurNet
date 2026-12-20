# ÖzgürNet Electron kaynağı

Windows / macOS / Linux için gerçek masaüstü uygulamasının kaynağı. Kullanıcılar terminal görmez; uygulama açılınca Android'deki gibi büyük **AÇ / KAPAT** penceresi gelir.

## Yeniden derleme

```bash
npm install
npx icon-gen -i build/icon.svg -o build --ico --icns --ico-name icon --icns-name icon
npx electron-packager . OzgurNet --platform=linux   --arch=x64   --out=dist --icon=build/icon.png   --overwrite --asar
npx electron-packager . OzgurNet --platform=win32   --arch=x64   --out=dist --icon=build/icon.ico   --overwrite --asar
npx electron-packager . OzgurNet --platform=darwin  --arch=x64   --out=dist --icon=build/icon.icns  --overwrite --asar
npx electron-packager . OzgurNet --platform=darwin  --arch=arm64 --out=dist --icon=build/icon.icns  --overwrite --asar
python3 build-release.py
```

> Linux üzerinden Windows ikonu ayarlamak için Wine gerekir; bu ortamda ikon uygulanamadı, uygulama yine çalışır. macOS ve Linux ikonları uygulandı.

## Dosyalar
- `src/main.js` — yerel proxy, sistem proxy ayarı, IPC
- `src/index.html` — Android ile aynı arayüz
- `src/preload.js` — güvenli IPC köprüsü
- `build/icon.*` — logo
