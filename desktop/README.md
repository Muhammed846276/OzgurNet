# ÖzgürNet Desktop

Yerel DPI-bypass proxy (Windows / Linux / macOS). Uzak sunucu yok.

## Çalıştırma
```bash
python ozgurnet.py --port 8080 --split 1
```
Sonra sistem veya tarayıcı HTTP/HTTPS proxy ayarını `127.0.0.1:8080` yapın.

## Tek tuşlu GUI
```bash
python ozgurnet_gui.py
```
AÇ/KAPAT ile yerel proxy’yi başlatır/durdurur. (GUI için `tkinter` gerekir; çoğu Python kurulumunda vardır.)

## Notlar
- `--split 1` en agresif (byte-byte). Gerekirse 2/4 deneyin.
- Bu bir IP gizleyici/VPN değildir; sadece yerel DPI parçalama proxy’sidir.
