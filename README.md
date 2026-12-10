# Baladang

**asisten ladang** — pengingat jadwal rawat jagung, catatan biaya, dan laba
rugi, offline, data di HP sendiri.

Aplikasi Android ringan (WebView) untuk mencatat lahan jagung dan mengingatkan
perawatan penting: pupuk, penyiangan, semprot gulma, sampai panen. Dilengkapi
kalkulator biaya dan pembukuan panen.

## Fitur

### Jadwal & pengingat

- 2+ lahan, jadwal otomatis dari **tanggal tanam** (HST), umur 105 hari
- Timeline 7 tahap + panduan singkat tiap tahap
- Checklist per tugas, penanda **terlambat**, bintang 1–3 (tepat waktu)
- **Simpan ke kalender HP** → alarm otomatis jam 06.00
- Notifikasi harian pagi & malam, disesuaikan cuaca
- Bagikan ringkasan jadwal lewat WhatsApp

### Kebun bergaya Harvest Moon

- Satu kartu = satu lahan, dengan panggung kecil: langit ikut jam, awan
  bergerak, jagung tumbuh & bergoyang sesuai HST, hujan mengikuti prakiraan
- Efek panen (konfeti) dan **streak** harian
- **Level petani**, XP, dan 6 lencana
- Mode **Sederhana** untuk mematikan animasi (HP lambat / hemat baterai)

### Pembukuan

- Parameter biaya per lahan (bibit, pupuk, herbisida, perlakuan benih,
  bensin, semprot, konsumsi, upah panen/pikul/ojek)
- Pupuk otomatis: **rasio sak per kg bibit**, Pemupukan I 40% (H20),
  Pemupukan II sisanya (H45)
- **Preset simulasi hasil**: 650 / 800 / 1.000 kg per kg bibit
- **Bon tengkulak 2 tahap** (bon awal + bon upah panen)
- Dua angka terpisah: **laba bersih kebun** vs **cash in hand**
- Rincian komponen biaya, margin, rata-rata kg/sak
- **Album kebun** (arsip musim) dan **ekspor CSV**
- Backup/restore `.json`

### Lain-lain

- **Offline** untuk data; internet hanya untuk cuaca (Open-Meteo) & peta
- Tanpa iklan, tanpa pelacak, tanpa library eksternal

## Jadwal HST

| HST | Tugas                                  |
| --- | -------------------------------------- |
| 0   | Tugal / tanam                          |
| 7   | Cek tumbuh + penyulaman                |
| 20  | Pemupukan I + semprot gulma + cek ulat |
| 45  | Pemupukan II (pra-bunga)               |
| 60  | Rempel daun tua                        |
| 98  | Semprot gulma pra-panen (H-7)          |
| 105 | Panen & penimbangan                    |

> Catatan musim hujan: jangan memupuk saat tanah tergenang (Urea tercuci),
> dan semprot butuh 4–6 jam tanpa hujan.

## Biaya standar (bisa diubah per lahan)

| Komponen                       | Default                            |
| ------------------------------ | ---------------------------------- |
| Bibit                          | Rp 130.000/kg                      |
| Pupuk                          | Rp 150.000/sak, 1 sak per kg bibit |
| Herbisida pra-tugal            | Rp 65.000                          |
| Regen / Antracol               | Rp 35.000 / Rp 85.000              |
| Convey (penyiangan)            | Rp 360.000                         |
| Bensin babat                   | 5 L × Rp 18.000                    |
| Semprot H-7                    | Rp 65.000                          |
| Konsumsi & tak terduga         | Rp 150.000                         |
| Upah panen / kuli pikul / ojek | Rp 14.000 + 6.000 + 5.000 per sak  |

## Rumus

- Modal pra-panen = bibit + pupuk + herbisida + perlakuan benih + Convey +
  bensin + semprot + konsumsi + biaya lain
- Biaya pasca-panen = jumlah sak × tarif per sak
- Laba bersih kebun = penjualan − modal − biaya pasca-panen
- Cash in hand = penjualan − bon awal − bon panen (− biaya pasca-panen bila
  tidak ditalangi bon)

## Build

APK dibangun otomatis di GitHub Actions (`.github/workflows/build.yml`),
karena toolchain Android tidak tersedia di Termux.

- `minSdk 23`, `targetSdk 34`, Java 17, tanpa library eksternal
- APK tanpa native lib → jalan di perangkat 32-bit maupun 64-bit
- Hasil build ada di tab **Actions** → artifact `baladang-debug`

## Struktur

```
app/src/main/assets/index.html        # seluruh UI + logika (offline)
app/src/main/java/com/baladang/app/   # WebView + jembatan kalender/cuaca
```

Data disimpan di `localStorage` WebView (folder data aplikasi). Format data
sudah v3; data versi lama (v1/v2) dimigrasi otomatis saat dibuka.

## Uji

```sh
node ~/baladang_test.js
```

Menguji migrasi v1/v2 → v3, rumus biaya/laba/cash, jadwal HST, bintang, XP,
lencana, CSV, dan render tiap tab.
