/*
 *    better-whitelist
 *    Copyright (C) 2025  ketikai
 *
 *    This program is free software: you can redistribute it and/or modify
 *    it under the terms of the GNU General Public License as published by
 *    the Free Software Foundation, either version 3 of the License, or
 *    (at your option) any later version.
 *
 *    This program is distributed in the hope that it will be useful,
 *    but WITHOUT ANY WARRANTY; without even the implied warranty of
 *    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *    GNU General Public License for more details.
 *
 *    You should have received a copy of the GNU General Public License
 *    along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package pers.ketikai.minecraft.spigot.betterwhitelist.subscriber;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import me.clip.placeholderapi.PlaceholderAPI;
import net.minecraft.server.v1_12_R1.EntityPlayer;
import net.minecraft.server.v1_12_R1.IChatBaseComponent;
import net.minecraft.server.v1_12_R1.MinecraftServer;
import net.minecraft.server.v1_12_R1.NetworkManager;
import net.minecraft.server.v1_12_R1.Packet;
import net.minecraft.server.v1_12_R1.PacketPlayInAbilities;
import net.minecraft.server.v1_12_R1.PacketPlayInAdvancements;
import net.minecraft.server.v1_12_R1.PacketPlayInArmAnimation;
import net.minecraft.server.v1_12_R1.PacketPlayInAutoRecipe;
import net.minecraft.server.v1_12_R1.PacketPlayInBlockDig;
import net.minecraft.server.v1_12_R1.PacketPlayInBlockPlace;
import net.minecraft.server.v1_12_R1.PacketPlayInBoatMove;
import net.minecraft.server.v1_12_R1.PacketPlayInChat;
import net.minecraft.server.v1_12_R1.PacketPlayInClientCommand;
import net.minecraft.server.v1_12_R1.PacketPlayInCloseWindow;
import net.minecraft.server.v1_12_R1.PacketPlayInCustomPayload;
import net.minecraft.server.v1_12_R1.PacketPlayInEnchantItem;
import net.minecraft.server.v1_12_R1.PacketPlayInEntityAction;
import net.minecraft.server.v1_12_R1.PacketPlayInFlying;
import net.minecraft.server.v1_12_R1.PacketPlayInHeldItemSlot;
import net.minecraft.server.v1_12_R1.PacketPlayInKeepAlive;
import net.minecraft.server.v1_12_R1.PacketPlayInRecipeDisplayed;
import net.minecraft.server.v1_12_R1.PacketPlayInResourcePackStatus;
import net.minecraft.server.v1_12_R1.PacketPlayInSetCreativeSlot;
import net.minecraft.server.v1_12_R1.PacketPlayInSettings;
import net.minecraft.server.v1_12_R1.PacketPlayInSpectate;
import net.minecraft.server.v1_12_R1.PacketPlayInSteerVehicle;
import net.minecraft.server.v1_12_R1.PacketPlayInTabComplete;
import net.minecraft.server.v1_12_R1.PacketPlayInTeleportAccept;
import net.minecraft.server.v1_12_R1.PacketPlayInTransaction;
import net.minecraft.server.v1_12_R1.PacketPlayInUpdateSign;
import net.minecraft.server.v1_12_R1.PacketPlayInUseEntity;
import net.minecraft.server.v1_12_R1.PacketPlayInUseItem;
import net.minecraft.server.v1_12_R1.PacketPlayInVehicleMove;
import net.minecraft.server.v1_12_R1.PacketPlayInWindowClick;
import net.minecraft.server.v1_12_R1.PacketPlayOutPosition;
import net.minecraft.server.v1_12_R1.PlayerConnection;
import net.minecraft.server.v1_12_R1.PlayerConnectionUtils;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.craftbukkit.v1_12_R1.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.spigotmc.SpigotConfig;
import pers.ketikai.minecraft.spigot.betterwhitelist.configuration.BetterWhitelistConfiguration;
import pers.ketikai.minecraft.spigot.betterwhitelist.configuration.BetterWhitelistConfiguration.CommandConfiguration;
import pers.ketikai.minecraft.spigot.betterwhitelist.configuration.BetterWhitelistConfiguration.CommandConfiguration.RulesetConfiguration;
import pers.ketikai.minecraft.spigot.betterwhitelist.configuration.BetterWhitelistConfiguration.ConfigurationHolder;
import team.idealstate.sugar.logging.Log;
import team.idealstate.sugar.next.context.ContextHolder;
import team.idealstate.sugar.next.context.annotation.component.Subscriber;
import team.idealstate.sugar.next.context.annotation.feature.Autowired;
import team.idealstate.sugar.next.context.aware.ContextHolderAware;
import team.idealstate.sugar.validate.annotation.NotNull;

@Subscriber
public class BetterWhitelistSubscriber implements Listener, ContextHolderAware, ConfigurationHolder {

    private volatile Plugin plugin;

    @Override
    public void setContextHolder(@NotNull ContextHolder contextHolder) {
        this.plugin = (Plugin) contextHolder;
    }

    private final AtomicReference<BetterWhitelistConfiguration> configuration = new AtomicReference<>(null);

    @Override
    @Autowired
    public void setConfiguration(@NotNull BetterWhitelistConfiguration configuration) {
        this.configuration.set(configuration);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void on(PlayerJoinEvent event) {
        EntityPlayer handle = ((CraftPlayer) event.getPlayer()).getHandle();
        PlayerConnection connection = handle.playerConnection;
        handle.playerConnection = new BetterWhitelistPlayerConnection(connection, this);
        BukkitScheduler scheduler = Bukkit.getScheduler();
        AtomicReference<Integer> taskId = new AtomicReference<>(null);
        BukkitTask task = scheduler.runTaskTimerAsynchronously(
                plugin, new OperatorChecker(handle.getUniqueID(), configuration, taskId), 1L, 1L);
        taskId.set(task.getTaskId());
    }

    private static final class OperatorChecker implements Runnable {

        private final UUID uniqueID;
        private final AtomicReference<BetterWhitelistConfiguration> configuration;
        private final AtomicReference<Integer> taskId;
        private final AtomicBoolean exists = new AtomicBoolean(false);

        private OperatorChecker(
                UUID uniqueID,
                AtomicReference<BetterWhitelistConfiguration> configuration,
                AtomicReference<Integer> taskId) {
            this.uniqueID = uniqueID;
            this.configuration = configuration;
            this.taskId = taskId;
        }

        @Override
        public void run() {
            CraftPlayer craftPlayer = (CraftPlayer) Bukkit.getPlayer(uniqueID);
            if (craftPlayer == null) {
                Integer taskId = this.taskId.get();
                if (taskId != null) {
                    Bukkit.getScheduler().cancelTask(taskId);
                }
                return;
            }
            if (exists.getAndSet(true)) {
                return;
            }
            EntityPlayer handle = craftPlayer.getHandle();
            MinecraftServer server = handle.server;
            server.postToMainThread(() -> {
                try {
                    Player player = Bukkit.getPlayer(uniqueID);
                    if (player == null) {
                        return;
                    }
                    BetterWhitelistConfiguration config = configuration.get();
                    if (config == null) {
                        return;
                    }
                    BetterWhitelistConfiguration.OperatorConfiguration operator = config.getOperator();
                    Set<String> whitelist = operator.getWhitelist();
                    List<String> rejection = operator.getRejection();
                    ConsoleCommandSender consoleSender = Bukkit.getConsoleSender();
                    GameMode defaultGameMode = Bukkit.getDefaultGameMode();
                    if (!player.isOp()) {
                        return;
                    }
                    if (whitelist.contains(player.getName())) {
                        return;
                    }
                    player.setOp(false);
                    if (!GameMode.CREATIVE.equals(defaultGameMode) && GameMode.CREATIVE.equals(player.getGameMode())) {
                        player.setGameMode(defaultGameMode);
                    }
                    for (String cmd : rejection) {
                        try {
                            Bukkit.dispatchCommand(consoleSender, PlaceholderAPI.setPlaceholders(player, cmd));
                        } catch (Throwable e) {
                            Log.error(e);
                        }
                    }
                } catch (Throwable e) {
                    Log.error(e);
                } finally {
                    exists.set(false);
                }
            });
        }
    }

    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    private boolean onCommand(Player player, String text) {
        try {
            BetterWhitelistConfiguration configuration = this.configuration.get();
            if (configuration == null) {
                return true;
            }
            CommandConfiguration command = configuration.getCommand();
            if (!command.getStrict() && player.isOp()) {
                return true;
            }
            List<RulesetConfiguration> rulesets = command.getRulesets();
            if (rulesets.isEmpty()) {
                return false;
            }
            String worldName = player.getWorld().getName();
            for (RulesetConfiguration ruleset : rulesets) {
                boolean matched = false;
                for (Pattern pattern : ruleset.getWorlds()) {
                    if (pattern.matcher(worldName).find()) {
                        matched = true;
                        break;
                    }
                }
                if (!matched) {
                    continue;
                }
                matched = false;
                for (Pattern pattern : ruleset.getWhitelist()) {
                    if (pattern.matcher(text).find()) {
                        matched = true;
                        break;
                    }
                }
                if (matched) {
                    return true;
                }
                List<String> rejection = ruleset.getRejection();
                if (rejection.isEmpty()) {
                    player.sendMessage(SpigotConfig.unknownCommandMessage);
                } else {
                    ConsoleCommandSender consoleSender = Bukkit.getConsoleSender();
                    for (String cmd : rejection) {
                        try {
                            Bukkit.dispatchCommand(consoleSender, PlaceholderAPI.setPlaceholders(player, cmd));
                        } catch (Throwable e) {
                            Log.error(e);
                        }
                    }
                }
                return false;
            }
        } catch (Throwable e) {
            Log.error(e);
        }
        return true;
    }

    @SuppressWarnings("deprecation")
    public static final class BetterWhitelistPlayerConnection extends PlayerConnection {
        private final PlayerConnection delegate;
        private final BetterWhitelistSubscriber subscriber;

        public BetterWhitelistPlayerConnection(
                @NotNull PlayerConnection delegate, @NotNull BetterWhitelistSubscriber subscriber) {
            super(delegate.player.server, delegate.networkManager, delegate.player);
            this.delegate = delegate;
            this.subscriber = subscriber;
        }

        @Override
        public CraftPlayer getPlayer() {
            return delegate.getPlayer();
        }

        @Override
        public void e() {
            delegate.e();
        }

        @Override
        public void syncPosition() {
            delegate.syncPosition();
        }

        @Override
        public NetworkManager a() {
            return delegate.a();
        }

        @Deprecated
        @Override
        public void disconnect(IChatBaseComponent ichatbasecomponent) {
            delegate.disconnect(ichatbasecomponent);
        }

        @Override
        public void disconnect(String s) {
            delegate.disconnect(s);
        }

        @Override
        public void a(PacketPlayInSteerVehicle packetplayinsteervehicle) {
            delegate.a(packetplayinsteervehicle);
        }

        @Override
        public void a(PacketPlayInVehicleMove packetplayinvehiclemove) {
            delegate.a(packetplayinvehiclemove);
        }

        @Override
        public void a(PacketPlayInTeleportAccept packetplayinteleportaccept) {
            delegate.a(packetplayinteleportaccept);
        }

        @Override
        public void a(PacketPlayInRecipeDisplayed packetplayinrecipedisplayed) {
            delegate.a(packetplayinrecipedisplayed);
        }

        @Override
        public void a(PacketPlayInAdvancements packetplayinadvancements) {
            delegate.a(packetplayinadvancements);
        }

        @Override
        public void a(PacketPlayInFlying packetplayinflying) {
            delegate.a(packetplayinflying);
        }

        @Override
        public void a(double d0, double d1, double d2, float f, float f1) {
            delegate.a(d0, d1, d2, f, f1);
        }

        @Override
        public void a(double d0, double d1, double d2, float f, float f1, PlayerTeleportEvent.TeleportCause cause) {
            delegate.a(d0, d1, d2, f, f1, cause);
        }

        @Override
        public void a(
                double d0,
                double d1,
                double d2,
                float f,
                float f1,
                Set<PacketPlayOutPosition.EnumPlayerTeleportFlags> set) {
            delegate.a(d0, d1, d2, f, f1, set);
        }

        @Override
        public void a(
                double d0,
                double d1,
                double d2,
                float f,
                float f1,
                Set<PacketPlayOutPosition.EnumPlayerTeleportFlags> set,
                PlayerTeleportEvent.TeleportCause cause) {
            delegate.a(d0, d1, d2, f, f1, set, cause);
        }

        @Override
        public void teleport(Location dest) {
            delegate.teleport(dest);
        }

        @Override
        public void a(PacketPlayInBlockDig packetplayinblockdig) {
            delegate.a(packetplayinblockdig);
        }

        @Override
        public void a(PacketPlayInUseItem packetplayinuseitem) {
            delegate.a(packetplayinuseitem);
        }

        @Override
        public void a(PacketPlayInBlockPlace packetplayinblockplace) {
            delegate.a(packetplayinblockplace);
        }

        @Override
        public void a(PacketPlayInSpectate packetplayinspectate) {
            delegate.a(packetplayinspectate);
        }

        @Override
        public void a(PacketPlayInResourcePackStatus packetplayinresourcepackstatus) {
            delegate.a(packetplayinresourcepackstatus);
        }

        @Override
        public void a(PacketPlayInBoatMove packetplayinboatmove) {
            delegate.a(packetplayinboatmove);
        }

        @Override
        public void a(IChatBaseComponent ichatbasecomponent) {
            delegate.a(ichatbasecomponent);
        }

        @Override
        public void sendPacket(Packet<?> packet) {
            delegate.sendPacket(packet);
        }

        @Override
        public void a(PacketPlayInHeldItemSlot packetplayinhelditemslot) {
            delegate.a(packetplayinhelditemslot);
        }

        @Override
        public void a(PacketPlayInChat packetplayinchat) {
            if (!this.player.server.isStopped()) {
                String text = packetplayinchat.a();
                if (text.startsWith("/") && text.length() > 1) {
                    PlayerConnectionUtils.ensureMainThread(packetplayinchat, this, this.player.x());
                    if (!subscriber.onCommand(getPlayer(), text.substring(1))) {
                        return;
                    }
                }
            }
            delegate.a(packetplayinchat);
        }

        @Override
        public void chat(String s, boolean async) {
            if (!async && s.startsWith("/") && s.length() > 1) {
                if (!subscriber.onCommand(getPlayer(), s.substring(1))) {
                    return;
                }
            }
            delegate.chat(s, async);
        }

        @Override
        public void a(PacketPlayInArmAnimation packetplayinarmanimation) {
            delegate.a(packetplayinarmanimation);
        }

        @Override
        public void a(PacketPlayInEntityAction packetplayinentityaction) {
            delegate.a(packetplayinentityaction);
        }

        @Override
        public void a(PacketPlayInUseEntity packetplayinuseentity) {
            delegate.a(packetplayinuseentity);
        }

        @Override
        public void a(PacketPlayInClientCommand packetplayinclientcommand) {
            delegate.a(packetplayinclientcommand);
        }

        @Override
        public void a(PacketPlayInCloseWindow packetplayinclosewindow) {
            delegate.a(packetplayinclosewindow);
        }

        @Override
        public void a(PacketPlayInWindowClick packetplayinwindowclick) {
            delegate.a(packetplayinwindowclick);
        }

        @Override
        public void a(PacketPlayInAutoRecipe packetplayinautorecipe) {
            delegate.a(packetplayinautorecipe);
        }

        @Override
        public void a(PacketPlayInEnchantItem packetplayinenchantitem) {
            delegate.a(packetplayinenchantitem);
        }

        @Override
        public void a(PacketPlayInSetCreativeSlot packetplayinsetcreativeslot) {
            delegate.a(packetplayinsetcreativeslot);
        }

        @Override
        public void a(PacketPlayInTransaction packetplayintransaction) {
            delegate.a(packetplayintransaction);
        }

        @Override
        public void a(PacketPlayInUpdateSign packetplayinupdatesign) {
            delegate.a(packetplayinupdatesign);
        }

        @Override
        public void a(PacketPlayInKeepAlive packetplayinkeepalive) {
            delegate.a(packetplayinkeepalive);
        }

        @Override
        public void a(PacketPlayInAbilities packetplayinabilities) {
            delegate.a(packetplayinabilities);
        }

        @Override
        public void a(PacketPlayInTabComplete packet) {
            delegate.a(packet);
        }

        @Override
        public void a(PacketPlayInSettings packetplayinsettings) {
            delegate.a(packetplayinsettings);
        }

        @Override
        public void a(PacketPlayInCustomPayload packetplayincustompayload) {
            delegate.a(packetplayincustompayload);
        }
    }
}
