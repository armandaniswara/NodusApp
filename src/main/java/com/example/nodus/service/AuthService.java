package com.example.nodus.service;

import com.example.nodus.dto.AuthTokenResponse;
import com.example.nodus.dto.LoginRequest;
import com.example.nodus.dto.UserProfileResponse;
import com.example.nodus.entity.User;
import com.example.nodus.exception.UnauthorizedException;
import com.example.nodus.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class AuthService {

    public static final String SESSION_KEY_PREFIX = "nodus:session:";
    private static final long DEFAULT_TTL_HOURS = 24L;
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final Base64.Encoder BASE64_URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder BASE64_URL_DECODER = Base64.getUrlDecoder();
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();

    private final UserRepository userRepository;
    private final StringRedisTemplate redisTemplate;
    private final SecretKey signingKey;
    private final long ttlHours;
    private final PasswordEncoder passwordEncoder;
    private final Map<String, TokenSession> activeTokens = new ConcurrentHashMap<>();

    public AuthService(UserRepository userRepository) {
        this(userRepository, null, null, DEFAULT_TTL_HOURS, new BCryptPasswordEncoder());
    }

    @Autowired
    public AuthService(
            UserRepository userRepository,
            @Autowired(required = false) StringRedisTemplate redisTemplate,
            @Value("${nodus.jwt.secret:}") String jwtSecret,
            @Value("${nodus.jwt.ttl-hours:24}") Long ttlHours,
            @Autowired(required = false) PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.redisTemplate = redisTemplate;
        this.signingKey = resolveSigningKey(jwtSecret);
        this.ttlHours = (ttlHours != null && ttlHours > 0) ? ttlHours : DEFAULT_TTL_HOURS;
        this.passwordEncoder = passwordEncoder != null ? passwordEncoder : new BCryptPasswordEncoder();
    }

    @Transactional(readOnly = true)
    public AuthTokenResponse login(LoginRequest request) {
        String email = request.email() == null ? "" : request.email().trim().toLowerCase(Locale.ROOT);
        if (email.isBlank() || !email.contains("@")) {
            throw new UnauthorizedException("Email atau password salah");
        }

        User user = userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull(email)
                .orElseThrow(() -> new UnauthorizedException("Email atau password salah"));

        if (!isBcryptPasswordValid(request.password(), user.getPassword())) {
            throw new UnauthorizedException("Email atau password salah");
        }

        String jti = UUID.randomUUID().toString();
        Instant now = Instant.now();
        Instant expiresInstant = now.plus(Duration.ofHours(ttlHours));
        LocalDateTime expiresAt = LocalDateTime.ofInstant(expiresInstant, ZoneId.systemDefault());

        String jwt = generateJwt(user, jti, now, expiresInstant);

        storeSession(jti, user.getId(), expiresAt);
        return new AuthTokenResponse(jwt, "Bearer", expiresAt, toUserProfile(user));
    }

    public void logout(String token) {
        VerifiedClaims claims = parseAndVerifyClaims(token);
        String jti = claims.jti();
        if (jti == null || jti.isBlank() || !removeSession(jti)) {
            throw new UnauthorizedException("Token tidak valid atau sudah dicabut");
        }
    }

    @Transactional(readOnly = true)
    public User authenticate(String token) {
        VerifiedClaims claims = parseAndVerifyClaims(token);
        String jti = claims.jti();
        Long subjectUserId = parseLong(claims.subject());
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
        VerifiedClaims claims = parseAndVerifyClaims(token);
        return SESSION_KEY_PREFIX + claims.jti();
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

    private boolean isBcryptPasswordValid(String rawPassword, String storedHash) {
        if (rawPassword == null || storedHash == null || !storedHash.startsWith("$2")) {
            return false;
        }
        return passwordEncoder.matches(rawPassword, storedHash);
    }

    private String generateJwt(User user, String jti, Instant issuedAt, Instant expiresAt) {
        Map<String, Object> header = Map.of("alg", "HS256", "typ", "JWT");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("jti", jti);
        payload.put("sub", String.valueOf(user.getId()));
        payload.put("name", user.getName());
        payload.put("email", user.getEmail());
        payload.put("iat", issuedAt.getEpochSecond());
        payload.put("exp", expiresAt.getEpochSecond());

        String headerPart = BASE64_URL_ENCODER.encodeToString(JSON_MAPPER.writeValueAsBytes(header));
        String payloadPart = BASE64_URL_ENCODER.encodeToString(JSON_MAPPER.writeValueAsBytes(payload));
        String signingInput = headerPart + "." + payloadPart;
        byte[] signature = signHmacSha256(signingInput.getBytes(StandardCharsets.US_ASCII));
        return signingInput + "." + BASE64_URL_ENCODER.encodeToString(signature);
    }

    private VerifiedClaims parseAndVerifyClaims(String token) {
        if (token == null || token.isBlank()) {
            throw new UnauthorizedException("Token autentikasi wajib diisi");
        }
        try {
            String[] parts = token.trim().split("\\.", -1);
            if (parts.length != 3 || parts[0].isBlank() || parts[1].isBlank() || parts[2].isBlank()) {
                throw new UnauthorizedException("Token JWT tidak valid atau sudah kedaluwarsa");
            }

            byte[] actualSignature = BASE64_URL_DECODER.decode(parts[2]);
            byte[] expectedSignature = signHmacSha256((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
            if (!MessageDigest.isEqual(expectedSignature, actualSignature)) {
                throw new UnauthorizedException("Token JWT tidak valid atau sudah kedaluwarsa");
            }

            JsonNode headerNode = JSON_MAPPER.readTree(BASE64_URL_DECODER.decode(parts[0]));
            if (!"HS256".equals(headerNode.path("alg").asString(""))) {
                throw new UnauthorizedException("Token JWT tidak valid atau sudah kedaluwarsa");
            }

            JsonNode payloadNode = JSON_MAPPER.readTree(BASE64_URL_DECODER.decode(parts[1]));
            long expiresAtEpoch = payloadNode.path("exp").asLong(0L);
            if (expiresAtEpoch <= Instant.now().getEpochSecond()) {
                throw new UnauthorizedException("Token JWT tidak valid atau sudah kedaluwarsa");
            }

            String jti = payloadNode.path("jti").asString(null);
            String subject = payloadNode.path("sub").asString(null);
            return new VerifiedClaims(jti, subject);
        } catch (IllegalArgumentException | JacksonException ex) {
            throw new UnauthorizedException("Token JWT tidak valid atau sudah kedaluwarsa");
        }
    }

    private byte[] signHmacSha256(byte[] data) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(signingKey);
            return mac.doFinal(data);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Gagal menandatangani token JWT HS256", ex);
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

    private static SecretKey resolveSigningKey(String configuredSecret) {
        if (configuredSecret == null || configuredSecret.isBlank()) {
            try {
                KeyGenerator keyGen = KeyGenerator.getInstance(HMAC_ALGORITHM);
                keyGen.init(256);
                return keyGen.generateKey();
            } catch (NoSuchAlgorithmException ex) {
                throw new IllegalStateException("HmacSHA256 tidak tersedia", ex);
            }
        }
        byte[] raw = configuredSecret.getBytes(StandardCharsets.UTF_8);
        if (raw.length >= 32) {
            return new SecretKeySpec(raw, HMAC_ALGORITHM);
        }
        try {
            byte[] sha256 = MessageDigest.getInstance("SHA-256").digest(raw);
            return new SecretKeySpec(sha256, HMAC_ALGORITHM);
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

    private record VerifiedClaims(String jti, String subject) {
    }

    private record TokenSession(Long userId, LocalDateTime expiresAt) {
    }
}
