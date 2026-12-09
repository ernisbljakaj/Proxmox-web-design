package com.proxmox.manager.repository;

import com.proxmox.manager.model.SessionData;

import javax.sql.DataSource;
import java.sql.*;
import java.time.Instant;
import java.util.Optional;

public class SessionRepository {
    private final DataSource ds;
    public SessionRepository(DataSource ds) { this.ds = ds; }

    public void insert(long userId, String sessionHash, Instant expiresAt) {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO sessions(user_id,session_hash,expires_at) VALUES(?,?,?)")) {
            ps.setLong(1, userId);
            ps.setString(2, sessionHash);
            ps.setTimestamp(3, Timestamp.from(expiresAt));
            ps.executeUpdate();
        } catch (SQLException e) { throw UserRepository.db(e); }
    }

    public Optional<SessionData> findValidByHash(String hash) {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT id,user_id,expires_at FROM sessions WHERE session_hash=? AND expires_at > NOW()")) {
            ps.setString(1, hash);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                return Optional.of(new SessionData(rs.getLong("id"), rs.getLong("user_id"),
                        rs.getTimestamp("expires_at").toInstant()));
            }
        } catch (SQLException e) { throw UserRepository.db(e); }
    }

    public void deleteByHash(String hash) {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM sessions WHERE session_hash=?")) {
            ps.setString(1, hash);
            ps.executeUpdate();
        } catch (SQLException e) { throw UserRepository.db(e); }
    }

    public void deleteExpired() {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM sessions WHERE expires_at <= NOW()")) {
            ps.executeUpdate();
        } catch (SQLException e) { throw UserRepository.db(e); }
    }
}
