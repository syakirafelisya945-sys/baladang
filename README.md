# Baladang

**asisten ladang** — pengingat jadwal rawat jagung, offline, data di HP sendiri.

Aplikasi Android ringan (WebView) untuk mencatat lahan jagung dan mengingatkan
perawatan penting: pupuk, penyiangan, semprot hama, sampai panen.

## Fitur

- 2+ lahan, jadwal otomatis dari **tanggal tanam** (HST), umur 105 hari
- Hitung kebutuhan pupuk: **1 karung per kg benih**, Urea : Phonska = **1 : 2**
  - Pupuk 1 (H-11): semua Phonska + 1/3 Urea
  - Pupuk 2 (H-29): sisa Urea
- Checklist per tugas, penanda **terlambat**
- **Simpan ke kalender HP** → alarm otomatis jam 06.00 (tidak perlu buka app)
- Bagikan ringkasan jadwal lewat WhatsApp
- **Offline total**, tanpa izin internet, data di perangkat

## Jadwal HST

| HST | Tugas                       |
| --- | --------------------------- |
| 0   | Tugal / tanam               |
| 7   | Cek tumbuh + penyulaman     |
| 11  | Pupuk 1                     |
| 18  | Penyiangan / kored          |
| 29  | Pupuk 2 + pembumbunan       |
| 38  | Semprot hama 1              |
| 48  | Semprot hama 2 (bila perlu) |
| 62  | Cek penggerek tongkol       |
| 78  | Cek akhir + persiapan panen |
| 105 | Panen                       |

> Catatan musim hujan: jangan memupuk saat tanah tergenang (Urea tercuci),
> dan semprot butuh 4–6 jam tanpa hujan.

## Build

APK dibangun otomatis di GitHub Actions (`.github/workflows/build.yml`),
karena toolchain Android tidak tersedia di Termux.

- `minSdk 23`, `targetSdk 34`, Java 17, tanpa library eksternal
- APK tanpa native lib → jalan di perangkat 32-bit maupun 64-bit

Hasil build ada di tab **Actions** → artifact `baladang-debug`.

## Struktur

```
app/src/main/assets/index.html        # seluruh UI + logika (offline)
app/src/main/java/com/baladang/app/   # WebView + jembatan kalender
```

Data disimpan di `localStorage` WebView (folder data aplikasi).
