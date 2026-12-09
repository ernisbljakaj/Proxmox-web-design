package com.proxmox.manager.repository;

import com.proxmox.manager.model.ProxmoxToken;

import javax.sql.DataSource;
import java.sql.*;
import java.util.Optional;

public class TokenRepository {
    private final DataSource ds;
    public TokenRepository(DataSource ds) { this.ds = ds; }

    public Optional<ProxmoxToken> findByUserId(long userId) {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT user_id,proxmox_userid,token_id,token_secret FROM proxmox_tokens WHERE user_id=?")) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                return Optional.of(new ProxmoxToken(rs.getLong("user_id"), rs.getString("proxmox_userid"),
                        rs.getString("token_id"), rs.getString("token_secret")));
            }
        } catch (SQLException e) {
            throw UserRepository.db(e);
        }
    }
}
