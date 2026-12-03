package com.finxguard.backend.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
class AuthServiceTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void clearAccounts() {
        jdbcTemplate.update("DELETE FROM app_users");
    }

    @Test
    @Transactional
    void synchronizeSupabaseProfileCreatesNewUserAndIsIdempotent() {
        SupabaseTokenVerifier.SupabaseUser sbUser =
                new SupabaseTokenVerifier.SupabaseUser(
                        "sb-12345",
                        "test@example.com",
                        "Test Supabase User",
                        "USER");

        AuthenticatedUser profile =
                authService.synchronizeSupabaseProfile(sbUser, "Test Supabase User");

        assertNotNull(profile);
        assertEquals("test@example.com", profile.email());
        assertEquals("Test Supabase User", profile.name());
        assertEquals("USER", profile.role());

        // Verify record in PostgreSQL database
        String dbUserId = jdbcTemplate.queryForObject(
                "SELECT id FROM app_users WHERE supabase_user_id = ?",
                String.class,
                "sb-12345");
        assertEquals(profile.id(), dbUserId);

        assertTrue(authService.accountExists("test@example.com"));

        // Repeated sync with the same Supabase ID returns the same profile idempotently
        AuthenticatedUser secondSync =
                authService.synchronizeSupabaseProfile(sbUser, "Updated Name Attempt");

        assertEquals(profile.id(), secondSync.id());
        assertEquals("test@example.com", secondSync.email());
    }

    @Test
    @Transactional
    void synchronizeSupabaseProfileLinksPreExistingUserByEmail() {
        // Pre-insert an existing user with null supabase_user_id (e.g. created prior to migration)
        String legacyId = "legacy-user-id";
        jdbcTemplate.update(
                """
                INSERT INTO app_users (id, name, email, password_hash, role, created_at, supabase_user_id)
                VALUES (?, 'Legacy User', 'legacy@example.com', 'dummy_hash', 'USER', CURRENT_TIMESTAMP, NULL)
                """,
                legacyId);

        SupabaseTokenVerifier.SupabaseUser sbUser =
                new SupabaseTokenVerifier.SupabaseUser(
                        "sb-legacy-link",
                        "legacy@example.com",
                        "Legacy User",
                        "USER");

        AuthenticatedUser synced =
                authService.synchronizeSupabaseProfile(sbUser, "Legacy User");

        assertEquals(legacyId, synced.id());
        assertEquals("legacy@example.com", synced.email());

        // Verify supabase_user_id was linked in database
        String linkedSupabaseId = jdbcTemplate.queryForObject(
                "SELECT supabase_user_id FROM app_users WHERE id = ?",
                String.class,
                legacyId);
        assertEquals("sb-legacy-link", linkedSupabaseId);
    }

    @Test
    @Transactional
    void synchronizeSupabaseProfileAlwaysAssignsUserRoleEvenIfAdminRequested() {
        SupabaseTokenVerifier.SupabaseUser sbUser =
                new SupabaseTokenVerifier.SupabaseUser(
                        "sb-admin-attempt-1",
                        "attempt@finxguard.com",
                        "Attempt User",
                        "ADMIN");

        AuthenticatedUser profile =
                authService.synchronizeSupabaseProfile(sbUser, "Attempt User");

        assertEquals("USER", profile.role());
    }

    @Test
    @Transactional
    void synchronizeSupabaseProfileLinksPreProvisionedAdminAccountByEmail() {
        String adminId = "pre-provisioned-admin-id";
        jdbcTemplate.update(
                """
                INSERT INTO app_users (id, name, email, password_hash, role, created_at, supabase_user_id)
                VALUES (?, 'System Admin', 'admin@finxguard.com', NULL, 'ADMIN', CURRENT_TIMESTAMP, NULL)
                """,
                adminId);

        SupabaseTokenVerifier.SupabaseUser sbAdmin =
                new SupabaseTokenVerifier.SupabaseUser(
                        "sb-admin-1",
                        "admin@finxguard.com",
                        "System Admin",
                        "USER");

        AuthenticatedUser synced =
                authService.synchronizeSupabaseProfile(sbAdmin, "System Admin");

        assertEquals(adminId, synced.id());
        assertEquals("ADMIN", synced.role());
    }

    @Test
    @Transactional
    void registerAndLoginLocalUserCreatesAndVerifiesSession() {
        AuthService.LocalAuthResult registered =
                authService.registerLocalUser("Local User", "localuser@finxguard.com", "StrongPass123!");

        assertEquals("USER", registered.user().role());
        assertTrue(registered.token().startsWith("local."));
        assertTrue(authService.findUserByLocalSessionToken(registered.token()).isPresent());

        AuthService.LocalAuthResult loggedIn =
                authService.loginLocal("localuser@finxguard.com", "StrongPass123!");
        assertEquals(registered.user().id(), loggedIn.user().id());
        assertTrue(authService.findUserByLocalSessionToken(loggedIn.token()).isPresent());

        authService.revokeLocalSession(loggedIn.token());
        assertTrue(authService.findUserByLocalSessionToken(loggedIn.token()).isEmpty());

        AuthService.LocalResetResult reset = authService.requestLocalPasswordReset("localuser@finxguard.com");
        assertNotNull(reset.resetToken());
        authService.confirmLocalPasswordReset(reset.resetToken(), "UpdatedPass456!");

        AuthService.LocalAuthResult loggedInAfterReset =
                authService.loginLocal("localuser@finxguard.com", "UpdatedPass456!");
        assertEquals(registered.user().id(), loggedInAfterReset.user().id());
    }
}
