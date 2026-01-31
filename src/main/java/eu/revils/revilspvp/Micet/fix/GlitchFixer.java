package eu.revils.revilspvp.Micet.fix;

import eu.revils.revilspvp.RevilsPvP;
import eu.revils.revilspvp.match.Match;
import eu.revils.revilspvp.match.MatchState;
import eu.revils.revilspvp.match.event.MatchStartEvent;
import net.minecraft.server.v1_7_R4.EntityPlayer;
import net.minecraft.server.v1_7_R4.PacketPlayOutEntityTeleport;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public class GlitchFixer implements Listener {

    private final JavaPlugin plugin;

    // 设置触发修复的距离阈值
    private static final double FIX_DISTANCE = 20.0;
    private static final double FIX_DISTANCE_SQ = FIX_DISTANCE * FIX_DISTANCE;

    public GlitchFixer(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onMatchStart(MatchStartEvent event) {
        Match match = event.getMatch();
        Set<UUID> playerUUIDs = match.getAllPlayers();


        if (playerUUIDs.size() < 2)
            return;


        new BukkitRunnable() {
            int timeout = 120; // 2分钟超时

            @Override
            public void run() {

                if (match.getState() == MatchState.ENDING || match.getState() == MatchState.TERMINATED) {
                    this.cancel();
                    return;
                }

                Set<Player> participants = new HashSet<>();
                for (UUID uuid : playerUUIDs) {
                    Player p = Bukkit.getPlayer(uuid);
                    if (p != null && p.isOnline() && !p.isDead()) {
                        participants.add(p);
                    }
                }

                if (participants.size() < 2) {
                    timeout--;
                    if (timeout <= 0)
                        this.cancel();
                    return;
                }

                boolean anyClose = false;


                checkLoop: for (Player p1 : participants) {
                    for (Player p2 : participants) {
                        if (p1.equals(p2))
                            continue;

                        if (p1.getWorld() == p2.getWorld()) {
                            if (p1.getLocation().distanceSquared(p2.getLocation()) < FIX_DISTANCE_SQ) {
                                anyClose = true;
                                break checkLoop;
                            }
                        }
                    }
                }

                if (anyClose) {
                    for (Player p : participants) {
                        refreshPlayerPosition(p);
                    }
                    this.cancel();
                }

                timeout--;
                if (timeout <= 0) {
                    this.cancel();
                }
            }
        }.runTaskTimer(plugin, 20L, 20L);
    }

    private void refreshPlayerPosition(Player target) {
        if (target == null || !target.isOnline())
            return;

        try {
            EntityPlayer nmsPlayer = ((CraftPlayer) target).getHandle();
            PacketPlayOutEntityTeleport packet = new PacketPlayOutEntityTeleport(nmsPlayer);

            for (Player observer : target.getWorld().getPlayers()) {
                if (observer != target && observer.canSee(target)) {
                    ((CraftPlayer) observer).getHandle().playerConnection.sendPacket(packet);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
