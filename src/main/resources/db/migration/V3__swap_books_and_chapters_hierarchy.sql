-- V3__swap_books_and_chapters_hierarchy.sql
-- Swap hierarchy from User -> Book -> Chapter -> Page -> Object
-- to User -> Chapter -> Book -> Page -> Object while preserving all existing data.

-- 1. Drop foreign keys referencing books and chapters
ALTER TABLE pages DROP CONSTRAINT IF EXISTS fk_pages_chapter;
ALTER TABLE chapters DROP CONSTRAINT IF EXISTS fk_chapters_book;
ALTER TABLE chapters DROP CONSTRAINT IF EXISTS fk_chapters_created_by;
ALTER TABLE books DROP CONSTRAINT IF EXISTS fk_books_user;

-- 2. Drop existing indexes on books, chapters, and pages
DROP INDEX IF EXISTS idx_books_user_id;
DROP INDEX IF EXISTS uq_books_slug_active;
DROP INDEX IF EXISTS idx_books_title_fts;
DROP INDEX IF EXISTS idx_chapters_book_id;
DROP INDEX IF EXISTS idx_chapters_title_fts;
DROP INDEX IF EXISTS idx_pages_chapter_id;

-- 3. Swap table names atomically via temporary name
ALTER TABLE books RENAME TO _tmp_swap_chapters;
ALTER TABLE chapters RENAME TO books;
ALTER TABLE _tmp_swap_chapters RENAME TO chapters;

-- 4. Swap primary key constraint names
ALTER TABLE chapters RENAME CONSTRAINT books_pkey TO _tmp_chapters_pkey;
ALTER TABLE books RENAME CONSTRAINT chapters_pkey TO books_pkey;
ALTER TABLE chapters RENAME CONSTRAINT _tmp_chapters_pkey TO chapters_pkey;

-- 5. Swap primary key sequence names (regclass defaults follow OIDs automatically)
ALTER SEQUENCE IF EXISTS books_id_seq RENAME TO _tmp_chapters_id_seq;
ALTER SEQUENCE IF EXISTS chapters_id_seq RENAME TO books_id_seq;
ALTER SEQUENCE IF EXISTS _tmp_chapters_id_seq RENAME TO chapters_id_seq;

-- 6. Rename foreign key columns on child tables
ALTER TABLE books RENAME COLUMN book_id TO chapter_id;
ALTER TABLE pages RENAME COLUMN chapter_id TO book_id;

-- 7. Recreate foreign keys for User -> Chapter -> Book -> Page
ALTER TABLE chapters
    ADD CONSTRAINT fk_chapters_user FOREIGN KEY (user_id) REFERENCES users(id);

ALTER TABLE books
    ADD CONSTRAINT fk_books_chapter FOREIGN KEY (chapter_id) REFERENCES chapters(id) ON DELETE CASCADE;

ALTER TABLE books
    ADD CONSTRAINT fk_books_created_by FOREIGN KEY (created_by) REFERENCES users(id);

ALTER TABLE pages
    ADD CONSTRAINT fk_pages_book FOREIGN KEY (book_id) REFERENCES books(id) ON DELETE CASCADE;

-- 8. Recreate indexes and FTS GIN indexes
CREATE INDEX IF NOT EXISTS idx_chapters_user_id ON chapters(user_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_chapters_slug_active
    ON chapters(slug)
    WHERE deleted_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_chapters_title_fts
    ON chapters USING GIN (to_tsvector('simple', title));

CREATE INDEX IF NOT EXISTS idx_books_chapter_id ON books(chapter_id);

CREATE INDEX IF NOT EXISTS idx_books_title_fts
    ON books USING GIN (to_tsvector('simple', title));

CREATE INDEX IF NOT EXISTS idx_pages_book_id ON pages(book_id);
