import com.github.retrooper.packetevents.PacketEvents;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotDifficulty;
import eu.bcz.micetpvp.Micet.botduel.BotDuelHandler;
import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.material.MaterialData;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

/** Only packaged by tools/r3-test.py in a fresh server with disposable stores. */
public final class PracticeFixture extends JavaPlugin {
    private Arena arena;
    private Match previous;
    private final BotDuelHandler bots = BotDuelHandler.getInstance();

    private static void check(boolean pass, String detail) {
        if (!pass) throw new AssertionError(detail);
    }

    private KitType kit(String id) {
        KitType kit = KitType.byId(id);
        if (kit != null) return kit;
        kit = new KitType(id);
        kit.setDisplayName(id);
        kit.setDisplayColor(ChatColor.AQUA);
        kit.setIcon(new MaterialData(Material.DIAMOND_SWORD));
        kit.setBotDuelEnabled(true);
        kit.setBuildingAllowed(true);
        ItemStack[] inventory = new ItemStack[36];
        inventory[0] = new ItemStack(id.equals("NODEBUFF") ? Material.DIAMOND_SWORD : Material.IRON_SWORD);
        inventory[1] = new ItemStack(Material.ENDER_PEARL, 4);
        kit.setDefaultInventory(inventory);
        kit.setEditorItems(inventory);
        kit.setDefaultArmor(new ItemStack[4]);
        KitType.getAllTypes().add(kit);
        return kit;
    }

    private static int protocol(Player player) {
        return PacketEvents.getAPI().getPlayerManager().getClientVersion(player).getProtocolVersion();
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        var plugin = MicetPvP.getInstance();
        var matches = plugin.getMatchHandler();
        var arenas = plugin.getArenaHandler();
        String phase = args[0];
        boolean bot = phase.equals("bot");
        boolean replay = phase.equals("replay");
        Player first = Bukkit.getPlayerExact("Test47");
        Player second = Bukkit.getPlayerExact("Test5");
        Player viewer = Bukkit.getPlayerExact("Test4");
        check(first != null && second != null, "missing 47/5");
        if (arena == null) arena = arenas.getArena(arenas.getSchematic("TestGrid"), 1);
        check(arena != null && !arena.isInUse(), "arena unavailable");
        Block marker = arenas.getArenaWorld().getBlockAt(82, 4, 82);
        check(marker.getType() == Material.AIR, "arena not reset");
        check(plugin.getMatchWinService().isReady(), "Match wins service unavailable");
        KitType selected = kit(replay ? "CLASSIC" : "NODEBUFF");
        if (bot) {
            check(bots.requestBotDuel(first, selected, BotDifficulty.NORMAL) != null, "bot request");
        } else {
            check(viewer != null && protocol(viewer) == 4, "viewer did not reconnect");
            check(matches.startMatch(List.of(new MatchTeam(first.getUniqueId()), new MatchTeam(second.getUniqueId())),
                    selected, false, true) != null, "match request");
        }
        new BukkitRunnable() {
            private int ticks;
            private Match round;
            private UUID botId;
            private boolean played;

            @Override public void run() {
                ticks++;
                check(ticks <= 600, phase + " timed out " + (round == null ? "waiting" : round.getState()));
                if (round == null) {
                    round = matches.getMatchPlaying(first);
                    if (round == null) return;
                    check(round != previous && round.getArena() == arena && arena.isInUse(), "arena allocation");
                    check(first.getInventory().getItem(0).getType() == Material.ENCHANTED_BOOK, "selector");
                    getLogger().info("SELECT_KIT " + phase);
                    if (bot) {
                        check(bots.isBotMatch(round), "not a bot match");
                        for (UUID id : bots.getActiveBots()) if (bots.getBotMatch(id) == round) botId = id;
                        Player participant = botId == null ? null : Bukkit.getPlayer(botId);
                        check(participant != null && protocol(participant) == 5, "expected a 1.7.10 bot");
                        getLogger().info("PRACTICE_BOT_JOIN protocol=5");
                    }
                }
                if (!played && round.getState() == MatchState.IN_PROGRESS) {
                    check(selected.getId().toLowerCase(java.util.Locale.ROOT).equals(first.getMisplaceKit()), "active combat kit");
                    check(first.getInventory().getItem(0).getType() == selected.getDefaultInventory()[0].getType(),
                            "kit inventory " + first.getInventory().getItem(0));
                    if (!bot) check(second.getInventory().getItem(0).getType() == selected.getDefaultInventory()[0].getType(),
                            "legacy kit inventory " + second.getInventory().getItem(0) + " dead=" + second.isDead());
                    check(first.getLocation().distanceSquared(arena.getTeam1Spawn()) < 4
                            || first.getLocation().distanceSquared(arena.getTeam2Spawn()) < 4, "arena spawn");
                    marker.setType(Material.GOLD_BLOCK, false);
                    check(marker.getType() == Material.GOLD_BLOCK, "arena marker");
                    if (!bot) {
                        round.addSpectator(viewer, first);
                        check(matches.getMatchSpectating(viewer) == round && round.isSpectator(viewer.getUniqueId()),
                                "spectator join");
                        round.removeSpectator(viewer);
                        check(matches.getMatchSpectating(viewer) == null, "spectator cleanup");
                    }
                    played = true;
                    if (bot || replay) {
                        check(round.forfeit(first), "forfeit failed");
                        if (!round.returnPostMatchPlayerToLobby(first)) plugin.getLobbyHandler().returnToLobby(first);
                    } else {
                        second.setHealth(0.0);
                    }
                    return;
                }
                if (round.getState() == MatchState.TERMINATED && (!bot || Bukkit.getPlayer(botId) == null)) {
                    check(played && round.getWinner() != null, "winner missing");
                    check(!arena.isInUse() && matches.getMatchPlaying(first) == null, "match not released");
                    Material restored = arenas.getArenaWorld().getBlockAt(82, 4, 82).getType();
                    check(restored == Material.AIR, "snapshot failed " + restored);
                    check(marker.getType() == Material.AIR, "stale block after reload " + marker.getType());
                    check(!bot || bots.getBotMatch(botId) == null, "stale bot match");
                    previous = round;
                    getLogger().info("PRACTICE_OK " + phase + " " + selected.getId());
                    cancel();
                }
            }
        }.runTaskTimer(this, 1, 1);
        return true;
    }
}
