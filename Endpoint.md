# Daftar Endpoint REST API Nodus

Total: **28 / 28 endpoint** telah diimplementasikan dan terverifikasi melalui integration test (`RestApiIntegrationTest`) serta Swagger UI (`http://localhost:8080/swagger-ui.html`).

> **Akun Dummy Default:**
> - `name`: `Arman Daniswara`
> - `password`: `kmzwa8awa`

---

## 1. AUTH (3 / 3)

- [x] `POST /auth/login` — Login user dan mengembalikan Bearer token (`200 OK`, Public)
- [x] `POST /auth/logout` — Mencabut Bearer token yang sedang aktif (`204 No Content`, Bearer Token)
- [x] `GET /me` — Mengambil profil user yang sedang login (`200 OK`, Bearer Token)

---

## 2. BOOKS (6 / 6)

- [x] `GET /books` — Daftar semua Book milik user dengan pagination dan urut `position` (`200 OK`, Bearer Token)
- [x] `POST /books` — Membuat Book baru (`201 Created`, Bearer Token)
- [x] `GET /books/{book_id}` — Melihat detail satu Book (`200 OK`, Bearer Token)
- [x] `PATCH /books/{book_id}` — Mengubah sebagian field Book (`200 OK`, Bearer Token)
- [x] `DELETE /books/{book_id}` — Menghapus Book beserta turunannya via soft delete (`204 No Content`, Bearer Token)
- [x] `PUT /books/reorder` — Mengurutkan ulang Book aktif milik user (`204 No Content`, Bearer Token)

---

## 3. CHAPTERS (6 / 6)

- [x] `GET /books/{book_id}/chapters` — Daftar semua Chapter dalam Book (`200 OK`, Bearer Token)
- [x] `POST /books/{book_id}/chapters` — Membuat Chapter baru di dalam Book (`201 Created`, Bearer Token)
- [x] `GET /chapters/{chapter_id}` — Melihat detail satu Chapter (`200 OK`, Bearer Token)
- [x] `PATCH /chapters/{chapter_id}` — Mengubah sebagian field Chapter (`200 OK`, Bearer Token)
- [x] `DELETE /chapters/{chapter_id}` — Menghapus Chapter beserta turunannya via soft delete (`204 No Content`, Bearer Token)
- [x] `PUT /books/{book_id}/chapters/reorder` — Mengurutkan ulang Chapter dalam Book (`204 No Content`, Bearer Token)

---

## 4. PAGES (6 / 6)

- [x] `GET /chapters/{chapter_id}/pages` — Daftar semua Page dalam Chapter (`200 OK`, Bearer Token)
- [x] `POST /chapters/{chapter_id}/pages` — Membuat Page baru di dalam Chapter (`201 Created`, Bearer Token)
- [x] `GET /pages/{page_id}` — Detail Page, mendukung `?include=objects` (`200 OK`, Bearer Token)
- [x] `PATCH /pages/{page_id}` — Mengubah sebagian field Page (`200 OK`, Bearer Token)
- [x] `DELETE /pages/{page_id}` — Menghapus Page beserta Object-nya via soft delete (`204 No Content`, Bearer Token)
- [x] `PUT /chapters/{chapter_id}/pages/reorder` — Mengurutkan ulang Page dalam Chapter (`204 No Content`, Bearer Token)

---

## 5. OBJECTS (6 / 6)

- [x] `GET /pages/{page_id}/objects` — Daftar semua Object dalam Page (`200 OK`, Bearer Token)
- [x] `POST /pages/{page_id}/objects` — Membuat Object (konten Markdown) di dalam Page (`201 Created`, Bearer Token)
- [x] `GET /objects/{object_id}` — Melihat detail satu Object (`200 OK`, Bearer Token)
- [x] `PATCH /objects/{object_id}` — Mengubah isi Markdown atau field lain Object (`200 OK`, Bearer Token)
- [x] `DELETE /objects/{object_id}` — Menghapus Object via soft delete (`204 No Content`, Bearer Token)
- [x] `PUT /pages/{page_id}/objects/reorder` — Mengurutkan ulang Object dalam Page (`204 No Content`, Bearer Token)

---

## 6. SEARCH (1 / 1)

- [x] `GET /search` — Pencarian Full-Text (`q`, `type`, `bookId`, `page`, `size`) lintas Book, Chapter, Page, dan Object (`200 OK`, Bearer Token)
