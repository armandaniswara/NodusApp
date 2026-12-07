-- V2__rest_api_indexes_and_soft_delete.sql
-- Align objects.id with BIGSERIAL if legacy uuid column exists, add soft delete support, and partial unique index on books.slug

DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'objects'
          AND column_name = 'id' AND data_type = 'uuid'
    ) THEN
        DROP TABLE public.objects;
        CREATE TABLE public.objects (
            id BIGSERIAL PRIMARY KEY,
            page_id BIGINT NOT NULL,
            created_by BIGINT NOT NULL,
            content_md TEXT NOT NULL,
            position INT NOT NULL DEFAULT 0,
            created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
            updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
            deleted_at TIMESTAMP,
            CONSTRAINT fk_objects_page FOREIGN KEY (page_id) REFERENCES pages(id) ON DELETE CASCADE,
            CONSTRAINT fk_objects_created_by FOREIGN KEY (created_by) REFERENCES users(id)
        );
        CREATE INDEX idx_objects_page_id ON public.objects(page_id);
    END IF;
END $$;

ALTER TABLE objects
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMP;

ALTER TABLE books
    DROP CONSTRAINT IF EXISTS books_slug_key;

DROP INDEX IF EXISTS idx_books_slug;

CREATE UNIQUE INDEX IF NOT EXISTS uq_books_slug_active
    ON books(slug)
    WHERE deleted_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_books_title_fts
    ON books USING GIN (to_tsvector('simple', title));

CREATE INDEX IF NOT EXISTS idx_chapters_title_fts
    ON chapters USING GIN (to_tsvector('simple', title));

CREATE INDEX IF NOT EXISTS idx_pages_title_fts
    ON pages USING GIN (to_tsvector('simple', title));

CREATE INDEX IF NOT EXISTS idx_objects_content_fts
    ON objects USING GIN (to_tsvector('simple', content_md));
