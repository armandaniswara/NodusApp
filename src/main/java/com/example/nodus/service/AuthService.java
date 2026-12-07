package com.example.nodus.service;

import com.example.nodus.dto.AuthTokenResponse;
import com.example.nodus.dto.LoginRequest;
import com.example.nodus.dto.UserProfileResponse;
import com.example.nodus.entity.User;
import com.example.nodus.exception.UnauthorizedException;
import com.example.nodus.repository.UserRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class AuthService {

    public static final String SESSION_KEY_PREFIX = "nodus:session:";
    private static final String DEFAULT_JWT_SECRET = "nodus-lps-default-hmac-sha256-secret-key-2026-min-32-bytes";
    private static final long DEFAULT_TTL_HOURS = 24L;

    private final UserRepository userRepository;
    private final StringRedisTemplate redisTemplate;
    private final SecretKey signingKey;
    private final long ttlHours;
    private final Map<String, TokenSession> activeTokens = new ConcurrentHashMap<>();

    public AuthService(UserRepository userRepository) {
        this(userRepository, null, DEFAULT_JWT_SECRET, DEFAULT_TTL_HOURS);
    }

    @Autowired
    public AuthService(
            UserRepository userRepository,
            @Autowired(required = false) StringRedisTemplate redisTemplate,
            @Value("${nodus.jwt.secret:" + DEFAULT_JWT_SECRET + "}") String jwtSecret,
            @Value("${nodus.jwt.ttl-hours:24}") Long ttlHours
    ) {
        this.userRepository = userRepository;
        this.redisTemplate = redisTemplate;
        String effectiveSecret = (jwtSecret == null || jwtSecret.isBlank()) ? DEFAULT_JWT_SECRET : jwtSecret;
        this.signingKey = deriveHmacKey(effectiveSecret);
        this.ttlHours = (ttlHours != null && ttlHours > 0) ? ttlHours : DEFAULT_TTL_HOURS;
    }

    @Transactional(readOnly = true)
    public AuthTokenResponse login(LoginRequest request) {
        String email = request.email() == null ? "" : request.email().trim().toLowerCase(Locale.ROOT);
        if (email.isBlank() || !email.contains("@")) {
            throw new UnauthorizedException("Email atau password salah");
        }

        User user = userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull(email)
                .orElseThrow(() -> new UnauthorizedException("Email atau password salah"));

        if (!Objects.equals(user.getPassword(), request.password())) {
            throw new UnauthorizedException("Email atau password salah");
        }

        String jti = UUID.randomUUID().toString();
        Instant now = Instant.now();
        Instant expiresInstant = now.plus(Duration.ofHours(ttlHours));
        LocalDateTime expiresAt = LocalDateTime.ofInstant(expiresInstant, ZoneId.systemDefault());

        String jwt = Jwts.builder()
                .header().type("JWT").and()
                .id(jti)
                .subject(String.valueOf(user.getId()))
                .claim("name", user.getName())
                .claim("email", user.getEmail())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresInstant))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();

        storeSession(jti, user.getId(), expiresAt);
        return new AuthTokenResponse(jwt, "Bearer", expiresAt, toUserProfile(user));
    }

    public void logout(String token) {
        Claims claims = parseAndVerifyClaims(token);
        String jti = claims.getId();
        if (jti == null || jti.isBlank() || !removeSession(jti)) {
            throw new UnauthorizedException("Token tidak valid atau sudah dicabut");
        }
    }

    @Transactional(readOnly = true)
    public User authenticate(String token) {
        Claims claims = parseAndVerifyClaims(token);
        String jti = claims.getId();
        Long subjectUserId = parseLong(claims.getSubject());
        if (jti == null || subjectUserId == null) {
            throw new UnauthorizedException("Token tidak valid atau sudah kedaluwarsa");
        }

        Long sessionUserId = resolveSessionUserId(jti);
        if (sessionUserId == null || !Objects.equals(sessionUserId, subjectUserId)) {
            throw new UnauthorizedException("Token tidak valid atau sudah kedaluwarsa");
        }

        return userRepository.findByIdAndDeletedAtIsNull(subjectUserId)
                .orElseThrow(() -> new UnauthorizedException("User tidak ditemukan atau tidak aktif"));
    }

    public String extractSessionKey(String token) {
        Claims claims = parseAndVerifyClaims(token);
        return SESSION_KEY_PREFIX + claims.getId();
    }

    public UserProfileResponse toUserProfile(User user) {
        return new UserProfileResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }

    private Claims parseAndVerifyClaims(String token) {
        if (token == null || token.isBlank()) {
            throw new UnauthorizedException("Token autentikasi wajib diisi");
        }
        try {
            return Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token.trim())
                    .getPayload();
        } catch (JwtException | IllegalArgumentException ex) {
            throw new UnauthorizedException("Token JWT tidak valid atau sudah kedaluwarsa");
        }
    }

    private void storeSession(String jti, Long userId, LocalDateTime expiresAt) {
        if (redisTemplate != null) {
            redisTemplate.opsForValue().set(SESSION_KEY_PREFIX + jti, String.valueOf(userId), Duration.ofHours(ttlHours));
            return;
        }
        activeTokens.put(jti, new TokenSession(userId, expiresAt));
    }

    private Long resolveSessionUserId(String jti) {
        if (redisTemplate != null) {
            String raw = redisTemplate.opsForValue().get(SESSION_KEY_PREFIX + jti);
            return parseLong(raw);
        }
        TokenSession session = activeTokens.get(jti);
        if (session == null || session.expiresAt().isBefore(LocalDateTime.now())) {
            activeTokens.remove(jti);
            return null;
        }
        return session.userId();
    }

    private boolean removeSession(String jti) {
        if (redisTemplate != null) {
            return Boolean.TRUE.equals(redisTemplate.delete(SESSION_KEY_PREFIX + jti));
        }
        return activeTokens.remove(jti) != null;
    }

    private static SecretKey deriveHmacKey(String secret) {
        byte[] raw = secret.getBytes(StandardCharsets.UTF_8);
        if (raw.length >= 32) {
            return Keys.hmacShaKeyFor(raw);
        }
        try {
            byte[] sha256 = MessageDigest.getInstance("SHA-256").digest(raw);
            return Keys.hmacShaKeyFor(sha256);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 tidak tersedia", ex);
        }
    }

    private static Long parseLong(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private record TokenSession(Long userId, LocalDateTime expiresAt) {
    }
}
