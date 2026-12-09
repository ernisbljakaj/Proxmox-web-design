package com.proxmox.manager;

import com.proxmox.manager.exception.ApiException;
import com.proxmox.manager.repository.SessionRepository;
import com.proxmox.manager.repository.TokenRepository;
import com.proxmox.manager.repository.UserRepository;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MariaDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

/** Integration tests against a throwaway MariaDB. Skipped automatically when Docker is absent. */
@Testcontainers(disabledWithoutDocker = true)
class DatabaseIntegrationTest {

    @Container
    static final MariaDBContainer<?> DB = new MariaDBContainer<>("mariadb:11.4")
            .withInitScript("db/schema.sql");

    private HikariDataSource ds() {
        HikariConfig hc = new HikariConfig();
        hc.setJdbcUrl(DB.getJdbcUrl());
        hc.setUsername(DB.getUsername());
        hc.setPassword(DB.getPassword());
        hc.setMaximumPoolSize(2);
        return new HikariDataSource(hc);
    }

    @Test
    void duplicateUsernameViolatesUniqueConstraint() throws Exception {
        try (HikariDataSource ds = ds(); Connection c = ds.getConnection()) {
            insertUser(c, "dup");
            assertThrows(SQLException.class, () -> insertUser(c, "dup"));
        }
    }

    @Test
    void missingTokenReturnsEmpty() throws Exception {
        try (HikariDataSource ds = ds(); Connection c = ds.getConnection()) {
            insertUser(c, "notoken");
            long id = new UserRepository(ds).findByUsername("notoken").orElseThrow().id();
            assertTrue(new TokenRepository(ds).findByUserId(id).isEmpty());
        }
    }

    @Test
    void sessionExpiryCleanup() throws Exception {
        try (HikariDataSource ds = ds(); Connection c = ds.getConnection()) {
            insertUser(c, "sess");
            long id = new UserRepository(ds).findByUsername("sess").orElseThrow().id();
            SessionRepository repo = new SessionRepository(ds);
            repo.insert(id, "a".repeat(64), Instant.now().minusSeconds(10));
            repo.deleteExpired();
            assertTrue(repo.findValidByHash("a".repeat(64)).isEmpty());
        }
    }

    @Test
    void connectionFailureIsApiException() {
        HikariConfig hc = new HikariConfig();
        hc.setJdbcUrl("jdbc:mariadb://127.0.0.1:1/none");
        hc.setUsername("x"); hc.setPassword("x");
        hc.setConnectionTimeout(500);
        hc.setMaximumPoolSize(1);
        try (HikariDataSource ds = new HikariDataSource(hc)) {
            assertThrows(ApiException.class, () -> new UserRepository(ds).findByUsername("x"));
        }
    }

    private static void insertUser(Connection c, String name) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO users(username,password_hash,role,active) VALUES(?,?,?,TRUE)")) {
            ps.setString(1, name); ps.setString(2, "hash"); ps.setString(3, "user");
            ps.executeUpdate();
        }
    }
}
