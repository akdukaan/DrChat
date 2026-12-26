package org.acornmc.drchat;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.event.EventBus;
import net.luckperms.api.event.node.NodeAddEvent;
import net.luckperms.api.event.node.NodeRemoveEvent;
import net.luckperms.api.model.PermissionHolder;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.Node;
import net.luckperms.api.node.types.InheritanceNode;
import org.bukkit.Bukkit;

import java.util.List;

public class LuckPermsListener {

    private final DrChat plugin;
    private final LuckPerms luckPerms;

    public LuckPermsListener(DrChat plugin, LuckPerms luckPerms) {
        this.plugin = plugin;
        this.luckPerms = luckPerms;
    }

    public void register() {
        EventBus eventBus = this.luckPerms.getEventBus();
        eventBus.subscribe(this.plugin, NodeRemoveEvent.class, event ->
                onGroupChange(event.getTarget(), event.getNode(), Config.RANKDOWN_TRIGGERS, Config.COMMANDS_ON_RANKDOWN));
        eventBus.subscribe(this.plugin, NodeAddEvent.class, event ->
                onGroupChange(event.getTarget(), event.getNode(), Config.RANKUP_TRIGGERS, Config.COMMANDS_ON_RANKUP));
    }

    private void onGroupChange(PermissionHolder target, Node node, List<String> triggers, List<String> commands) {
        if (!(target instanceof User user) || !(node instanceof InheritanceNode group)) return;
        if (triggers.stream().noneMatch(group.getGroupName()::equalsIgnoreCase)) return;

        Bukkit.getScheduler().runTask(this.plugin, () -> {
            String name = Bukkit.getOfflinePlayer(user.getUniqueId()).getName();
            if (name == null) return;
            for (String command : commands) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command.replace("%player%", name));
            }
        });
    }
}
