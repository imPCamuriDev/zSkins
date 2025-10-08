package br.kon.impepodev.zskins.managers;

import br.kon.impepodev.zskins.ZSkins;
import br.kon.impepodev.zskins.models.SkinData;
import br.kon.impepodev.zskins.utils.SkinApplier;
import br.kon.impepodev.zskins.utils.SkinFetcher;
import lombok.RequiredArgsConstructor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@RequiredArgsConstructor
public class SkinManager {

    private final ZSkins plugin;

    /**
     * Aplica a skin de um jogador alvo em um jogador
     * OTIMIZADO: Verifica banco primeiro, depois cache, depois API
     */
    public CompletableFuture<Boolean> applySkin(Player player, String targetName) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                // 1. Tenta buscar do banco primeiro (mais rápido)
                Optional<SkinData> dbSkin = plugin.getDatabaseManager().getSkinByName(targetName);
                if (dbSkin.isPresent()) {
                    applyAndSave(player, dbSkin.get());
                    future.complete(true);
                    return;
                }

                // 2. Se não tem no banco, busca da API (com cache em memória)
                Optional<SkinData> apiSkin = SkinFetcher.fetchSkin(targetName);
                if (apiSkin.isPresent()) {
                    applyAndSave(player, apiSkin.get());

                    // Salva no banco para futuras consultas
                    plugin.getDatabaseManager().saveSkinCache(targetName, apiSkin.get());

                    future.complete(true);
                    return;
                }

                future.complete(false);

            } catch (Exception e) {
                plugin.getLogger().severe("Erro ao aplicar skin: " + e.getMessage());
                e.printStackTrace();
                future.complete(false);
            }
        });

        return future;
    }

    /**
     * Atualiza a skin do próprio jogador (skin original)
     * OTIMIZADO: Tenta pegar do jogador conectado primeiro (zero API calls)
     */
    public CompletableFuture<Boolean> updateOwnSkin(Player player) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                // 1. Tenta pegar a skin do próprio jogador conectado (sem API)
                Optional<SkinData> playerSkin = SkinFetcher.fetchFromPlayer(player);
                if (playerSkin.isPresent()) {
                    applyAndSave(player, playerSkin.get());
                    future.complete(true);
                    return;
                }

                // 2. Se falhar, busca do banco
                Optional<SkinData> dbSkin = plugin.getDatabaseManager().getSkin(player.getUniqueId());
                if (dbSkin.isPresent()) {
                    applyAndSave(player, dbSkin.get());
                    future.complete(true);
                    return;
                }

                // 3. Última opção: API da Mojang
                applySkin(player, player.getName()).thenAccept(future::complete);

            } catch (Exception e) {
                plugin.getLogger().severe("Erro ao atualizar skin própria: " + e.getMessage());
                future.complete(false);
            }
        });

        return future;
    }

    /**
     * Aplica skin usando URL direta da textura
     */
    public CompletableFuture<Boolean> applySkinByUrl(Player player, String textureUrl) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                // Cria SkinData a partir da URL
                String textureJson = String.format(
                        "{\"timestamp\":%d,\"profileId\":\"\",\"profileName\":\"CustomURL\"," +
                                "\"textures\":{\"SKIN\":{\"url\":\"%s\"}}}",
                        System.currentTimeMillis(), textureUrl
                );

                String value = java.util.Base64.getEncoder()
                        .encodeToString(textureJson.getBytes());

                SkinData skinData = SkinData.builder()
                        .skinOwner("CustomURL")
                        .value(value)
                        .signature("")
                        .build();

                applyAndSave(player, skinData);
                future.complete(true);

            } catch (Exception e) {
                plugin.getLogger().severe("Erro ao aplicar skin por URL: " + e.getMessage());
                future.complete(false);
            }
        });

        return future;
    }

    /**
     * Carrega e aplica a skin salva de um jogador
     * OTIMIZADO: Busca apenas do banco (zero API calls)
     */
    public void loadSavedSkin(Player player) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Optional<SkinData> savedSkin = plugin.getDatabaseManager().getSkin(player.getUniqueId());

            if (savedSkin.isPresent()) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    SkinApplier.applySkin(player, savedSkin.get(), plugin);
                    plugin.getLogger().info("Skin aplicada para " + player.getName());
                });
            } else {
                plugin.getLogger().warning("Nenhuma skin salva encontrada para " + player.getName());
            }
        });
    }

    /**
     * Verifica se o jogador é premium e salva sua skin APENAS se não existir
     * OTIMIZADO: Evita API call se já tem skin salva
     */
    public CompletableFuture<Void> handlePremiumPlayer(Player player) {
        CompletableFuture<Void> future = new CompletableFuture<>();

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                // Verifica se já tem skin salva (zero API calls)
                Optional<SkinData> existingSkin = plugin.getDatabaseManager()
                        .getSkin(player.getUniqueId());

                if (existingSkin.isPresent()) {
                    // JÁ TEM SKIN SALVA - Aplica sem fazer API call
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        SkinApplier.applySkin(player, existingSkin.get(), plugin);
                        plugin.getLogger().info("Skin do cache aplicada para " + player.getName());
                    });
                    future.complete(null);
                    return;
                }

                // Não tem skin salva - Tenta pegar do jogador conectado (sem API)
                Optional<SkinData> playerSkin = SkinFetcher.fetchFromPlayer(player);
                if (playerSkin.isPresent()) {
                    // Salva no banco para próximas vezes
                    plugin.getDatabaseManager().saveSkin(
                            player.getUniqueId(),
                            player.getName(),
                            playerSkin.get()
                    );

                    Bukkit.getScheduler().runTask(plugin, () -> {
                        SkinApplier.applySkin(player, playerSkin.get(), plugin);
                        plugin.getLogger().info("Skin inicial salva e aplicada para " + player.getName());
                    });
                    future.complete(null);
                    return;
                }

                // Última opção: buscar da API Mojang
                Optional<SkinData> apiSkin = SkinFetcher.fetchSkin(player.getName());
                if (apiSkin.isPresent()) {
                    plugin.getDatabaseManager().saveSkin(
                            player.getUniqueId(),
                            player.getName(),
                            apiSkin.get()
                    );

                    Bukkit.getScheduler().runTask(plugin, () -> {
                        SkinApplier.applySkin(player, apiSkin.get(), plugin);
                        plugin.getLogger().info("Skin da API aplicada para " + player.getName());
                    });
                } else {
                    plugin.getLogger().warning("Não foi possível obter skin para " + player.getName());
                }

                future.complete(null);

            } catch (Exception e) {
                plugin.getLogger().severe("Erro ao processar jogador premium: " + e.getMessage());
                e.printStackTrace();
                future.complete(null);
            }
        });

        return future;
    }

    /**
     * Remove a skin salva de um jogador
     */
    public void removeSkin(UUID uuid) {
        plugin.getDatabaseManager().deleteSkin(uuid);
    }

    /**
     * Método auxiliar para aplicar e salvar skin
     */
    private void applyAndSave(Player player, SkinData skinData) {
        // Aplica na thread principal
        Bukkit.getScheduler().runTask(plugin, () -> {
            SkinApplier.applySkin(player, skinData, plugin);
            plugin.getLogger().info("Skin aplicada para " + player.getName() + " (owner: " + skinData.getSkinOwner() + ")");
        });

        // Salva no banco de dados
        plugin.getDatabaseManager().saveSkin(
                player.getUniqueId(),
                player.getName(),
                skinData
        );
    }
}