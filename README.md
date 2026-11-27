# Burp History Importer

Ekstensi Burp Suite buat bikin HTTP history kamu **persisten di Burp Community Edition**.

Masalahnya gini: Burp Community cuma support *temporary project* — Burp ditutup, history hilang semua. Ekstensi ini nutup gap-nya: **export hari ini → import besok**, semua history nyatu jadi satu tabel yang sama persis kaya HTTP history bawaan Burp.

## Kenapa ekstensi ini ada

- Burp Community gabisa save/buka project file (`.burp`) — itu fitur Pro
- Export bawaan Burp cuma ngasih file XML statis, yang gabisa "dibuka balik" jadi sesi utuh
- Ekstensi ini solusinya: import balik XML-nya ke tabel yang nyaman dibaca, tinggal klik kanan buat kirim ke Repeater/Intruder

## Fitur

- **Import satu atau banyak file XML sekaligus** — day 1 + day 2 + day 3 langsung nyatu jadi satu tabel
- **Tabel gaya HTTP history**: `# | Time | Method | Host | Path | Status | Len | MIME | Source`
- **Urut by waktu** (tiap file ke-tag pakai `exportTime` dari XML-nya; urutan asli dalam file tetep dipertahankan)
- **Viewer request/response lengkap** pakai HTTP editor bawaan Burp (ada syntax highlighting)
- **Pilihan layout editor**: Tabs / Horizontal / Vertical (kaya layout HTTP history di Burp)
- **Klik kanan**: Send to Repeater, Send to Intruder, Copy URL, Copy raw request
- **Dedupe opsional** — request yang identik persis (SHA-256) otomatis disaring antar semua file yang diimport

## Kebutuhan

- Burp Suite Community atau Pro yang support Montoya API (Burp 2023.1+)
- JDK 17+ (khusus buat build)

## Build

```bash
./build.sh
```

Hasilnya `history-importer.jar`. Jar montoya-api udah dibundel di `libs/`, jadi nggak perlu dependency lain.

## Install

1. Burp → **Extensions** → **Add**
2. Extension type: **Java**
3. Pilih `history-importer.jar`
4. Muncul tab baru **History Importer**

## Cara Pakai

**Sebelum beres hunting (export):**

1. Di **HTTP history**, select semua entry
2. Klik kanan → **Save items** → simpan sebagai XML (misal `day1.xml`)

**Sesi berikutnya (import):**

1. Load ekstensinya (atau biarkan tetap ke-load)
2. Tab **History Importer** → **Import XML...** → pilih satu atau banyak file XML
3. Browse tabel yang udah nyatu, klik entry buat liat request/response-nya
4. Klik kanan entry → **Send to Repeater / Intruder**

## Limitasi

- Export XML Burp **nggak nyimpen timestamp per-request**, jadi urutan antar file ngikutin `exportTime` masing-masing file (dalam satu file, urutan aslinya dipake)
- Data yang diimport cuma hidup selama sesi — import ulang file XML-nya tiap sesi (memang by design, ngikutin workflow export tadi)
- Item gabisa di-inject balik ke Proxy history / Site map asli Burp — API-nya emang nggak ngasih akses, jadi ekstensi ini punya tampilan paralel sendiri

## Disclaimer

Gunakan hanya di sistem yang punya izin untuk dites. Dan jaga file XML hasil export dengan baik — isinya raw request utuh, bisa jadi ada token session di dalamnya.
