# Plan: Pembuatan REST API Nodus (28 Endpoint)

**Cakupan Ketat:** Hanya mengimplementasikan **28 endpoint** yang tertera pada spesifikasi (`AUTH`, `BOOKS`, `CHAPTERS`, `PAGES`, `OBJECTS`, `SEARCH`). Tidak ada endpoint lain di luar daftar ini.

---

## 1. Daftar Lengkap Endpoint (28 Endpoint)

### 1.1 AUTH (3 Endpoint)

| Method | Endpoint | Fungsi |
|---|---|---|
| `POST` | `/auth/login` | Login, mengembalikan token |
| `POST` | `/auth/logout` | Mencabut token saat ini |
| `GET` | `/me` | Profile user yang sedang login |

### 1.2 BOOKS (6 Endpoint)

| Method | Endpoint | Fungsi |
|---|---|---|
| `GET` | `/books` | Daftar semua book |
| `POST` | `/books` | Membuat book |
| `GET` | `/books/{book_id}` | Melihat detail book |
| `PATCH` | `/books/{book_id}` | Mengubah book |
| `DELETE` | `/books/{book_id}` | Menghapus book |
| `PUT` | `/books/reorder` | Mengurutkan ulang book |

### 1.3 CHAPTERS (6 Endpoint)

| Method | Endpoint | Fungsi |
|---|---|---|
| `GET` | `/books/{book_id}/chapters` | Daftar semua chapter |
| `POST` | `/books/{book_id}/chapters` | Membuat chapter |
| `GET` | `/chapters/{chapter_id}` | Melihat detail satu chapter |
| `PATCH` | `/chapters/{chapter_id}` | Mengubah chapter |
| `DELETE` | `/chapters/{chapter_id}` | Menghapus chapter |
| `PUT` | `/books/{book_id}/chapters/reorder` | Mengurutkan ulang chapters |

### 1.4 PAGES (6 Endpoint)

| Method | Endpoint | Fungsi |
|---|---|---|
| `GET` | `/chapters/{chapter_id}/pages` | Daftar semua page dalam chapter |
| `POST` | `/chapters/{chapter_id}/pages` | Membuat page |
| `GET` | `/pages/{page_id}` | Detail Page, opsional beserta Object-nya (`?include=objects`) |
| `PATCH` | `/pages/{page_id}` | Mengubah page |
| `DELETE` | `/pages/{page_id}` | Menghapus page |
| `PUT` | `/chapters/{chapter_id}/pages/reorder` | Mengurutkan ulang page |

### 1.5 OBJECTS (6 Endpoint)

| Method | Endpoint | Fungsi |
|---|---|---|
| `GET` | `/pages/{page_id}/objects` | Daftar semua object dalam page |
| `POST` | `/pages/{page_id}/objects` | Membuat object |
| `GET` | `/objects/{object_id}` | Melihat detail satu object |
| `PATCH` | `/objects/{object_id}` | Mengubah isi Markdown atau data lain |
| `DELETE` | `/objects/{object_id}` | Menghapus object |
| `PUT` | `/pages/{page_id}/objects/reorder` | Mengurutkan ulang object |

### 1.6 SEARCH (1 Endpoint)

| Method | Endpoint | Fungsi |
|---|---|---|
| `GET` | `/search` | Pencarian Full-Text lintas Book, Chapter, Page, dan Object (`q`, `type`, `bookId`, `page`, `size`) |

---

## 2. Urutan Fase Pengerjaan

| Fase | Komponen | Tujuan |
|---|---|---|
| **Fase A** | Kerangka Error (`@RestControllerAdvice`), Migrasi DB, & OpenAPI/Swagger | Menyiapkan format respons error seragam (`400`, `401`, `403`, `404`, `409`, `500`) dan dokumentasi |
| **Fase B** | Modul `AUTH` (`/auth/login`, `/auth/logout`, `/me`) & Token Filter | Autentikasi berbasis Bearer token, pencabutan token (revocation), dan ekstraksi user aktif |
| **Fase C** | Modul `BOOKS` (CRUD + `PUT /books/reorder`) | Mengelola `Book` milik user yang sedang login beserta pengurutan ulangnya |
| **Fase D** | Modul `CHAPTERS`, `PAGES`, `OBJECTS` (CRUD + Reorder tiap level) | Mengelola hierarki dokumen berlapis, `?include=objects` pada `GET /pages/{page_id}`, dan soft delete berantai |
| **Fase E** | Verifikasi & Pengujian End-to-End | Memastikan ke-27 endpoint berjalan sesuai kontrak dan tidak ada endpoint ekstra |

---

## 3. Rincian Teknis per Bagian

### 3.1 Autentikasi & Manajemen Token (`AUTH`)

- **`POST /auth/login`**:
  - Request DTO: `LoginRequest(String emailOrUsername, String password)` (atau `email` & `password`).
  - Memverifikasi kredensial terhadap tabel `users` (yang `deleted_at IS NULL`).
  - Mengembalikan `200 OK` dengan `AuthTokenResponse(String token, String tokenType, LocalDateTime expiresAt, UserProfileResponse user)`.
- **`POST /auth/logout`**:
  - Membaca header `Authorization: Bearer <token>`.
  - Mencabut (revoke) token saat ini dari penyimpanan token aktif sehingga token tersebut tidak bisa dipakai lagi.
  - Mengembalikan `204 No Content`.
- **`GET /me`**:
  - Mengembalikan `200 OK` berisi `UserProfileResponse(Long id, String name, String email, LocalDateTime createdAt, LocalDateTime updatedAt)` dari user yang sedang login.
- **Filter Autentikasi**:
  - Memvalidasi `Authorization: Bearer <token>` untuk endpoint terproteksi.
  - Jika token tidak ada, tidak valid, atau sudah dicabut via `/auth/logout`, kembalikan `401 Unauthorized` (`code: "unauthorized"`).

### 3.2 DTO & Validasi Request

- Menggunakan Java `record` untuk seluruh Request dan Response DTO:
  - **Auth**: `LoginRequest`, `AuthTokenResponse`, `UserProfileResponse`
  - **Books**: `CreateBookRequest`, `UpdateBookRequest`, `BookResponse`
  - **Chapters**: `CreateChapterRequest`, `UpdateChapterRequest`, `ChapterResponse`
  - **Pages**: `CreatePageRequest`, `UpdatePageRequest`, `PageResponse` (dengan field opsional `List<ObjectResponse> objects` saat `?include=objects`)
  - **Objects**: `CreateObjectRequest`, `UpdateObjectRequest`, `ObjectResponse`
  - **Shared**: `ReorderRequest(List<Long> ids)`, `PagedResponse<T>`
- Aturan validasi (`jakarta.validation`):
  - `title` (`Book`, `Chapter`, `Page`): `@NotBlank`, `@Size(max = 200)` pada `POST`; opsional (`null` = tidak diubah, tetapi tidak boleh string kosong) pada `PATCH`.
  - `slug` (`Book`): opsional, `@Pattern("^[a-z0-9]+(?:-[a-z0-9]+)*$")`, `@Size(max = 100)`. Jika tidak dikirim saat `POST /books`, dibuat otomatis dari `title`. Jika bentrok dengan `Book` aktif lain, kembalikan `409 Conflict` (`slug_conflict`).
  - `contentMd` (`Object`): `@NotNull` pada `POST`, opsional pada `PATCH`.
  - `ids` (`ReorderRequest`): `@NotEmpty`, tidak boleh mengandung `null` atau ID duplikat.

### 3.3 Aturan Service Layer & Pengurutan (`Reorder`)

- **Pembuatan Item (`POST`)**:
  - Mengunci baris induk dengan `PESSIMISTIC_WRITE` (`User` saat membuat `Book`, `Book` saat membuat `Chapter`, `Chapter` saat membuat `Page`, `Page` saat membuat `Object`) untuk mencegah duplikasi `position`.
  - Mengisi `position = maxPosition + 1`.
  - Mengisi `user_id` / `created_by` dari user yang sedang login.
- **Pengurutan Ulang (`PUT .../reorder`)**:
  - Berlaku untuk ke-4 level:
    1. `PUT /books/reorder` (mengurutkan `Book` aktif milik user)
    2. `PUT /books/{book_id}/chapters/reorder` (mengurutkan `Chapter` aktif dalam `Book`)
    3. `PUT /chapters/{chapter_id}/pages/reorder` (mengurutkan `Page` aktif dalam `Chapter`)
    4. `PUT /pages/{page_id}/objects/reorder` (mengurutkan `Object` aktif dalam `Page`)
  - Validasi ketat sebelum menyimpan: daftar `ids` tidak boleh ada duplikat dan harus sama persis dengan himpunan ID anak aktif di bawah induk tersebut. Jika tidak sesuai, tolak dengan `400 Bad Request` (`invalid_reorder`).
  - Memperbarui `position` menjadi `1, 2, 3, ...` dalam satu transaksi dan mengembalikan `204 No Content`.
- **Soft Delete Berantai (`DELETE`)**:
  - `DELETE /books/{book_id}` menandai `deleted_at` pada `Book` beserta seluruh `Chapter`, `Page`, dan `Object` di bawahnya.
  - `DELETE /chapters/{chapter_id}` menandai `deleted_at` pada `Chapter` beserta seluruh `Page` dan `Object` di bawahnya.
  - `DELETE /pages/{page_id}` menandai `deleted_at` pada `Page` beserta seluruh `Object` di bawahnya.
  - `DELETE /objects/{object_id}` menandai `deleted_at` pada `Object`.
  - Data yang sudah di-soft-delete tidak pernah muncul pada endpoint `GET` mana pun.

### 3.4 Format Error Konsisten

Seluruh error ditangani oleh satu `GlobalExceptionHandler` (`@RestControllerAdvice`):
- `400 Bad Request`: `validation_failed`, `malformed_request`, `invalid_reorder`
- `401 Unauthorized`: `unauthorized` (belum login / token tidak valid / sudah logout)
- `403 Forbidden`: `forbidden`
- `404 Not Found`: `not_found` (item atau induk tidak ditemukan / sudah dihapus)
- `409 Conflict`: `slug_conflict`, `conflict`
- `500 Internal Server Error`: `internal_error`

---

## 4. Checklist Kriteria Selesai

- [ ] 3 endpoint `AUTH` (`/auth/login`, `/auth/logout`, `/me`) berfungsi penuh dengan token revocation.
- [ ] 6 endpoint `BOOKS` (CRUD + `PUT /books/reorder`) berfungsi.
- [ ] 6 endpoint `CHAPTERS` (CRUD + `PUT /books/{book_id}/chapters/reorder`) berfungsi.
- [ ] 6 endpoint `PAGES` (CRUD termasuk `?include=objects` + `PUT /chapters/{chapter_id}/pages/reorder`) berfungsi.
- [ ] 6 endpoint `OBJECTS` (CRUD + `PUT /pages/{page_id}/objects/reorder`) berfungsi.
- [ ] 1 endpoint `SEARCH` (`GET /search`) berfungsi dengan PostgreSQL Full-Text Search.
- [ ] Tidak ada endpoint lain di luar 28 endpoint di atas.
- [ ] Semua error memakai satu format JSON konsisten.
- [ ] Semua endpoint terdokumentasi di Swagger UI / OpenAPI.
