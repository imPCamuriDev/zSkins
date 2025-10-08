package br.kon.impepodev.zskins.commands;

import br.kon.impepodev.zskins.ZSkins;
import lombok.RequiredArgsConstructor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

@RequiredArgsConstructor
public class SkinCommand implements CommandExecutor {

    private final ZSkins plugin;

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("§cApenas jogadores podem usar este comando!");
            return true;
        }

        Player player = (Player) sender;

        if (args.length == 0) {
            sendUsage(player);
            return true;
        }

        // Comando: /skin atualizar
        if (args[0].equalsIgnoreCase("atualizar")) {
            handleUpdateCommand(player);
            return true;
        }

        // Comando: /skin <jogador>
        if (args.length == 1) {
            handleSetSkinCommand(player, args[0]);
            return true;
        }

        sendUsage(player);
        return true;
    }

    /**
     * Mostra o uso correto dos comandos
     */
    private void sendUsage(Player player) {
        player.sendMessage("§6§l» §eSkinPlugin - Comandos:");
        player.sendMessage("§7/skin atualizar §8- §fAtualiza sua skin original");
        if (player.hasPermission("skinplugin.admin")) {
            player.sendMessage("§7/skin <jogador> §8- §fAltera para skin de outro jogador");
        }
    }

    /**
     * Processa o comando /skin atualizar
     */
    private void handleUpdateCommand(Player player) {
        if (!player.hasPermission("skinplugin.use")) {
            player.sendMessage(plugin.getMessage("no-permission"));
            return;
        }

        player.sendMessage("§eAtualizando sua skin...");

        plugin.getSkinManager().updateOwnSkin(player).thenAccept(success -> {
            if (success) {
                player.sendMessage(plugin.getMessage("skin-updated"));
            } else {
                player.sendMessage(plugin.getMessage("error"));
            }
        });
    }

    /**
     * Processa o comando /skin <jogador>
     */
    private void handleSetSkinCommand(Player player, String targetName) {
        if (!player.hasPermission("skinplugin.admin")) {
            player.sendMessage(plugin.getMessage("no-permission"));
            return;
        }

        player.sendMessage("§eAlterando skin para: " + targetName + "...");

        plugin.getSkinManager().applySkin(player, targetName).thenAccept(success -> {
            if (success) {
                String message = plugin.getMessage("skin-changed")
                        .replace("{player}", player.getName())
                        .replace("{target}", targetName);
                player.sendMessage(message);
            } else {
                player.sendMessage(plugin.getMessage("player-not-found"));
            }
        });
    }

}