# Panduan Pengujian & Demonstrasi Rilis - Nodus

Dokumen ini berisi langkah-langkah operasional terstruktur untuk menjalankan pengujian menyeluruh, build dan deployment Docker Compose, demonstrasi fitur utama (CRUD, pengurutan, Markdown, pencarian, REST API, dan persistensi data), pelaporan hasil pengujian, hingga penetapan rilis kepada pembimbing.

---

## Prasyarat Sebelum Demonstrasi

1. **Docker Desktop** dalam keadaan aktif.
2. **JDK 25** terpasang di host lokal (untuk menjalankan Maven test).
3. Pastikan tidak ada proses Spring Boot lokal yang masih memakai port `8080` sebelum menjalankan Docker Compose full stack:
   ```powershell
   Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue
   ```
4. Buka PowerShell di direktori proyek:
   ```powershell
   cd C:\Armen\Java\nodus
   ```

---

## Langkah 2: Jalankan Seluruh Pengujian

Pastikan database PostgreSQL Docker menyala terlebih dahulu agar integration test dan smoke test dapat terhubung:

```powershell
# Nyalakan container PostgreSQL untuk pengujian
docker compose up -d postgres
docker compose ps
```

Jalankan seluruh suite pengujian (85 test pada 16 kelas: unit test CRUD, validasi, reorder, pencarian, Markdown & sanitasi HTML/XSS, integration test 28 endpoint REST API, dan 5 skenario smoke test):

```powershell
# Jalankan seluruh 85 test
.\mvnw.cmd test
```

> Jika ingin menunjukkan kelompok pengujian secara terpisah:
> ```powershell
> # Khusus Unit Test Markdown Rendering & Sanitasi HTML/XSS (7 test)
> .\mvnw.cmd test "-Dtest=MarkdownServiceTest"
>
> # Khusus Smoke Test End-to-End (5 test)
> .\mvnw.cmd test "-Dtest=SmokeTest"
>
> # Khusus REST API Integration Test
> .\mvnw.cmd test "-Dtest=RestApiIntegrationTest"
> ```

**Hasil yang diharapkan:**
- Output Maven menampilkan `Tests run: 85, Failures: 0, Errors: 0, Skipped: 0` dan `BUILD SUCCESS`.

---

## Langkah 3: Build Docker Image dari Versi Source Code Rilis

Validasi file `docker-compose.yml` lalu bangun image Docker `nodus-app:latest` dari source code terbaru:

```powershell
# (Opsional) Salin template konfigurasi jika belum memiliki .env
Copy-Item .env.example .env

# Validasi sintaks Docker Compose
docker compose config --quiet

# Build ulang image dari Dockerfile (multi-stage JDK 25 -> JRE 25 Alpine)
docker compose build
```

**Hasil yang diharapkan:**
- Kedua stage (`build` dan `runtime`) selesai tanpa error dan image `nodus-app:latest` terbentuk.

---

## Langkah 4: Jalankan Docker Compose Stack pada Environment Demonstrasi

Hentikan proses Spring Boot lokal (jika masih berjalan di port `8080`), lalu jalankan stack penuh (`nodus-postgres` + `nodus-app`):

```powershell
docker compose up -d
docker compose ps
```

Tunggu hingga kedua container berstatus `healthy` (sekitar 15-30 detik):

```powershell
docker compose logs --tail=40 app
```

**Hasil yang diharapkan:**
- `nodus-postgres` berstatus `Up ... (healthy)` pada port `5433 -> 5432`.
- `nodus-app` berstatus `Up ... (healthy)` pada port `8080 -> 8080`.
- Web UI dapat diakses di `http://localhost:8080` dan Swagger UI di `http://localhost:8080/swagger-ui.html`.

---

## Langkah 5: Verifikasi Flyway Migration dan Koneksi PostgreSQL

Periksa kesiapan database PostgreSQL, riwayat migrasi Flyway (`V1` hingga `V5`), serta keberadaan seluruh tabel utama:

```powershell
# 1. Cek koneksi dan status ready PostgreSQL
docker exec nodus-postgres pg_isready -U postgres -d nodus

# 2. Verifikasi riwayat migrasi Flyway (V1 sampai V5 harus success = t)
docker exec nodus-postgres psql -U postgres -d nodus -c "SELECT installed_rank, version, description, script, success FROM flyway_schema_history ORDER BY installed_rank;"

# 3. Verifikasi tabel utama dan jumlah data aktif
docker exec nodus-postgres psql -U postgres -d nodus -c "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public' ORDER BY table_name;"
docker exec nodus-postgres psql -U postgres -d nodus -c "SELECT (SELECT count(*) FROM users WHERE deleted_at IS NULL) AS users, (SELECT count(*) FROM books WHERE deleted_at IS NULL) AS books, (SELECT count(*) FROM chapters WHERE deleted_at IS NULL) AS chapters, (SELECT count(*) FROM pages WHERE deleted_at IS NULL) AS pages, (SELECT count(*) FROM objects WHERE deleted_at IS NULL) AS objects;"
```

**Hasil yang diharapkan:**
- `pg_isready` mengembalikan `accepting connections`.
- `flyway_schema_history` menampilkan migrasi `V1` sampai `V5` (`V5__add_description_to_chapters_and_pages.sql`) dengan status `success = t`.
- Kelima tabel (`users`, `books`, `chapters`, `pages`, `objects`) aktif dan terhubung.

---

## Langkah 6: Demonstrasi Pembuatan Book, Chapter, Page, dan Object

1. Buka browser ke `http://localhost:8080` (otomatis diarahkan ke `/login`).
2. Login menggunakan akun demo:
   - **Email:** `arman@nodus.local`
   - **Password:** `kmzwa8awa`
3. Pada halaman **Kelola Buku** (`/ui/books`), buat **Book** baru melalui form **Tambah Buku**:
   - **Judul:** `Panduan Demo Rilis Nodus`
   - **Slug URL:** kosongkan (akan otomatis dibuat menjadi `panduan-demo-rilis-nodus`)
   - **Deskripsi:** `Buku uji demonstrasi CRUD, pengurutan, Markdown, pencarian, dan persistensi data.`
   - Klik **Simpan**.
4. Klik buku `Panduan Demo Rilis Nodus` dari sidebar kiri atau daftar **Koleksi Aktif** untuk membuka tampilan baca 3 kolom.
5. Klik **+ Tambah Chapter** di bawah area konten:
   - **Judul:** `Bab 1: Pengenalan Sistem`
   - **Deskripsi:** `Gambaran umum arsitektur dan alur kerja dokumentasi.`
   - Klik **Simpan**.
   - Ulangi untuk membuat Chapter kedua: `Bab 2: Panduan Operasional`.
6. Di dalam `Bab 1: Pengenalan Sistem`, klik **+ Tambah Page**:
   - **Judul:** `Konfigurasi Awal`
   - **Deskripsi:** `Langkah dasar menyiapkan lingkungan kerja.`
   - Klik **Simpan**.
   - Ulangi untuk membuat Page kedua: `Verifikasi Layanan`.
7. Di dalam Page `Konfigurasi Awal`, klik **+ Tambah Blok Konten**, masukkan contoh Markdown:
   ```markdown
   ### Ringkasan Layanan

   Aplikasi Nodus mendukung **dokumentasi hierarkis**, *pencarian cepat*, dan `REST API`.

   - Buku sebagai koleksi utama
   - Chapter dan Page lengkap dengan deskripsi
   - Blok konten Markdown dengan tombol salin kode

   ```bash
   docker compose up -d
   ```
   ```
   Lalu klik **Simpan**. Tambahkan juga blok kedua agar fitur pengurutan blok dapat didemonstrasikan.
8. Tunjukkan pula fitur **edit inline** dengan mengklik langsung judul atau deskripsi Chapter/Page, ubah teksnya, lalu tekan `Enter` / klik luar (status berubah menjadi tersimpan).

---

## Langkah 7: Ubah Urutan Konten Saat Demonstrasi

1. **Ubah urutan Chapter / Page / Object** di halaman detail buku (`/ui/books/{id}`):
   - Arahkan kursor ke ikon drag handle (6 titik) di samping kiri judul Chapter, Page, atau Blok Konten.
   - Seret (drag-and-drop) `Bab 2: Panduan Operasional` ke atas `Bab 1: Pengenalan Sistem`, atau tukar urutan dua Page / dua Blok Konten.
   - Perhatikan bahwa sidebar kanan (**Daftar Isi**) ikut mencerminkan struktur yang baru.
2. **Ubah urutan Book** di halaman **Kelola Buku** (`/ui/books`):
   - Seret drag handle pada salah satu buku di **Koleksi Aktif** ke posisi baru.
3. **Verifikasi persistensi urutan:**
   - Tekan `F5` (refresh browser) dan tunjukkan bahwa posisi terbaru tetap tersimpan di PostgreSQL.

---

## Langkah 8: Tampilkan Hasil Rendering Markdown dan Pencarian

1. **Rendering Markdown:**
   - Pada blok konten yang baru dibuat di langkah 6, tunjukkan hasil render: heading (`###`), teks **tebal**, *miring*, inline `code`, bullet list, serta blok kode dengan tombol **Salin**.
   - Tunjukkan juga navigasi **Daftar Isi** di sidebar kanan (klik item untuk smooth scroll + scroll-spy aktif) dan kartu navigasi **Sebelumnya / Selanjutnya** di bagian bawah halaman buku.
2. **Pencarian Full-Text:**
   - Klik kotak pencarian di tengah header (atau tekan `Ctrl + K`), ketik `hierarkis` atau `Demo Rilis`, lalu tekan `Enter`.
   - Pada halaman **Pencarian Full-Text** (`/ui/search`), demonstrasikan:
     - Filter berdasarkan tipe entitas (`Book`, `Chapter`, `Page`, `Object`).
     - Filter berdasarkan Buku tertentu.
     - Klik salah satu hasil pencarian untuk langsung melompat ke halaman/blok terkait.

---

## Langkah 9: Tunjukkan Operasi REST API Melalui Swagger UI

1. Buka `http://localhost:8080/swagger-ui.html`.
2. **Login untuk mendapatkan Bearer token:**
   - Buka grup **Auth** -> `POST /auth/login` -> klik **Try it out**.
   - Isi request body:
     ```json
     {
       "email": "arman@nodus.local",
       "password": "kmzwa8awa"
     }
     ```
   - Klik **Execute** -> pastikan status `200 OK` -> salin nilai field `token`.
3. **Authorize di Swagger UI:**
   - Klik tombol **Authorize** di kanan atas, tempel token pada kolom `bearerAuth` (tanpa kata `Bearer`), klik **Authorize**, lalu **Close**.
4. **Uji endpoint utama:**
   - `GET /me` -> verifikasi profil `Arman Daniswara` (`200 OK`).
   - `GET /books?page=1&size=20` -> verifikasi `Panduan Demo Rilis Nodus` muncul dalam daftar (`200 OK`).
   - `GET /search?q=Demo` -> verifikasi hasil pencarian Full-Text via API (`200 OK`).
   - `PATCH /books/{book_id}` pada salah satu buku milik `Rina Kusuma` (misalnya ID `71`) -> tunjukkan kontrol akses kepemilikan mengembalikan **`403 Forbidden`** dengan format error JSON standar.
5. **Verifikasi kontrak OpenAPI bersih:**
   - Buka `http://localhost:8080/v3/api-docs` dan tunjukkan bahwa hanya 28 endpoint REST API yang terpublikasi (rute Web UI `/ui/**` disembunyikan dengan `@Hidden`).

---

## Langkah 10: Buat Ulang Container dan Tunjukkan Data Tetap Tersedia

Uji persistensi volume Docker (`postgres_data`) dengan menghapus seluruh container lalu membuatnya ulang:

```powershell
# 1. Hapus kedua container dan jaringan (JANGAN pakai flag -v agar volume tetap utuh)
docker compose down

# 2. Pastikan tidak ada container nodus yang berjalan
docker compose ps

# 3. Buat ulang dan nyalakan container baru dari image yang sama
docker compose up -d
docker compose ps
```

**Verifikasi setelah container baru berstatus `healthy`:**
1. Jalankan query pengecekan langsung di PostgreSQL:
   ```powershell
   docker exec nodus-postgres psql -U postgres -d nodus -c "SELECT id, title, slug FROM books WHERE deleted_at IS NULL AND slug = 'panduan-demo-rilis-nodus';"
   ```
2. Buka `http://localhost:8080`, login ulang sebagai `Arman Daniswara` (karena sesi token in-memory ter-reset saat container dibuat ulang), lalu buka kembali buku `Panduan Demo Rilis Nodus`.
3. Tunjukkan kepada pembimbing bahwa seluruh **Book, Chapter, Page, Object, deskripsi, dan urutan terbaru** tetap tersimpan utuh.

---

## Langkah 11: Laporan Hasil Pengujian dan Keterbatasan Aplikasi

### Ringkasan Hasil Pengujian Otomatis (`.\mvnw.cmd test`)

| Kategori Pengujian | Kelas Test | Jumlah Test | Status |
| :--- | :--- | :---: | :---: |
| Unit Test Layanan CRUD, Kepemilikan, & Reorder | `AuthServiceTest`, `BookServiceTest`, `ChapterServiceTest`, `PageServiceTest`, `ObjectServiceTest`, `CurrentUserServiceTest`, `ServiceSupportTest` | 48 | Lulus |
| Unit Test Pencarian Full-Text | `SearchServiceTest` | 5 | Lulus |
| Unit Test Markdown Rendering & Sanitasi HTML (XSS) | `MarkdownServiceTest` | 7 | Lulus |
| Unit Test Keamanan Interceptor & Error Handling | `AuthInterceptorTest`, `GlobalExceptionHandlerTest` | 9 | Lulus |
| Unit Test & Integration Test Web UI | `WebUiControllerUnitTest`, `WebUiControllerTest` | 12 | Lulus |
| Integration Test 28 Endpoint REST API & Context | `RestApiIntegrationTest`, `NodusApplicationTests` | 2 | Lulus |
| Smoke Test Website End-to-End | `SmokeTest` | 5 | Lulus |
| **Total** | **16 Kelas Test** | **85 Test** | **85/85 Lulus (0 Gagal)** |

### Keterbatasan Aplikasi yang Dilaporkan Secara Transparan

1. **Autentikasi & Sesi:** Password akun demo di tabel `users` masih plaintext (belum di-hash dengan BCrypt/Argon2) dan token sesi disimpan di `ConcurrentHashMap` dalam memori JVM sehingga restart container memutus sesi login aktif.
2. **Keamanan Web UI Lanjutan:** Belum menggunakan Spring Security penuh (belum ada CSRF token pada form POST, atribut `Secure`/`SameSite` pada cookie, dan terminasi HTTPS/TLS).
3. **Manajemen Akun & Pemulihan Data:** Belum tersedia halaman registrasi user baru, ganti password, maupun menu Trash/Restore untuk memulihkan data yang telah di-soft-delete.
4. **Pencarian & Skala Sidebar:** Full-Text Search memakai konfigurasi `'simple'` (belum mendukung stemming Bahasa Indonesia atau fuzzy matching `pg_trgm`) dan sidebar memuat hingga 100 Book pertama.
5. **Observabilitas & CI/CD:** Belum dilengkapi Spring Boot Actuator/Prometheus metrics maupun pipeline CI/CD otomatis.

---

## Langkah 12: Penyelesaian Review, Penetapan Versi Rilis, dan Serah Terima

### Checklist Finalisasi Rilis

- [ ] Seluruh temuan review dari pembimbing telah dicatat dan diperbaiki.
- [ ] Seluruh pengujian (`.\mvnw.cmd test`) lulus `85/85` setelah perbaikan terakhir.
- [ ] Image Docker terbaru sudah di-build ulang (`docker compose build`) dan diverifikasi berjalan sehat (`docker compose up -d && docker compose ps`).
- [ ] Data uji demo yang tidak perlu dibersihkan (atau database di-backup memakai `pg_dump -Fc` sesuai panduan di `README.md`).
- [ ] Versi rilis ditetapkan (misalnya tag `v1.0.0` pada repositori Git):
  ```powershell
  git status
  git tag -a v1.0.0 -m "Release v1.0.0: Nodus Knowledge Base"
  ```
- [ ] Paket serah terima lengkap tersedia di repositori:
  - Source code aplikasi (`src/main/` & `src/test/`)
  - Konfigurasi container (`Dockerfile`, `docker-compose.yml`, `.env.example`, `.dockerignore`)
  - Migrasi database (`src/main/resources/db/migration/V1` sampai `V5`)
  - Dokumentasi lengkap (`README.md`, `DEMO_TESTING.md`, `Endpoint.md`, `DESIGN.md`)
