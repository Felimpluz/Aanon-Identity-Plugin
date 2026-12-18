package com.aanon.identity;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class AanonIdentity extends JavaPlugin implements Listener {
    @Override
    public void onEnable() {
        saveDefaultConfig();
        AanonApiClient.base = getConfig().getString("api_base_url", "https://aanon-project.onrender.com");
        AanonApiClient.key = getConfig().getString("plugin_key", "");
        getServer().getPluginManager().registerEvents(this, this);
    }

    @EventHandler
    public void started(ServerLoadEvent event) {
        if (event.getType() == ServerLoadEvent.LoadType.STARTUP) {
            getServer().getScheduler().runTaskAsynchronously(this,
                () -> AanonApiClient.action("started", "", "", ""));
        }
    }

    @EventHandler
    public void check(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
        String message = "No se pudo verificar el acceso. Intenta más tarde.";
        try {
            AanonApiClient.AccessResult result = AanonApiClient.verify(event.getName(),
                event.getAddress().getHostAddress(), getServer().getOnlineMode() ? event.getUniqueId() : null);
            String status = result.status();
            if ("LINK_PENDING".equals(status)) message = result.prompt();
            if ("ALLOWED".equals(status)) return;
            if ("UNREGISTERED".equals(status)) message = "Usa /vincular en Discord.";
            if ("PENDING_APPROVAL".equals(status)) message = "Aprueba el acceso en Discord y vuelve a entrar.";
            if ("REJECTED".equals(status)) message = "Acceso rechazado.";
        } catch (Exception ignored) {
            getLogger().warning("No se pudo verificar el acceso.");
        }
        event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, message);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player op) || !op.isOp() || !op.hasPermission("aanon.admin")
                || !getServer().getOnlineMode()) {
            sender.sendMessage("Se requiere un OP autorizado en modo online.");
            return true;
        }
        if (!(args.length == 1 && args[0].equals("estado")
                || args.length == 2 && args[0].equals("verificar")
                || args.length == 3 && args[0].equals("vincular"))) return false;
        String actor = op.getUniqueId().toString();
        getServer().getScheduler().runTaskAsynchronously(this, () -> {
            String reply = AanonApiClient.action(args[0], actor,
                args.length > 1 ? args[1] : "", args.length > 2 ? args[2] : "");
            getServer().getScheduler().runTask(this, () -> op.sendMessage(reply));
        });
        return true;
    }
}
