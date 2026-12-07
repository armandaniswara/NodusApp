# Plan: Tahap REST API Nodus

**Deliverable:** REST API dan dokumentasi OpenAPI.

**Kriteria selesai:** Endpoint CRUD, pengurutan, dan pencarian berfungsi serta tercantum dalam dokumentasi OpenAPI.

**Asumsi:** Spring Boot 3, JPA, PostgreSQL. Entity dan migrasi dari tahap sebelumnya sudah ada. Prefix endpoint: `/api/v1`.

---

## 1. Keputusan sebelum mulai

| Keputusan | Pilihan | Dampak |
|---|---|---|
| Sumber `created_by` | Auth sudah ada, atau user tetap (seed) sementara | Tanpa auth, service butuh "user saat ini" sementara yang nanti diganti |
| Bentrok slug | Tolak dengan `409`, atau tambah `-2` otomatis | Memengaruhi service dan dokumentasi error |
| Kode status validasi | `400` untuk semua input tidak valid, atau `422` | Dipakai konsisten di error handler |
| Bahasa pencarian | Konfigurasi `simple` (aman) atau `indonesian` bila tersedia | Memengaruhi index pencarian |

---

## 2. Urutan pengerjaan

Nomor langkah (1-9) mengikuti daftar tugas. Urutan pengerjaannya berbeda: error handler dan Swagger dinyalakan lebih awal agar setiap endpoint langsung bisa dicoba.

| Fase | Isi | Alasan |
|---|---|---|
| A | Kerangka error (6) dan Swagger kosong (7) | Semua kode berikutnya melempar dan menampilkan error lewat sini |
| B | Book dari ujung ke ujung: DTO (2), service (1), CRUD (3) | Satu irisan penuh untuk menetapkan pola |
| C | Chapter, Page, Object dengan pola Book | Mengulang pola yang sudah terbukti |
| D | Pengurutan (4) | Butuh data anak yang sudah ada |
| E | Pencarian (5) | Butuh data dan index |
| F | Dokumentasi rinci (8) | Anotasi dirapikan setelah perilaku endpoint stabil |
| G | Verifikasi menyeluruh (9) | Penutup |

---

## 3. Rincian per langkah

### 3.1 Service layer

- [ ] Satu service per entitas: `BookService`, `ChapterService`, `PageService`, `ObjectService`, ditambah `SearchService`. Semua logika bisnis ada di sini, controller tidak berisi aturan.
- [ ] Tugas service:
  - Memastikan induk ada sebelum membuat anak.
  - Membuat slug dari judul dan menangani bentrok.
  - Mengisi `position` item baru (urutan terakhir ditambah satu).
  - Mengisi `created_by` dari user saat ini.
  - Menjalankan soft delete beserta turunannya.
- [ ] `@Transactional` di service. Operasi baca memakai `readOnly = true`.
- [ ] Error domain dilempar sebagai exception: `NotFoundException`, `SlugConflictException`, `InvalidReorderException`.
- [ ] Saat membuat item atau mengurutkan ulang, kunci baris induk (`PESSIMISTIC_WRITE`) agar request bersamaan tidak menghasilkan `position` yang sama.

**Selesai jika:** setiap aturan bisnis ada di service dan bisa diuji tanpa HTTP.

### 3.2 DTO dan validasi request

- [ ] Pakai Java `record` untuk `CreateXRequest`, `UpdateXRequest`, dan `XResponse`. Entity tidak pernah keluar dari service.
- [ ] Aturan validasi (`jakarta.validation`):
  - `title`: `@NotBlank`, `@Size(max = 200)`.
  - `slug` (opsional): `@Pattern("^[a-z0-9]+(?:-[a-z0-9]+)*$")`, `@Size(max = 100)`.
  - `contentMd`: `@NotNull`, dengan batas ukuran yang disepakati.
  - `ids` pada reorder: `@NotEmpty`.
- [ ] Untuk PATCH, semua field di `UpdateRequest` boleh `null`, dan `null` berarti tidak diubah.
- [ ] Mapper entity ke DTO ditulis manual atau dengan MapStruct.
- [ ] Respons memuat `id`, `slug`, `position`, waktu, dan id induk. `createdBy` hanya id-nya kecuali ada kebutuhan menampilkan nama.

**Selesai jika:** input kosong, terlalu panjang, atau slug berformat salah ditolak sebelum menyentuh service.

### 3.3 Endpoint CRUD

Membuat dan menampilkan daftar anak bersarang di bawah induk. Baca, ubah, dan hapus satu item memakai id langsung.

| Resource | Endpoint |
|---|---|
| Book | `GET/POST /books`, `GET/PATCH/DELETE /books/{id}` |
| Chapter | `GET/POST /books/{bookId}/chapters`, `GET/PATCH/DELETE /chapters/{id}` |
| Page | `GET/POST /chapters/{chapterId}/pages`, `GET/PATCH/DELETE /pages/{id}` |
| Object | `GET/POST /pages/{pageId}/objects`, `GET/PATCH/DELETE /objects/{id}` |

- [ ] Semua endpoint koleksi memakai pagination (`page`, `size`) dan diurutkan berdasarkan `position`.
- [ ] `POST` mengembalikan `201` dengan header `Location`. `DELETE` mengembalikan `204`.
- [ ] `GET /pages/{id}` menerima `?include=objects` agar satu Page bisa diambil lengkap dengan isinya.
- [ ] Data yang sudah di-soft-delete tidak pernah muncul di respons.

**Selesai jika:** 20 endpoint CRUD menjalankan siklus buat, baca, ubah, hapus tanpa error.

### 3.4 Pengurutan ulang

| Endpoint | Fungsi |
|---|---|
| `PUT /books/{bookId}/chapters/reorder` | Urutan Chapter dalam Book |
| `PUT /chapters/{chapterId}/pages/reorder` | Urutan Page dalam Chapter |
| `PUT /pages/{pageId}/objects/reorder` | Urutan Object dalam Page |

- [ ] Body: `{ "ids": ["id-b", "id-a", "id-c"] }`. Server memberi `position` 1, 2, 3, dan seterusnya sesuai urutan itu.
- [ ] Validasi sebelum menyimpan: tidak ada id ganda, semua id milik induk yang sama, dan daftarnya sama persis dengan anak yang ada saat ini. Jika tidak, tolak seluruh request dengan `400` tanpa mengubah apa pun.
- [ ] Seluruh pembaruan `position` berjalan dalam satu transaksi.
- [ ] Respons `204`.

**Selesai jika:** urutan baru muncul pada `GET` berikutnya, dan request dengan id kurang, lebih, atau salah induk ditolak tanpa mengubah data.

### 3.5 Pencarian

- [ ] `GET /search?q=...&type=page,object&bookId=...&page=1&size=20`. Parameter `type` dan `bookId` opsional.
- [ ] Cari di judul (Book, Chapter, Page) dan isi (`content_md` pada Object) dengan full-text search PostgreSQL. Tambahkan index di migrasi:

```sql
CREATE INDEX idx_pages_title_fts ON pages
    USING GIN (to_tsvector('simple', title));
CREATE INDEX idx_objects_content_fts ON objects
    USING GIN (to_tsvector('simple', content_md));
```

- [ ] Isi setiap hasil: tipe, id, judul, potongan teks yang cocok (`ts_headline`), dan jalur induk (Book > Chapter > Page).
- [ ] Batasi panjang minimum `q` (misalnya 2 karakter), abaikan baris yang sudah dihapus, dan urutkan berdasarkan relevansi.
- [ ] Alternatif yang lebih sederhana untuk tahap awal: `ILIKE` dengan index `pg_trgm`.

**Selesai jika:** kata yang ada di judul maupun isi Markdown ditemukan, dan data terhapus tidak muncul.

### 3.6 Format error yang konsisten

Satu `@RestControllerAdvice` yang menghasilkan format yang sama untuk semua error:

```json
{
  "status": 400,
  "error": {
    "code": "validation_failed",
    "message": "Input tidak valid",
    "details": [{ "field": "title", "message": "tidak boleh kosong" }]
  },
  "path": "/api/v1/books",
  "timestamp": "2026-11-20T17:19:00+07:00"
}
```

| Penyebab | Status | `code` |
|---|---|---|
| Validasi gagal, JSON rusak, reorder tidak valid | 400 | `validation_failed`, `malformed_request`, `invalid_reorder` |
| Belum login (jika auth ada) | 401 | `unauthorized` |
| Tidak punya akses | 403 | `forbidden` |
| Item tidak ditemukan | 404 | `not_found` |
| Slug bentrok, pelanggaran constraint | 409 | `slug_conflict`, `conflict` |
| Error tak terduga | 500 | `internal_error` |

- [ ] Pesan 500 tidak membocorkan detail internal (stack trace, pesan SQL). Log lengkap hanya ke server.
- [ ] Alternatif standar: `ProblemDetail` (RFC 9457) bawaan Spring 6.

**Selesai jika:** semua jalur error menghasilkan bentuk JSON yang sama, tanpa halaman error bawaan Spring.

### 3.7 OpenAPI dan Swagger UI

- [ ] Tambahkan dependensi `springdoc-openapi-starter-webmvc-ui`. Swagger UI di `/swagger-ui.html`, spesifikasi di `/v3/api-docs`.
- [ ] Satu bean `OpenAPI` berisi judul, versi, deskripsi, dan (jika ada auth) skema keamanan bearer.
- [ ] Kelompokkan endpoint dengan `@Tag`: Books, Chapters, Pages, Objects, Search.
- [ ] Di produksi, matikan atau lindungi Swagger UI lewat `springdoc.swagger-ui.enabled`.
- [ ] Ekspor spesifikasi ke `openapi.yaml` dan masukkan ke repositori (unduh dari `/v3/api-docs.yaml` atau pakai plugin Maven springdoc).

**Selesai jika:** Swagger UI terbuka dan menampilkan semua endpoint.

### 3.8 Dokumentasi request, response, dan status code

Untuk setiap endpoint:

- [ ] `@Operation(summary, description)` menjelaskan fungsinya.
- [ ] `@ApiResponse` untuk setiap status yang mungkin, dengan skema yang tepat (sukses dan error).
- [ ] `@Schema(description, example)` pada field DTO agar contoh di Swagger UI berisi nilai yang masuk akal, bukan `"string"`.
- [ ] Respons error yang berulang (400, 404, 409, 500) didefinisikan sekali lewat `OperationCustomizer` atau anotasi bersama.

Ringkasan status code:

| Jenis | Sukses | Kemungkinan error |
|---|---|---|
| Daftar | 200 | 404 (induk tidak ada) |
| Detail | 200 | 404 |
| Buat | 201 | 400, 404 (induk), 409 |
| Ubah (PATCH) | 200 | 400, 404, 409 |
| Hapus | 204 | 404 |
| Reorder | 204 | 400, 404 |
| Cari | 200 | 400 (`q` kosong atau terlalu pendek) |

**Selesai jika:** setiap endpoint di Swagger UI menampilkan request, response sukses, dan semua status error yang relevan.

### 3.9 Verifikasi lewat Swagger UI

Jalankan satu skenario berurutan, bukan menguji endpoint terpisah:

- [ ] Buat Book, lalu Chapter, tiga Page, dan beberapa Object. Pastikan Chapter, Page, dan Object tidak bisa dibuat tanpa induk.
- [ ] Tampilkan daftar di tiap level dan pastikan urutan sesuai `position`.
- [ ] Ubah judul Page dengan PATCH dan pastikan field lain tidak berubah.
- [ ] Urutkan ulang Page lalu Object, dan pastikan hasil `GET` mengikuti urutan baru.
- [ ] Cari kata dari judul dan dari isi Markdown, dan pastikan hasilnya muncul dengan jalur induk.
- [ ] Hapus Chapter lalu pastikan Page dan Object di bawahnya hilang dari semua `GET` dan dari pencarian.
- [ ] Uji error: `title` kosong (400), id tidak ada (404), slug sama (409), reorder dengan id kurang (400). Semua berformat sama.
- [ ] Catat endpoint yang tidak muncul, contoh Swagger yang tidak valid, atau status yang tidak sesuai dokumentasi.

Disarankan menambah integration test (MockMvc dengan Testcontainers PostgreSQL) untuk skenario yang sama agar verifikasi bisa diulang otomatis.

---

## 4. Checklist kriteria selesai

- [ ] 20 endpoint CRUD (Book, Chapter, Page, Object) berfungsi.
- [ ] 3 endpoint reorder berfungsi dan menolak input tidak valid.
- [ ] Pencarian menemukan judul dan isi, dan tidak menampilkan data terhapus.
- [ ] Semua error memakai satu format.
- [ ] Semua endpoint tampil di Swagger UI dengan request, response, dan status code yang benar.
- [ ] File `openapi.yaml` ada di repositori.
- [ ] Skenario verifikasi (3.9) lulus dari awal sampai akhir.

---

## 5. Risiko

| Risiko | Penanganan |
|---|---|
| Soft delete berantai tidak menyentuh turunan | Tangani di service dalam satu transaksi, uji dengan data berlapis |
| Slug unik bertabrakan dengan soft delete | Unique index parsial (`WHERE deleted_at IS NULL`) |
| N+1 query pada `GET` dengan relasi | Gunakan projection atau `join fetch` |
| `position` ganda saat request bersamaan | Kunci baris induk saat membuat dan mengurutkan ulang |
| Dokumentasi tidak sinkron dengan kode | Nyalakan Swagger di fase A dan periksa setiap menambah endpoint |
