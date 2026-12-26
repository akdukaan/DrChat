package org.acornmc.drchat;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public class CommandStaffchat implements CommandExecutor {
    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("drchat.staffchat")) {
            Util.send(sender, Lang.COMMAND_NO_PERMISSION);
            return true;
        }
        if (!(sender instanceof Player)) {
            Util.send(sender, "This command can only be used by players");
            return true;
        }
        Player player = (Player) sender;
        if (args.length < 1) {
            Util.toggleStaffchat(player);
            return true;
        }
        String message = String.join(" ", args);
        Util.sendStaffchat(player, message);
        return true;
    }
}
