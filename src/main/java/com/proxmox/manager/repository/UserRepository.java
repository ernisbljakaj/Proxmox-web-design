package com.proxmox.manager.repository;

import com.proxmox.manager.exception.ApiException;
import com.proxmox.manager.model.User;

import javax.sql.DataSource;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class UserRepository {
    private final DataSource ds;
    public UserRepository(DataSource ds) { this.ds = ds; }

    public Optional<User> findByUsername(String username) {
        return queryOne("SELECT id,username,password_hash,role,active,created_at FROM users WHERE username=?", username);
    }

    public Optional<User> findById(long id) {
        return queryOne("SELECT id,username,password_hash,role,active,created_at FROM users WHERE id=?", id);
    }

    public List<User> findAll() {
        List<User> out = new ArrayList<>();
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT id,username,password_hash,role,active,created_at FROM users ORDER BY id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) out.add(map(rs));
            return out;
        } catch (SQLException e) {
            throw db(e);
        }
    }

    private Optional<User> queryOne(String sql, Object param) {
        try (Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw db(e);
        }
    }

    private static User map(ResultSet rs) throws SQLException {
        Timestamp t = rs.getTimestamp("created_at");
        return new User(rs.getLong("id"), rs.getString("username"), rs.getString("password_hash"),
                rs.getString("role"), rs.getBoolean("active"), t == null ? null : t.toInstant());
    }

    static ApiException db(SQLException e) {
        return new ApiException(500, "DATABASE_ERROR", "Database operation failed");
    }
}
