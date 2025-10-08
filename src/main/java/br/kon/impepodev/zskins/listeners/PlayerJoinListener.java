package br.kon.impepodev.zskins.listeners;

import br.kon.impepodev.zskins.ZSkins;
import br.kon.impepodev.zskins.models.SkinData;
import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.Optional;

@RequiredArgsConstructor
public class PlayerJoinListener implements Listener {

    private final ZSkins plugin;

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        // Aguarda 20 ticks (1 segundo) para garantir que o jogador foi completamente carregado
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            handlePlayerJoin(player);
        }, 20L);
    }

    /**
     * Processa a entrada do jogador
     * OTIMIZADO: Prioriza banco de dados, evita API calls desnecessárias
     */
    private void handlePlayerJoin(Player player) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                plugin.getLogger().info("Processando entrada de " + player.getName() + "...");

                // 1. Verifica se já tem skin salva no banco (ZERO API CALLS)
                Optional<SkinData> existingSkin = plugin.getDatabaseManager()
                        .getSkin(player.getUniqueId());

                if (existingSkin.isPresent()) {
                    // JÁ TEM SKIN SALVA - Apenas aplica
                    plugin.getLogger().info("Skin encontrada no banco para: " + player.getName());

                    Bukkit.getScheduler().runTask(plugin, () -> {
                        plugin.getSkinManager().loadSavedSkin(player);
                    });
                    return;
                }

                // 2. Não tem skin salva - É primeira vez
                plugin.getLogger().info("Primeira entrada detectada para: " + player.getName());

                // Processa como jogador premium (tenta pegar skin sem API primeiro)
                plugin.getSkinManager().handlePremiumPlayer(player);

            } catch (Exception e) {
                plugin.getLogger().severe("Erro ao processar jogador " +
                        player.getName() + ": " + e.getMessage());
                e.printStackTrace();
            }
        });
    }
}