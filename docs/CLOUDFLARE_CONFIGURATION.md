# Pointing Cloudflare Zero Trust

URL kandidat ialah `https://smtp.akmadnudin.com/api/v1/send-otp`. Lakukan langkah ini secara manual setelah persetujuan.

1. Periksa pemakaian hostname dan record DNS saat ini. Pastikan router Traefik untuk host tersebut mencapai layanan delivery pada port internal 8080.
2. Pada Cloudflare Zero Trust, pilih tunnel aktif yang memiliki rute privat ke Traefik. Tambahkan Published application dengan hostname smtp.akmadnudin.com dan path `^/api/v1/send-otp$`. Gunakan origin HTTP atau HTTPS Traefik yang sudah dapat diakses connector. Pertahankan Host header smtp.akmadnudin.com, path, body, dan ketiga header webhook. Untuk origin HTTPS gunakan nama sertifikat yang sesuai dan validasi TLS.
3. Periksa record DNS yang dibuat tunnel. Jika dikelola terpisah, arahkan CNAME proxied ke `<tunnel-id>.cfargotunnel.com` sesudah memeriksa konflik hostname.
4. Sediakan jalur mesin ke mesin untuk POST webhook. Login interaktif Cloudflare Access atau challenge browser menghalangi Supabase. Batasi pengecualian yang disetujui ke path webhook. Simpan health check di jaringan privat. Matikan cache dan pencatatan body di jalur hook.
5. Uji dari luar dengan request tanpa signature berikut. Respons aplikasi yang diharapkan adalah 401 JSON. Redirect login atau 404 menunjukkan routing perlu diperiksa.

```sh
curl -i -H 'Content-Type: application/json' -d '{}' https://smtp.akmadnudin.com/api/v1/send-otp
```

[Cloudflare Published Applications](https://developers.cloudflare.com/cloudflare-one/networks/connectors/cloudflare-tunnel/routing-to-tunnel/)
