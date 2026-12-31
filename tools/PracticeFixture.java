import ac.grim.grimac.api.GrimAbstractAPI;
import com.github.retrooper.packetevents.PacketEvents;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotDifficulty;
import eu.bcz.micetpvp.Micet.botduel.BotDuelHandler;
import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.emeraldrush.EmeraldGenerator;
import eu.bcz.micetpvp.mode.shared.MatchHologramHelper;
import eu.bcz.micetpvp.mode.shared.ExplosiveCombatHelper;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.match.BoxingRules;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.v1_8_R3.BlockPosition;
import net.minecraft.server.v1_8_R3.DamageSource;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.craftbukkit.v1_8_R3.entity.CraftPlayer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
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
public final class PracticeFixture extends JavaPlugin implements Listener {
    private Arena arena;
    private Match previous;
    private Player eliminated;
    private int lobbyTrips;
    private int arenaReturns;
    private final MatchHologramHelper labels = new MatchHologramHelper();
    private MatchHologramHelper.Handle moving;
    private EmeraldGenerator generator;
    private Location start;

    @Override public void onEnable() {
        Bukkit.getPluginManager().registerEvents(this, this);
        var plugin = MicetPvP.getInstance();
        // The in-memory test database starts empty. Give the rotating board two ranked kits.
        if (plugin.getConfig().contains("LeaderboardHolograms.Boards.TestGlobal")) {
            kit("NODEBUFF").setSupportsRanked(true);
            kit("BUILDUHC").setSupportsRanked(true);
            var board = plugin.getConfig().createSection("LeaderboardHolograms.Boards.TestRotate");
            board.set("Type", "ROTATING");
            board.set("Title", "&eRotateProbe {kit}");
            board.set("World", "world");
            // Keep the spawn camera facing away so normal compass right-clicks reach the menu.
            board.set("X", -301.5);
            board.set("Y", 8);
            board.set("Z", 1469.5);
            plugin.getLeaderboardHologramHandler().reloadFromConfig();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getPlayer() != eliminated) return;
        if (!arena.getBounds().contains(event.getTo())) lobbyTrips++;
        else if (lobbyTrips > 0) arenaReturns++;
    }

    private void fall(Player player, int voidY, boolean lastLife) {
        // R3 fires PlayerMoveEvent while getLocation() still reports the previous position.
        Location edge = player.getLocation();
        edge.setY(voidY + 1);
        check(player.teleport(edge), "cannot stage void fall");
        if (lastLife) {
            eliminated = player;
            lobbyTrips = arenaReturns = 0;
        }
        Bukkit.getPluginManager().callEvent(new PlayerMoveEvent(player, edge, edge.clone().subtract(0, 1, 0)));
    }

    private void breakBed(Match round, Player breaker, MatchTeam target) {
        // Use the same block break events as a player mining the bed.
        for (int x : new int[]{84, 91}) {
            Block bed = breaker.getWorld().getBlockAt(x, 4, 86);
            if (bed.getType() != Material.BED_BLOCK) continue;
            MatchTeam owner = round.getBedFightData() != null ? round.getBedFightData().getBedOwner(bed)
                    : round.getFireballFightData().getBedOwner(bed);
            if (owner != target) continue;
            ((CraftPlayer) breaker).getHandle().playerInteractManager.breakBlock(new BlockPosition(x, 4, 86));
            check(bed.getType() == Material.AIR, "bed was not removed");
            return;
        }
        throw new AssertionError("missing target bed");
    }

    private void lethalHit(Player attacker, Player target) {
        Location point = target.getLocation();
        check(attacker.teleport(point.add(point.getX() < 87.5 ? 2 : -2, 0, 0)), "attacker teleport");
        var victim = ((CraftPlayer) target).getHandle();
        target.setHealth(1.0D);
        victim.noDamageTicks = victim.invulnerableTicks = 0;
        ((CraftPlayer) attacker).getHandle().attack(victim);
    }

    private void checkElimination(Match round, Player player) {
        check(round.getState() == MatchState.ENDING && round.isSpectator(player.getUniqueId()), "missing elimination");
        check(player.getHealth() > 0 && !player.isDead(), "match player really died");
        check(!player.getAllowFlight() && !player.isFlying(), "eliminated player can fly");
        check(arena.getBounds().contains(player.getLocation()), "elimination outside arena " + player.getLocation());
    }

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
        if (phase.startsWith("holo-")) {
            Player viewer = Bukkit.getPlayerExact("Test47");
            switch (phase) {
                case "holo-add" -> {
                    start = viewer.getLocation();
                    check(plugin.getLeaderboardHologramHandler().isRunning(), "inactive ELO boards");
                    generator = new EmeraldGenerator(start, false, 31);
                    generator.attachHologram(labels);
                    moving = labels.create(start.clone().add(0, 3, 0), "&bFuseA");
                }
                case "holo-update" -> {
                    moving.teleport(start.clone().add(1, 3.5, 0));
                    moving.setLine(0, "&cFuseB");
                    generator.tickOneSecond(8);
                }
                case "holo-clear" -> {
                    generator.cleanup();
                    labels.clearAll();
                    labels.clearAll();
                    moving.setLine(0, "deleted");
                }
                case "holo-away" -> check(viewer.teleport(start.clone().add(80, 0, 0)), "teleport away");
                case "holo-back" -> check(viewer.teleport(start), "return to lobby");
                case "holo-reload" -> {
                    plugin.getHologramService().reloadText();
                    plugin.getLeaderboardHologramHandler().reloadFromConfig();
                }
                default -> throw new IllegalArgumentException(phase);
            }
            return true;
        }
        boolean bot = phase.equals("bot");
        boolean replay = phase.equals("replay");
        boolean ground = phase.equals("ground");
        boolean bed = phase.equals("bed") || ground;
        boolean sumo = phase.equals("sumo");
        boolean emerald = phase.equals("emerald");
        boolean boxing = phase.equals("boxing");
        boolean drop = phase.equals("drop");
        boolean drowning = phase.equals("drown") || phase.equals("assist");
        boolean legacyPair = bed || sumo || phase.equals("sky") || boxing || drop || drowning;
        Player first = Bukkit.getPlayerExact(legacyPair ? "Test4" : emerald ? "Test5" : "Test47");
        Player second = Bukkit.getPlayerExact(emerald ? "Test47" : "Test5");
        Player viewer = Bukkit.getPlayerExact(legacyPair ? "Test47" : "Test4");
        check(first != null && second != null, "missing participants");
        if (arena == null) arena = arenas.getArena(arenas.getSchematic("TestGrid"), 1);
        check(arena != null && !arena.isInUse(), "arena unavailable");
        Block marker = arenas.getArenaWorld().getBlockAt(82, 4, 82);
        check(marker.getType() == Material.AIR, "arena not reset");
        check(plugin.getMatchWinService().isReady(), "Match wins service unavailable");
        boolean fireball = phase.equals("fireball");
        boolean block = phase.equals("block");
        boolean sky = phase.equals("sky");
        boolean respawnMode = bed || fireball || emerald;
        boolean firstLoses = respawnMode || block || sky || sumo || boxing || drop || drowning;
        var schematic = arenas.getSchematic("TestGrid");
        schematic.setBoxingOnly(boxing);
        schematic.setSumoOnly(sumo);
        schematic.setBedFightOnly(bed);
        schematic.setFireballFightOnly(fireball);
        schematic.setEmeraldRushOnly(emerald);
        schematic.setBlockFightOnly(block);
        schematic.setSkyWarsOnly(sky);
        if (respawnMode) {
            for (int x : new int[]{84, 91}) {
                arenas.getArenaWorld().getBlockAt(x, 4, 86).setType(emerald ? Material.EMERALD_BLOCK : Material.BED_BLOCK, false);
            }
        }
        KitType selected = kit(switch (phase) {
            case "bed", "ground" -> "BEDFIGHT";
            case "sumo" -> "SUMO";
            case "boxing" -> "BOXING";
            case "fireball" -> "FIREBALLFIGHT";
            case "emerald" -> "EMERALDRUSH";
            case "block" -> "BLOCKFIGHT";
            case "sky" -> "SKYWARS";
            case "replay" -> "CLASSIC";
            default -> "NODEBUFF";
        });
        selected.setHealthShown(!bot);
        if (bot) {
            check(bots.requestBotDuel(first, selected, BotDifficulty.NORMAL) != null, "bot request");
        } else {
            check(viewer != null && protocol(viewer) == (legacyPair ? 47 : 4), "viewer did not reconnect");
            check(matches.startMatch(List.of(new MatchTeam(first.getUniqueId()), new MatchTeam(second.getUniqueId())),
                    selected, false, true) != null, "match request");
        }
        new BukkitRunnable() {
            private int ticks;
            private Match round;
            private UUID botId;
            private boolean played;
            private int activeTicks;
            private boolean waitingForRespawn;
            private int voidY;

            @Override public void run() {
                ticks++;
                check(ticks <= 600, phase + " timed out " + (round == null ? "waiting" : round.getState()));
                if (round == null) {
                    round = matches.getMatchPlaying(first);
                    if (round == null) return;
                    check(round != previous && round.getArena() == arena && arena.isInUse(), "arena allocation");
                    if (!sumo) {
                        check(first.getInventory().getItem(0).getType() == Material.ENCHANTED_BOOK, "selector");
                        getLogger().info("SELECT_KIT " + phase);
                    }
                    if (bot) {
                        check(bots.isBotMatch(round), "not a bot match");
                        for (UUID id : bots.getActiveBots()) if (bots.getBotMatch(id) == round) botId = id;
                        Player participant = botId == null ? null : Bukkit.getPlayer(botId);
                        check(participant != null && protocol(participant) == 5, "expected a 1.7.10 bot");
                        getLogger().info("PRACTICE_BOT_JOIN protocol=5");
                    }
                }
                if (!played && round.getState() == MatchState.IN_PROGRESS) {
                    if (++activeTicks < 5) return; // allow the delayed below-name objective to initialize
                    if (bot) {
                        Player participant = Bukkit.getPlayer(botId);
                        GrimAbstractAPI grim = Bukkit.getServicesManager().load(GrimAbstractAPI.class);
                        check(grim != null, "Grim API unavailable");
                        check(participant != null && participant.isOnline() && participant.hasPermission("grim.exempt"),
                                "authenticated bot missing Grim exemption");
                        check(grim.getGrimUser(botId) == null, "Grim still tracking the bot");
                        check(!first.hasPermission("grim.exempt") && grim.getGrimUser(first.getUniqueId()) != null,
                                "Grim must still track the human opponent");
                    }
                    if (fireball && plugin.getConfig().contains("LeaderboardHolograms.Boards.TestGlobal")) {
                        if (activeTicks == 5) {
                            ExplosiveCombatHelper.primeTnt(round, first, arenas.getArenaWorld().getBlockAt(87, 7, 88),
                                    ExplosiveCombatHelper.ExplosiveProfile.tnt(120),
                                    round.getFireballFightData().getHolograms());
                        }
                        if (activeTicks < 14) return;
                        ExplosiveCombatHelper.clearMatch(round);
                    }
                    check(selected.getId().toLowerCase(java.util.Locale.ROOT).equals(first.getMisplaceKit()), "active combat kit");
                    if (!sumo) check(first.getInventory().getItem(0).getType() == selected.getDefaultInventory()[0].getType(),
                            "kit inventory " + first.getInventory().getItem(0));
                    if (!bot && !sumo) check(second.getInventory().getItem(0).getType() == selected.getDefaultInventory()[0].getType(),
                            "second kit inventory " + second.getInventory().getItem(0) + " dead=" + second.isDead());
                    check(first.getLocation().distanceSquared(arena.getTeam1Spawn()) < 4
                            || first.getLocation().distanceSquared(arena.getTeam2Spawn()) < 4, "arena spawn");
                    marker.setType(Material.GOLD_BLOCK, false);
                    check(marker.getType() == Material.GOLD_BLOCK, "arena marker");
                    if (phase.equals("corpse") || phase.equals("farbody")) {
                        // Use the real damage/death path, not setHealth(0) or a simulated velocity.
                        // Allow the spectator's world change and viewer tracking to finish.
                        // This client reports onGround, so use the arena's ground-level spectator spawn.
                        if (activeTicks == 5) round.addSpectator(viewer, null);
                        if (activeTicks < 15) return;
                        check(viewer.canSee(second) && second.getNearbyEntities(32, 32, 32).contains(viewer),
                                "corpse spectator not tracking victim");
                        var point = first.getLocation();
                        int sign = point.getX() < 87.5 ? 1 : -1;
                        check(second.teleport(point.add(sign * 2, 0, 0)), "corpse target");
                        if (phase.equals("farbody")) {
                            // The smoke world uses a view distance of 3. R4 sends at 32, not 48 blocks.
                            check(Bukkit.getViewDistance() == 3, "unexpected smoke view distance");
                            check(viewer.teleport(second.getLocation().add(40, 0, 0)), "distant spectator");
                            check(viewer.canSee(second) && second.getNearbyEntities(48, 48, 48).contains(viewer)
                                    && !second.getNearbyEntities(32, 32, 32).contains(viewer), "spectator range");
                        }
                        var victim = ((CraftPlayer) second).getHandle();
                        second.setHealth(1.0);
                        victim.noDamageTicks = victim.invulnerableTicks = 0;
                        ((CraftPlayer) first).getHandle().attack(victim);
                        checkElimination(round, second);
                        getLogger().info("CORPSE_DIRECTION " + sign);
                        played = true;
                        return;
                    }
                    if (!bot) {
                        first.setHealth(13.5);
                        ((CraftPlayer) first).getHandle().setAbsorptionHearts(2F);
                        round.addSpectator(viewer, first);
                        check(matches.getMatchSpectating(viewer) == round && round.isSpectator(viewer.getUniqueId()),
                                "spectator join");
                        check(viewer.getAllowFlight() && viewer.isFlying(), "external spectator lost flight");
                        // BlockFight's original void score also reaches spectators.
                        if (!block) {
                            round.removeSpectator(viewer);
                            check(matches.getMatchSpectating(viewer) == null, "spectator cleanup");
                        }
                        ((CraftPlayer) first).getHandle().setAbsorptionHearts(0F);
                        first.setHealth(first.getMaxHealth());
                    }
                    played = true;
                    if (sumo || ground || boxing || drop || drowning) {
                        eliminated = first;
                        lobbyTrips = arenaReturns = 0;
                    }
                    if (sumo) {
                        Location from = first.getLocation();
                        Location to = from.clone().add(1, 0, 0);
                        Block water = to.getBlock();
                        water.setType(Material.STATIONARY_WATER, false);
                        Bukkit.getPluginManager().callEvent(new PlayerMoveEvent(first, from, to));
                        water.setType(Material.AIR, false);
                        checkElimination(round, first);
                    } else if (drop || drowning) {
                        if (phase.equals("assist")) {
                            round.getLastDamagers().put(first.getUniqueId(), second.getUniqueId());
                        } else {
                            check(first.getKiller() == null && !round.getLastDamagers().containsKey(first.getUniqueId()),
                                    "unexpected credit for environmental death");
                        }
                        var target = ((CraftPlayer) first).getHandle();
                        target.noDamageTicks = target.invulnerableTicks = 0;
                        target.damageEntity(drop ? DamageSource.FALL : DamageSource.DROWN, 40F);
                        checkElimination(round, first);
                    } else if (ground || boxing) {
                        if (boxing) round.getTotalHits().put(second.getUniqueId(), BoxingRules.HIT_LIMIT - 1);
                        else breakBed(round, second, round.getTeam(first.getUniqueId()));
                        lethalHit(second, first);
                        checkElimination(round, first);
                    } else if (respawnMode) {
                        voidY = bed ? round.getBedFightData().getVoidY(first)
                                : fireball ? round.getFireballFightData().getVoidY(first)
                                : round.getEmeraldRushData().getVoidY(first);
                        if (fireball) {
                            // Victim can respawn, but the credited killer has lost their bed.
                            breakBed(round, first, round.getTeam(second.getUniqueId()));
                            lethalHit(second, first);
                            check(round.isRespawning(first), "no respawn after player kill");
                        } else {
                            if (emerald) round.getLastDamagers().put(first.getUniqueId(), second.getUniqueId());
                            fall(first, voidY, false);
                            check(round.isRespawning(first) && first.getAllowFlight() && first.isFlying(), "no respawn flight");
                        }
                        waitingForRespawn = true;
                    } else if (block || sky) {
                        if (block) {
                            var data = round.getBlockFightData();
                            int hits = data.getHitLimit() - data.getVoidPenaltyHits();
                            for (int i = 0; i < hits; i++) check(!data.recordValidHit(second, first), "early win");
                            check(data.getHitsRemaining(first.getUniqueId()) == data.getVoidPenaltyHits(), "penalty threshold");
                        }
                        if (block) round.getLastDamagers().put(first.getUniqueId(), second.getUniqueId());
                        if (sky) check(first.getKiller() == null && !round.getLastDamagers().containsKey(first.getUniqueId()),
                                "expected an uncredited fall");
                        fall(first, block ? round.getBlockFightData().getVoidY(first) : round.getSkyWarsData().getVoidY(first), true);
                        checkElimination(round, first);
                    } else if (bot || replay) {
                        check(round.forfeit(first), "forfeit failed");
                        if (!round.returnPostMatchPlayerToLobby(first)) plugin.getLobbyHandler().returnToLobby(first);
                    } else {
                        second.setHealth(0.0);
                        checkElimination(round, second);
                    }
                    return;
                }
                if (waitingForRespawn && !round.isRespawning(first)) {
                    waitingForRespawn = false;
                    check(!first.getAllowFlight() && !first.isFlying(), "flight after respawn");
                    MatchTeam team = round.getTeam(first.getUniqueId());
                    if (bed || fireball) breakBed(round, second, team);
                    if (emerald) check(round.getEmeraldRushData().isFinalLife(team), "expected last life");
                    round.getLastDamagers().put(first.getUniqueId(), second.getUniqueId());
                    fall(first, voidY, true);
                    checkElimination(round, first);
                }
                if (played && round.getState() == MatchState.ENDING && !bot && !replay) {
                    checkElimination(round, firstLoses ? first : second);
                }
                if (round.getState() == MatchState.TERMINATED && (!bot || Bukkit.getPlayer(botId) == null)) {
                    check(played && round.getWinner() != null, "winner missing");
                    check(!arena.isInUse() && matches.getMatchPlaying(first) == null, "match not released");
                    Material restored = arenas.getArenaWorld().getBlockAt(82, 4, 82).getType();
                    check(restored == Material.AIR, "snapshot failed " + restored);
                    check(marker.getType() == Material.AIR, "stale block after reload " + marker.getType());
                    check(!bot || bots.getBotMatch(botId) == null, "stale bot match");
                    if (firstLoses) {
                        check(round.getWinner().getAllMembers().contains(second.getUniqueId()), "wrong winner");
                        check(!waitingForRespawn && lobbyTrips == 1 && arenaReturns == 0,
                                "elimination teleport sequence " + lobbyTrips + "/" + arenaReturns);
                        eliminated = null;
                    }
                    previous = round;
                    getLogger().info("PRACTICE_OK " + phase + " " + selected.getId());
                    cancel();
                }
            }
        }.runTaskTimer(this, 1, 1);
        return true;
    }
}
