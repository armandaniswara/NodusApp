package com.example.nodus.config;

import com.example.nodus.entity.User;
import com.example.nodus.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    public static final String DUMMY_USER_NAME = "Arman Daniswara";
    public static final String DUMMY_USER_EMAIL = "arman@nodus.local";

    public static final String SECOND_USER_NAME = "Rina Kusuma";
    public static final String SECOND_USER_EMAIL = "rina@nodus.local";

    private final UserRepository userRepository;
    private final JdbcTemplate jdbcTemplate;
    private final String demoSeedKey;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public DataSeeder(
            UserRepository userRepository,
            JdbcTemplate jdbcTemplate,
            @Value("${nodus.demo.seed-key:}") String demoSeedKey
    ) {
        this.userRepository = userRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.demoSeedKey = demoSeedKey;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        ensureSchemaCompatibility();
        if (demoSeedKey != null && !demoSeedKey.isBlank()) {
            seedDummyUser(DUMMY_USER_NAME, DUMMY_USER_EMAIL, demoSeedKey);
            seedDummyUser(SECOND_USER_NAME, SECOND_USER_EMAIL, demoSeedKey);
        }
    }

    private void ensureSchemaCompatibility() {
        jdbcTemplate.execute("""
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
                """);
        jdbcTemplate.execute("ALTER TABLE objects ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMP");
        jdbcTemplate.execute("ALTER TABLE books DROP CONSTRAINT IF EXISTS books_slug_key");
        jdbcTemplate.execute("DROP INDEX IF EXISTS idx_books_slug");
        jdbcTemplate.execute("CREATE UNIQUE INDEX IF NOT EXISTS uq_books_slug_active ON books(slug) WHERE deleted_at IS NULL");
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_books_title_fts ON books USING GIN (to_tsvector('simple', title))");
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_chapters_title_fts ON chapters USING GIN (to_tsvector('simple', title))");
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_pages_title_fts ON pages USING GIN (to_tsvector('simple', title))");
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_objects_content_fts ON objects USING GIN (to_tsvector('simple', content_md))");
    }

    private void seedDummyUser(String name, String email, String rawKey) {
        User user = userRepository.findByName(name).orElse(null);
        if (user == null) {
            user = new User();
            user.setName(name);
            user.setEmail(email);
            user.setPassword(passwordEncoder.encode(rawKey));
            userRepository.saveAndFlush(user);
            log.info("Dummy user '{}' berhasil dibuat", name);
        } else if (user.getDeletedAt() != null
                || user.getPassword() == null
                || !user.getPassword().startsWith("$2")
                || !passwordEncoder.matches(rawKey, user.getPassword())) {
            user.setDeletedAt(null);
            user.setPassword(passwordEncoder.encode(rawKey));
            userRepository.saveAndFlush(user);
            log.info("Dummy user '{}' berhasil diperbarui dengan hash BCrypt", name);
        }
    }
}
