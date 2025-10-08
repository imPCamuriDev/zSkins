package br.kon.impepodev.zskins;

import br.kon.impepodev.zskins.commands.SkinCommand;
import br.kon.impepodev.zskins.database.DatabaseManager;
import br.kon.impepodev.zskins.listeners.PlayerJoinListener;
import br.kon.impepodev.zskins.managers.SkinManager;
import br.kon.impepodev.zskins.utils.SkinFetcher;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

@Getter
public class ZSkins extends JavaPlugin {

    private DatabaseManager databaseManager;
    private SkinManager skinManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        // Inicializa o banco de dados
        this.databaseManager = new DatabaseManager(this);
        this.databaseManager.connect();
        this.databaseManager.createTables();

        // Inicializa o gerenciador de skins
        this.skinManager = new SkinManager(this);

        // Registra comandos
        getCommand("skin").setExecutor(new SkinCommand(this));

        // Registra listeners
        getServer().getPluginManager().registerEvents(new PlayerJoinListener(this), this);

        // Inicia tarefa de limpeza de cache (a cada 6 horas)
        startCacheCleanupTask();

        getLogger().info("ZSkins foi habilitado com sucesso!");
        getLogger().info("Sistema otimizado: Cache em memória + MySQL para reduzir API calls");
    }

    @Override
    public void onDisable() {
        if (databaseManager != null) {
            // Limpa cache em memória antes de desligar
            SkinFetcher.cleanCache();

            // Desconecta do banco
            databaseManager.disconnect();
        }
        getLogger().info("ZSkins foi desabilitado!");
    }

    /**
     * Inicia tarefa periódica de limpeza de cache
     */
    private void startCacheCleanupTask() {
        // Limpa cache do banco a cada 6 horas (72000 ticks)
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, () -> {
            getLogger().info("Limpando cache de skins antigas...");
            databaseManager.cleanOldCache();

            // Também limpa cache em memória
            SkinFetcher.cleanCache();
        }, 72000L, 72000L);
    }

    public String getMessage(String path) {
        return getConfig().getString("messages." + path, "&cMensagem não encontrada!")
                .replace("&", "§");
    }
}