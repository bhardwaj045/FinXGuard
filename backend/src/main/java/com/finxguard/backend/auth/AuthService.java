package com.finxguard.backend.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {

    private final JdbcTemplate jdbcTemplate;
    private final BCryptPasswordEncoder passwordEncoder =
            new BCryptPasswordEncoder();
    private final SecureRandom secureRandom = new SecureRandom();
    private static final long LOCAL_SESSION_HOURS = 24;

    public record LocalAuthResult(String token, AuthenticatedUser user) {}
    public record LocalResetResult(String message, String resetToken) {}

    public AuthService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        initializeTables();
    }

    // ---------------------------------------------------------
    // ACCOUNT & USER LOOKUP
    // ---------------------------------------------------------

    public boolean accountExists(String email) {
        String normalizedEmail = normalizeEmail(email);

        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM app_users
                WHERE LOWER(email) = LOWER(?)
                """,
                Integer.class,
                normalizedEmail);

        return count != null && count > 0;
    }

    public Optional<AuthenticatedUser> findUserBySupabaseId(String supabaseUserId) {
        if (supabaseUserId == null || supabaseUserId.isBlank()) {
            return Optional.empty();
        }

        return jdbcTemplate.query(
                """
                SELECT id, name, email, role, created_at
                FROM app_users
                WHERE supabase_user_id = ?
                LIMIT 1
                """,
                (rs, rowNum) -> mapUser(rs),
                supabaseUserId.trim())
                .stream()
                .findFirst();
    }

    public Optional<AuthenticatedUser> findUserByEmail(String email) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }

        return jdbcTemplate.query(
                """
                SELECT id, name, email, role, created_at
                FROM app_users
                WHERE LOWER(email) = LOWER(?)
                LIMIT 1
                """,
                (rs, rowNum) -> mapUser(rs),
                normalizeEmail(email))
                .stream()
                .findFirst();
    }

    // ---------------------------------------------------------
    // SUPABASE PROFILE SYNCHRONIZATION
    // ---------------------------------------------------------

    @Transactional
    public AuthenticatedUser synchronizeSupabaseProfile(
            SupabaseTokenVerifier.SupabaseUser supabaseUser,
            String requestedName) {

        if (supabaseUser == null
                || supabaseUser.id() == null
                || supabaseUser.id().isBlank()
                || supabaseUser.email() == null
                || supabaseUser.email().isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid Supabase user");
        }

        String supabaseId = supabaseUser.id().trim();
        String email = normalizeEmail(supabaseUser.email());

        String name = requestedName;

        if (name == null || name.isBlank()) {
            name = supabaseUser.name();
        }

        if (name == null || name.isBlank()) {
            name = email.substring(0, email.indexOf('@'));
        }

        name = normalizeName(name);

        List<AuthenticatedUser> linked = jdbcTemplate.query(
                """
                SELECT id, name, email, role, created_at
                FROM app_users
                WHERE supabase_user_id = ?
                LIMIT 1
                """,
                (rs, rowNum) -> mapUser(rs),
                supabaseId);

        if (!linked.isEmpty()) {
            AuthenticatedUser existing = linked.get(0);

            if (!existing.email().equalsIgnoreCase(email)) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Supabase email does not match the linked profile");
            }

            return existing;
        }

        List<AuthenticatedUser> existingByEmail = jdbcTemplate.query(
                """
                SELECT id, name, email, role, created_at
                FROM app_users
                WHERE LOWER(email) = LOWER(?)
                LIMIT 1
                """,
                (rs, rowNum) -> mapUser(rs),
                email);

        if (!existingByEmail.isEmpty()) {
            AuthenticatedUser existing = existingByEmail.get(0);

            try {
                jdbcTemplate.update(
                        """
                        UPDATE app_users
                        SET supabase_user_id = ?
                        WHERE id = ?
                          AND supabase_user_id IS NULL
                        """,
                        supabaseId,
                        existing.id());
            } catch (DuplicateKeyException ex) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Supabase account is already linked");
            }

            return existing;
        }

        // Public registration and profile synchronization always assign USER role.
        // Administrator accounts must be provisioned directly in the database.
        String targetRole = "USER";

        String userId = UUID.randomUUID().toString();
        LocalDateTime createdAt = LocalDateTime.now();

        // Supabase handles passwords; this random unguessable hash satisfies legacy schema NOT NULL constraints safely.
        String unusablePasswordHash =
                passwordEncoder.encode(UUID.randomUUID().toString());

        try {
            jdbcTemplate.update(
                    """
                    INSERT INTO app_users
                        (id, name, email, password_hash, role,
                         created_at, supabase_user_id)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """,
                    userId,
                    name,
                    email,
                    unusablePasswordHash,
                    targetRole,
                    createdAt,
                    supabaseId);
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Profile already exists or Supabase account is linked");
        }

        return new AuthenticatedUser(
                userId, name, email, targetRole, createdAt);
    }

    // ---------------------------------------------------------
    // LOCAL POSTGRESQL AUTHENTICATION (FALLBACK / DIRECT)
    // ---------------------------------------------------------

    @Transactional
    public LocalAuthResult loginLocal(String email, String password) {
        String normalizedEmail = normalizeEmail(email);
        if (password == null || password.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password.");
        }

        List<LocalUserRow> users = jdbcTemplate.query(
                """
                SELECT id, name, email, password_hash, role, created_at
                FROM app_users
                WHERE LOWER(email) = LOWER(?)
                LIMIT 1
                """,
                (rs, rowNum) -> new LocalUserRow(
                        new AuthenticatedUser(
                                rs.getString("id"),
                                rs.getString("name"),
                                rs.getString("email"),
                                rs.getString("role"),
                                rs.getTimestamp("created_at").toLocalDateTime()),
                        rs.getString("password_hash")),
                normalizedEmail);

        if (users.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password.");
        }

        LocalUserRow row = users.get(0);
        if (row.passwordHash() == null || !passwordEncoder.matches(password, row.passwordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password.");
        }

        String rawToken = issueLocalSession(row.user().id());
        return new LocalAuthResult(rawToken, row.user());
    }

    @Transactional
    public LocalAuthResult registerLocalUser(String name, String email, String password) {
        String normalizedEmail = normalizeEmail(email);
        String normalizedName = normalizeName(name);
        if (password == null || password.length() < 8) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must contain at least 8 characters.");
        }

        if (accountExists(normalizedEmail)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists.");
        }

        String userId = UUID.randomUUID().toString();
        LocalDateTime createdAt = LocalDateTime.now();
        String passwordHash = passwordEncoder.encode(password);

        try {
            jdbcTemplate.update(
                    """
                    INSERT INTO app_users (id, name, email, password_hash, role, created_at)
                    VALUES (?, ?, ?, ?, 'USER', ?)
                    """,
                    userId,
                    normalizedName,
                    normalizedEmail,
                    passwordHash,
                    createdAt);
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists.");
        }

        AuthenticatedUser user = new AuthenticatedUser(userId, normalizedName, normalizedEmail, "USER", createdAt);
        String rawToken = issueLocalSession(userId);
        return new LocalAuthResult(rawToken, user);
    }

    public Optional<AuthenticatedUser> findUserByLocalSessionToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return Optional.empty();
        }
        String tokenHash = sha256Hex(rawToken.trim());
        List<AuthenticatedUser> found = jdbcTemplate.query(
                """
                SELECT u.id, u.name, u.email, u.role, u.created_at
                FROM auth_sessions s
                JOIN app_users u ON u.id = s.user_id
                WHERE s.token_hash = ?
                  AND s.expires_at > CURRENT_TIMESTAMP
                LIMIT 1
                """,
                (rs, rowNum) -> mapUser(rs),
                tokenHash);
        return found.stream().findFirst();
    }

    @Transactional
    public void revokeLocalSession(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        jdbcTemplate.update("DELETE FROM auth_sessions WHERE token_hash = ?", sha256Hex(rawToken.trim()));
    }

    @Transactional
    public LocalResetResult requestLocalPasswordReset(String email) {
        String normalizedEmail = normalizeEmail(email);
        List<String> ids = jdbcTemplate.query(
                """
                SELECT id
                FROM app_users
                WHERE LOWER(email) = LOWER(?)
                LIMIT 1
                """,
                (rs, rowNum) -> rs.getString("id"),
                normalizedEmail);

        if (ids.isEmpty()) {
            return new LocalResetResult(
                    "If an account exists for this email, password recovery has been prepared.",
                    null);
        }

        String userId = ids.get(0);
        String resetToken = UUID.randomUUID().toString();
        LocalDateTime expiresAt = LocalDateTime.now().plusHours(1);

        jdbcTemplate.update(
                """
                INSERT INTO password_reset_tokens (token, user_id, expires_at, used)
                VALUES (?, ?, ?, FALSE)
                """,
                resetToken,
                userId,
                expiresAt);

        return new LocalResetResult(
                "Password recovery token generated for local authentication.",
                resetToken);
    }

    @Transactional
    public void confirmLocalPasswordReset(String token, String newPassword) {
        if (token == null || token.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Reset token is required.");
        }
        if (newPassword == null || newPassword.length() < 8) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must contain at least 8 characters.");
        }

        List<String> userIds = jdbcTemplate.query(
                """
                SELECT user_id
                FROM password_reset_tokens
                WHERE token = ?
                  AND used = FALSE
                  AND expires_at > CURRENT_TIMESTAMP
                LIMIT 1
                """,
                (rs, rowNum) -> rs.getString("user_id"),
                token.trim());

        if (userIds.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid, used, or expired password recovery token.");
        }

        String userId = userIds.get(0);
        String passwordHash = passwordEncoder.encode(newPassword);

        jdbcTemplate.update(
                "UPDATE app_users SET password_hash = ? WHERE id = ?",
                passwordHash,
                userId);

        jdbcTemplate.update(
                "UPDATE password_reset_tokens SET used = TRUE WHERE token = ?",
                token.trim());
    }

    private String issueLocalSession(String userId) {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String rawToken = "local." + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String tokenHash = sha256Hex(rawToken);
        LocalDateTime expiresAt = LocalDateTime.now().plusHours(LOCAL_SESSION_HOURS);

        jdbcTemplate.update(
                """
                INSERT INTO auth_sessions (token_hash, user_id, expires_at)
                VALUES (?, ?, ?)
                """,
                tokenHash,
                userId,
                expiresAt);
        return rawToken;
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 not available", ex);
        }
    }

    private record LocalUserRow(AuthenticatedUser user, String passwordHash) {}

    // ---------------------------------------------------------
    // DATABASE INITIALIZATION
    // ---------------------------------------------------------

 
private void initializeTables() {
    jdbcTemplate.execute(
            """
            CREATE TABLE IF NOT EXISTS app_users (
                id VARCHAR(36) PRIMARY KEY,
                name VARCHAR(160) NOT NULL,
                email VARCHAR(320) NOT NULL UNIQUE,
                password_hash VARCHAR(100),
                role VARCHAR(16) NOT NULL,
                created_at TIMESTAMP NOT NULL,
                supabase_user_id VARCHAR(128)
            )
            """);

    try {
        jdbcTemplate.execute(
                "ALTER TABLE app_users ALTER COLUMN password_hash DROP NOT NULL");
    } catch (Exception ignored) {
        // Safe if already nullable or unsupported by target dialect
    }

    jdbcTemplate.execute(
            """
            ALTER TABLE app_users
            ADD COLUMN IF NOT EXISTS supabase_user_id VARCHAR(128)
            """);

    // Standard index without PostgreSQL-specific partial WHERE clauses for H2/PostgreSQL cross-compatibility
    jdbcTemplate.execute(
            """
            CREATE UNIQUE INDEX IF NOT EXISTS ux_app_users_supabase_user_id
            ON app_users (supabase_user_id)
            """);

    jdbcTemplate.execute(
            """
            CREATE TABLE IF NOT EXISTS auth_sessions (
                token_hash VARCHAR(64) PRIMARY KEY,
                user_id VARCHAR(36) NOT NULL,
                expires_at TIMESTAMP NOT NULL,
                FOREIGN KEY (user_id) REFERENCES app_users(id) ON DELETE CASCADE
            )
            """);

    jdbcTemplate.execute(
            """
            CREATE TABLE IF NOT EXISTS password_reset_tokens (
                token VARCHAR(100) PRIMARY KEY,
                user_id VARCHAR(36) NOT NULL,
                expires_at TIMESTAMP NOT NULL,
                used BOOLEAN NOT NULL DEFAULT FALSE,
                FOREIGN KEY (user_id) REFERENCES app_users(id) ON DELETE CASCADE
            )
            """);
}


    // ---------------------------------------------------------
    // HELPERS
    // ---------------------------------------------------------

    private static AuthenticatedUser mapUser(
            java.sql.ResultSet rs) throws java.sql.SQLException {

        return new AuthenticatedUser(
                rs.getString("id"),
                rs.getString("name"),
                rs.getString("email"),
                rs.getString("role"),
                rs.getTimestamp("created_at").toLocalDateTime());
    }

    private static String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Email is required");
        }

        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static String normalizeName(String name) {
        if (name == null || name.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Name is required");
        }

        String normalized = name.trim();

        if (normalized.length() > 160) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Name must not exceed 160 characters");
        }

        return normalized;
    }
}
