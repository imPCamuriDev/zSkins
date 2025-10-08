package br.kon.impepodev.zskins.database;

import br.kon.impepodev.zskins.ZSkins;
import br.kon.impepodev.zskins.models.SkinData;
import lombok.Getter;

import java.sql.*;
import java.util.Optional;
import java.util.UUID;

@Getter
public class DatabaseManager {

    private final ZSkins plugin;
    private Connection connection;

    public DatabaseManager(ZSkins plugin) {
        this.plugin = plugin;
    }

    public void connect() {
        try {
            String host = plugin.getConfig().getString("mysql.host");
            int port = plugin.getConfig().getInt("mysql.port");
            String database = plugin.getConfig().getString("mysql.database");
            String username = plugin.getConfig().getString("mysql.username");
            String password = plugin.getConfig().getString("mysql.password");

            String url = String.format("jdbc:mysql://%s:%d/%s?autoReconnect=true&useSSL=false",
                    host, port, database);

            this.connection = DriverManager.getConnection(url, username, password);
            plugin.getLogger().info("Conectado ao banco de dados MySQL!");

        } catch (SQLException e) {
            plugin.getLogger().severe("Erro ao conectar ao banco de dados: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public void disconnect() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
                plugin.getLogger().info("Desconectado do banco de dados!");
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Erro ao desconectar do banco de dados: " + e.getMessage());
        }
    }

    public void createTables() {
        // Tabela principal de skins dos jogadores
        String sql1 = "CREATE TABLE IF NOT EXISTS player_skins (" +
                "uuid VARCHAR(36) PRIMARY KEY," +
                "player_name VARCHAR(16) NOT NULL," +
                "skin_owner VARCHAR(16) NOT NULL," +
                "skin_value TEXT NOT NULL," +
                "skin_signature TEXT NOT NULL," +
                "last_update TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP," +
                "INDEX idx_player_name (player_name)" +
                ")";

        // Tabela de cache de skins (para reduzir API calls)
        String sql2 = "CREATE TABLE IF NOT EXISTS skin_cache (" +
                "skin_owner VARCHAR(16) PRIMARY KEY," +
                "skin_value TEXT NOT NULL," +
                "skin_signature TEXT NOT NULL," +
                "cached_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP," +
                "INDEX idx_cached_at (cached_at)" +
                ")";

        try (PreparedStatement stmt1 = connection.prepareStatement(sql1);
             PreparedStatement stmt2 = connection.prepareStatement(sql2)) {
            stmt1.executeUpdate();
            stmt2.executeUpdate();
            plugin.getLogger().info("Tabelas criadas/verificadas com sucesso!");
        } catch (SQLException e) {
            plugin.getLogger().severe("Erro ao criar tabelas: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public void saveSkin(UUID uuid, String playerName, SkinData skinData) {
        String sql = "INSERT INTO player_skins (uuid, player_name, skin_owner, skin_value, skin_signature) " +
                "VALUES (?, ?, ?, ?, ?) " +
                "ON DUPLICATE KEY UPDATE " +
                "player_name = VALUES(player_name), " +
                "skin_owner = VALUES(skin_owner), " +
                "skin_value = VALUES(skin_value), " +
                "skin_signature = VALUES(skin_signature)";

        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, uuid.toString());
            stmt.setString(2, playerName);
            stmt.setString(3, skinData.getSkinOwner());
            stmt.setString(4, skinData.getValue());
            stmt.setString(5, skinData.getSignature());
            stmt.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().severe("Erro ao salvar skin: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public Optional<SkinData> getSkin(UUID uuid) {
        String sql = "SELECT skin_owner, skin_value, skin_signature FROM player_skins WHERE uuid = ?";

        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, uuid.toString());
            ResultSet rs = stmt.executeQuery();

            if (rs.next()) {
                return Optional.of(SkinData.builder()
                        .skinOwner(rs.getString("skin_owner"))
                        .value(rs.getString("skin_value"))
                        .signature(rs.getString("skin_signature"))
                        .build());
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Erro ao buscar skin: " + e.getMessage());
            e.printStackTrace();
        }

        return Optional.empty();
    }

    /**
     * Busca skin por nome do jogador (útil para comandos /skin <jogador>)
     */
    public Optional<SkinData> getSkinByName(String playerName) {
        String sql1 = "SELECT skin_owner, skin_value, skin_signature FROM player_skins " +
                "WHERE LOWER(player_name) = LOWER(?) OR LOWER(skin_owner) = LOWER(?) " +
                "ORDER BY last_update DESC LIMIT 1";

        try (PreparedStatement stmt = connection.prepareStatement(sql1)) {
            stmt.setString(1, playerName);
            stmt.setString(2, playerName);
            ResultSet rs = stmt.executeQuery();

            if (rs.next()) {
                return Optional.of(SkinData.builder()
                        .skinOwner(rs.getString("skin_owner"))
                        .value(rs.getString("skin_value"))
                        .signature(rs.getString("skin_signature"))
                        .build());
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Erro ao buscar skin por nome: " + e.getMessage());
        }

        return getSkinFromCache(playerName);
    }

    /**
     * Busca skin do cache
     */
    public Optional<SkinData> getSkinFromCache(String skinOwner) {
        String sql = "SELECT skin_value, skin_signature FROM skin_cache " +
                "WHERE LOWER(skin_owner) = LOWER(?) " +
                "AND cached_at > DATE_SUB(NOW(), INTERVAL 7 DAY)";

        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, skinOwner);
            ResultSet rs = stmt.executeQuery();

            if (rs.next()) {
                return Optional.of(SkinData.builder()
                        .skinOwner(skinOwner)
                        .value(rs.getString("skin_value"))
                        .signature(rs.getString("skin_signature"))
                        .build());
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Erro ao buscar skin do cache: " + e.getMessage());
        }

        return Optional.empty();
    }

    /**
     * Salva skin no cache
     */
    public void saveSkinCache(String skinOwner, SkinData skinData) {
        String sql = "INSERT INTO skin_cache (skin_owner, skin_value, skin_signature) " +
                "VALUES (?, ?, ?) " +
                "ON DUPLICATE KEY UPDATE " +
                "skin_value = VALUES(skin_value), " +
                "skin_signature = VALUES(skin_signature), " +
                "cached_at = CURRENT_TIMESTAMP";

        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, skinOwner);
            stmt.setString(2, skinData.getValue());
            stmt.setString(3, skinData.getSignature());
            stmt.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().severe("Erro ao salvar skin no cache: " + e.getMessage());
        }
    }

    /**
     * Limpa cache de skins antigas
     */
    public void cleanOldCache() {
        String sql = "DELETE FROM skin_cache WHERE cached_at < DATE_SUB(NOW(), INTERVAL 30 DAY)";

        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            int deleted = stmt.executeUpdate();
            if (deleted > 0) {
                plugin.getLogger().info("Cache limpo: " + deleted + " skins antigas removidas");
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Erro ao limpar cache: " + e.getMessage());
        }
    }

    public void deleteSkin(UUID uuid) {
        String sql = "DELETE FROM player_skins WHERE uuid = ?";

        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, uuid.toString());
            stmt.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().severe("Erro ao deletar skin: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public boolean isConnected() {
        try {
            return connection != null && !connection.isClosed();
        } catch (SQLException e) {
            return false;
        }
    }

    public void reconnect() {
        disconnect();
        connect();
    }
}
