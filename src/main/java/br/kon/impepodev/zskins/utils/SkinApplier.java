package br.kon.impepodev.zskins.utils;

import br.kon.impepodev.zskins.models.SkinData;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import net.minecraft.server.v1_8_R3.*;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;

public class SkinApplier {

    /**
     * Aplica a skin em um jogador
     */
    public static void applySkin(Player player, SkinData skinData, Plugin plugin) {
        try {
            plugin.getLogger().info("Iniciando aplicação de skin para " + player.getName());

            // Obtém o GameProfile do jogador
            CraftPlayer craftPlayer = (CraftPlayer) player;
            GameProfile profile = craftPlayer.getProfile();

            // Remove propriedades antigas
            profile.getProperties().removeAll("textures");

            // Adiciona a nova skin
            Property property = new Property("textures", skinData.getValue(), skinData.getSignature());
            profile.getProperties().put("textures", property);

            plugin.getLogger().info("Propriedades de textura atualizadas para " + player.getName());

            // Atualiza o jogador para todos (incluindo ele mesmo)
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                updatePlayerForAll(player, plugin);
            }, 5L);

        } catch (Exception e) {
            plugin.getLogger().severe("Erro ao aplicar skin: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Atualiza a visualização do jogador para todos (incluindo ele mesmo)
     */
    private static void updatePlayerForAll(Player player, Plugin plugin) {
        try {
            EntityPlayer entityPlayer = ((CraftPlayer) player).getHandle();

            plugin.getLogger().info("Atualizando visualização para todos os jogadores...");

            // Remove o jogador da tab list de todos
            PacketPlayOutPlayerInfo removePacket = new PacketPlayOutPlayerInfo(
                    PacketPlayOutPlayerInfo.EnumPlayerInfoAction.REMOVE_PLAYER, entityPlayer
            );

            // Adiciona de volta com a nova skin
            PacketPlayOutPlayerInfo addPacket = new PacketPlayOutPlayerInfo(
                    PacketPlayOutPlayerInfo.EnumPlayerInfoAction.ADD_PLAYER, entityPlayer
            );

            // Envia para todos os jogadores online (incluindo o próprio)
            for (Player online : Bukkit.getOnlinePlayers()) {
                EntityPlayer onlineEntityPlayer = ((CraftPlayer) online).getHandle();

                // Envia pacotes de atualização da tab list
                onlineEntityPlayer.playerConnection.sendPacket(removePacket);
                onlineEntityPlayer.playerConnection.sendPacket(addPacket);
            }

            plugin.getLogger().info("Pacotes de tab list enviados");

            // Atualiza a entidade do jogador para todos os outros
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                updatePlayerEntity(player, plugin);
            }, 3L);

        } catch (Exception e) {
            plugin.getLogger().severe("Erro ao atualizar jogador para todos: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Atualiza a entidade do jogador (remove e recria)
     */
    private static void updatePlayerEntity(Player player, Plugin plugin) {
        try {
            EntityPlayer entityPlayer = ((CraftPlayer) player).getHandle();

            plugin.getLogger().info("Atualizando entidade do jogador...");

            // Pacote para destruir a entidade
            PacketPlayOutEntityDestroy destroyPacket = new PacketPlayOutEntityDestroy(entityPlayer.getId());

            // Pacote para criar a entidade novamente
            PacketPlayOutNamedEntitySpawn spawnPacket = new PacketPlayOutNamedEntitySpawn(entityPlayer);

            // Para todos os outros jogadores, remove e recria a entidade
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online.equals(player)) {
                    continue; // Pula o próprio jogador
                }

                EntityPlayer onlineEntityPlayer = ((CraftPlayer) online).getHandle();

                // Apenas se o jogador estiver visível
                if (online.canSee(player)) {
                    onlineEntityPlayer.playerConnection.sendPacket(destroyPacket);

                    // Aguarda um tick e recria
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        onlineEntityPlayer.playerConnection.sendPacket(spawnPacket);

                        // Atualiza equipamentos
                        updatePlayerEquipment(player, online);
                    }, 2L);
                }
            }

            // Para o próprio jogador, faz respawn
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                respawnPlayer(player, plugin);
            }, 5L);

        } catch (Exception e) {
            plugin.getLogger().severe("Erro ao atualizar entidade: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Atualiza os equipamentos do jogador
     */
    private static void updatePlayerEquipment(Player target, Player viewer) {
        try {
            EntityPlayer entityPlayer = ((CraftPlayer) target).getHandle();
            EntityPlayer viewerEntity = ((CraftPlayer) viewer).getHandle();

            // Envia pacotes de equipamento
            for (int slot = 0; slot < 5; slot++) {
                ItemStack item = entityPlayer.getEquipment(slot);
                if (item != null) {
                    PacketPlayOutEntityEquipment equipPacket = new PacketPlayOutEntityEquipment(
                            entityPlayer.getId(), slot, item
                    );
                    viewerEntity.playerConnection.sendPacket(equipPacket);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Dá respawn no jogador para atualizar sua própria visualização
     */
    private static void respawnPlayer(Player player, Plugin plugin) {
        try {
            plugin.getLogger().info("Fazendo respawn do jogador " + player.getName());

            EntityPlayer entityPlayer = ((CraftPlayer) player).getHandle();

            // Salva dados importantes
            Location loc = player.getLocation();
            int gamemode = entityPlayer.playerInteractManager.getGameMode().getId();
            float exp = player.getExp();
            int level = player.getLevel();
            int totalExp = player.getTotalExperience();
            double health = player.getHealth();
            int food = player.getFoodLevel();
            float saturation = player.getSaturation();

            // Salva efeitos de poção
            java.util.Collection<PotionEffect> effects = player.getActivePotionEffects();

            // Informações do mundo
            int dimension = entityPlayer.dimension;
            EnumDifficulty difficulty = entityPlayer.world.getDifficulty();
            WorldType worldType = entityPlayer.world.getWorldData().getType();
            WorldSettings.EnumGamemode enumGamemode = WorldSettings.EnumGamemode.getById(gamemode);

            // Envia pacote de respawn
            PacketPlayOutRespawn respawnPacket = new PacketPlayOutRespawn(
                    dimension,
                    difficulty,
                    worldType,
                    enumGamemode
            );

            entityPlayer.playerConnection.sendPacket(respawnPacket);

            plugin.getLogger().info("Pacote de respawn enviado para " + player.getName());

            // Aguarda e restaura tudo
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                // Teleporta de volta
                player.teleport(loc);

                // Restaura experiência
                player.setExp(exp);
                player.setLevel(level);
                player.setTotalExperience(totalExp);

                // Restaura vida e fome
                player.setHealth(health);
                player.setFoodLevel(food);
                player.setSaturation(saturation);

                // Restaura efeitos de poção
                for (PotionEffect effect : effects) {
                    player.addPotionEffect(effect, true);
                }

                // Atualiza inventário e habilidades
                player.updateInventory();
                entityPlayer.updateAbilities();

                plugin.getLogger().info("Dados restaurados para " + player.getName());

                // Envia mensagem de sucesso
                player.sendMessage("§aSkin atualizada com sucesso!");

            }, 2L);

        } catch (Exception e) {
            plugin.getLogger().severe("Erro no respawn: " + e.getMessage());
            e.printStackTrace();
        }
    }
}