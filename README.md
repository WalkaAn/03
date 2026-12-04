# Sidik Suara (v0.3 - nada)

Aplikasi pengamat suara untuk menyelaraskan mata dengan telinga. Sumber suara: berkas **WAV** (mis. rekaman DbxComp).
Aplikasi Kotlin murni (tanpa kode native), terpasang berdampingan dengan DbxComp.

## Baru di v0.3 (nada)
Tab **Nada**: pengubah yang **hanya menyentuh nada** (bentuk rongga/formant dan tempo dijaga), bukan kecepatan biasa.
- **Nada**: geser tetap ±12 semiton (langkah 0,5). **Lurus**: meluruskan garis nada menuju nada tengahnya (0-100%). **Getar**: kedalaman (sen) dan laju (Hz) yang membengkokkan garis nada menurut waktu.
- Tekan **Render** (di potongan hasil Capture, maksimum 60 detik; hasil mono): potongan diproses lalu diputar. **Putar: asli / hasil** berpindah. Buka tab **Spektrogram** setelah Render untuk melihat garis harmonik yang bergeser atau bengkok.
- **Meter kebocoran** (tertulis di tab Nada): setelah proses, aplikasi mengukur ulang nada tengah (Hz dan semiton), beda bentuk spektrum (dB), perubahan tempo (%), perubahan bagian bernada (%), dan perubahan keserakan (HNR, dB). Kalau satu kenop menggeser faktor lain, meter menunjukkannya.
- Mesin: pelacak nada gaya YIN + TD-PSOLA (nada digeser dengan menyusun ulang butir satu-dua periode; tempo tidak berubah karena butir diulang atau dilewati). Bagian yang tidak bernada disalin apa adanya.
- Hasil uji di JVM (suara sintetis): geser +4, -5, +7 semiton terukur tepat (selisih < 0,01 semiton), tempo berubah 0,00%, HNR bergeser < 0,3 dB; garis nada diluruskan sampai sebaran 5,5 Hz -> 0,06 Hz; getar 60 sen @ 5 Hz terukur 40,7 sen rms (harapan sekitar 42). Beda spektrum: 3,3 dB (+4), 1,5 dB (-5), 7,2 dB (+7), dan tidak lebih besar dari suara ideal yang dinyanyikan langsung pada nada baru (3,2; 1,4; 9,4 dB); kecepatan biasa memberi 10,2 dB dan tempo -20,6%.
- Batas jujur: diuji pada suara sintetis satu penutur, belum pada suara nyata. TD-PSOLA bisa berbunyi kasar pada geseran besar atau suara bernada tidak jelas. Belum ada: kenop tempo saja, kenop bentuk spektrum saja (formant), pengukur keserakan yang lebih halus, menyimpan hasil nada bersama Peta.

## Baru di v0.2 (ulir)
- **Capture = rekaman potongan.** Hasil capture tidak hanya pola; potongan rekamannya disimpan dan diputar **berulang** (tombol *Putar: potongan / semua*). Saat **Simpan Peta**, potongan ikut disimpan sebagai `nama.clip.wav` dan ikut kembali saat **Muat Peta**.
- **Tab Spektrogram**: waktu ke samping, frekuensi ke atas (linear), terang = kuat. Pada suara bernada, harmonik tampil sebagai garis sejajar yang mengalir (ulir). Kenop **Kontras** dan **Terang** berperan seperti kontras/kecerahan foto. Tombol *Tampil: setelah EQ / asli* memperlihatkan bahwa EQ hanya mengubah terang garis, bukan letaknya. Ketuk grafik untuk melompat; garis hijau = posisi putar; garis kuning pendek di tepi kiri = frekuensi pita EQ.
- **Kecepatan putar 0,5x - 2x**: nada dan waktu berubah bersamaan (letak dan jarak garis ikut bergeser). Dipakai untuk mencari kecepatan di mana "id" suara patah menurut telinga. Pembacaan dengan interpolasi linear, EQ dipasang sesudahnya.
- Dugaan yang diuji, belum terbukti: id suara ada pada geometri ulir (jarak, lengkung, awal dan akhir), bukan pada warna frekuensinya.
- Belum ada: kenop nada saja / formant saja (rencana v0.3), menggeser titik ulir langsung di grafik.

## Cara pakai
1. **Buka WAV**, putar (▶). Tab **Umum** menampilkan spektrum langsung 20 Hz - 20 kHz: biru = sebelum EQ, hijau = sesudah EQ, ungu = pola tangkapan.
2. **● Capture mulai** lalu **■ Capture selesai** (selama berputar): hasilnya pola rata-rata (dB per Hz). Potongan yang hampir hening (di bawah -70 dBFS) dibuang.
3. Tab **Zoom** terbuka otomatis dan pita langsung dipasang. Grafik Zoom:
   - ungu = pola (garis tipis = mentah), kuning putus-putus = tiruan dari pita, merah = selisih tiruan vs pola, hijau = bentuk setelah digeser.
   - **Seret titik** pita: geser Hz dan tinggi dB. **Geser di area kosong**: menggulir jendela. **Cubit**: zoom frekuensi (cubit mendatar) dan dB (cubit tegak).
   - Pita hasil tangkapan menjadi EQ nyata hanya sebesar **selisih dari bentuk awalnya**: tanpa digeser, audio persis asli; digeser, langsung terdengar.
   - **EQ: Edit / Asli** membandingkan hasil geseran dengan aslinya saat memutar.
4. **Toleransi**: pita ditambah satu per satu di puncak selisih terbesar sampai selisih maksimum sekecil toleransi (default 2 dB) atau 24 pita. **Kehalusan** pola: 1/12 sampai 1 oktaf. Setelah mengubahnya, tekan **Pasang pita**.
5. **Simpan Peta / Muat Peta**: berkas `*.peta.json` di folder `Android/data/com.example.sidiksuara/files/Peta`.

## Batas v0.1 (jujur)
- Belum diuji di HP. Yang sudah diuji: mesin hitung (capture, pita otomatis, rantai EQ, pembaca WAV) lewat tes di JVM.
- Belum ada: penanda wilayah kunci dari kumpulan Peta, mikrofon langsung, impor/ekspor ke Peta DbxComp.
- WAV lebih dari 8 menit dipotong. WAV 24/32-bit dan float dibaca lalu dijadikan 16-bit.
- Laju sampel file dipakai untuk kurva dan EQ.
