# Keamanan

Secret webhook dan kunci SMTP dipisahkan. Gunakan jam sistem tersinkron. Verifikasi HMAC memakai perbandingan waktu konstan atas body asli. Pembatasan 60 event per menit berlaku setelah signature valid. ID hook disimpan selama sedikitnya 24 jam. Retensi dibersihkan saat ada permintaan valid berikutnya.

CipherBox menggunakan AES-256-GCM dengan nonce acak 12 byte dan tag 128 bit. UUID, host, port, username dan tipe enkripsi terikat sebagai authenticated data. Secret yang dipindah ke tujuan berbeda gagal dibuka. Simpan kunci dalam vault. Rotasi kunci memerlukan pengisian ulang kredensial seluruh profil memakai kunci baru dan perpindahan semua replika secara terkoordinasi.

Batasi akses database dan terminal hanya kepada operator terotorisasi. Role extapp yang sudah ada memiliki hak pengelolaan schema delivery untuk Flyway dan CLI. PostgreSQL memblokir akses PUBLIC pada database baru dan schema public. Lindungi backup serta jalur database privat.

TLS SMTP wajib, termasuk pemeriksaan sertifikat, hostname dan penolakan alamat privat. Input alamat hanya satu mailbox ASCII. Subject tetap, nilai HTML di-escape dan origin tautan berasal dari konfigurasi operator. Set LOG_LEVEL=INFO. Hindari trace HTTP, rekaman body, header signature, debug mail, dump heap, log parameter JDBC dan logging data autentikasi di proxy.

Kegagalan SMTP dan error internal menghasilkan pesan generik. SMTP bisa menerima pesan sebelum koneksi terputus. Periksa status lewat event_id. Pengiriman gagal atau tidak pasti memerlukan tindakan autentikasi baru.

## Administrasi profil

Batasi POST /api/v1/smtp-profiles ke jaringan privat. Gunakan token Bearer acak 32 byte berformat hex yang khusus untuk administrasi serta daftar pasangan host dan port SMTP yang diizinkan. Kosongkan SMTP_PROFILE_ADMIN_TOKEN untuk menutup API setelah provisioning bila diperlukan. Pertahankan router publik khusus webhook. Akses backend frontend memerlukan pemeriksaan hak admin sebelum meneruskan data profil.
