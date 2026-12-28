package eu.bcz.micetpvp.match.listener;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.arena.Arena;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchState;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.nametag.MicetPvPNametagProvider;
import eu.bcz.micetpvp.queue.QueueItems;
import eu.bcz.micetpvp.util.KillEffectBridge;
import eu.revils.revilspvp.kt.util.PlayerUtils;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPickupItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;

import eu.revils.revilspvp.kt.util.Cuboid;

public final class MatchGeneralListener implements Listener {

    private final Map<UUID, Long> lastBoundaryPushNanos = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> outsideSoftBoundary = new ConcurrentHashMap<>();

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        Player player = event.getEntity();
        Match match = matchHandler.getMatchPlaying(player);

        if (match == null) {
            return;
        }

        if (match.getBedFightData() != null) {
            if (match.isRespawning(player)) {
                event.setKeepInventory(true);
                event.getDrops().clear();
                event.setDroppedExp(0);
                return;
            }
            // Direct final kills are handled by aKilleffect's PlayerDeathEvent
            // listener. Environmental final kills need the existing bridge.
            if (match.getBedFightData().isFinalDeath(player) && player.getKiller() == null) {
                playOpponentKillEffect(match, player);
            }

            match.getBedFightData().handleDeath(event);

            if (match.getState() == MatchState.ENDING) {
                event.getDrops().removeIf(i -> i.getType() == Material.POTION || i.getType() == Material.GLASS_BOTTLE
                        || i.getType() == Material.MUSHROOM_SOUP || i.getType() == Material.BOWL);
            }
            return;
        }

        if (match.getFireballFightData() != null) {
            if (match.isRespawning(player)) {
                event.setKeepInventory(true);
                event.getDrops().clear();
                event.setDroppedExp(0);
                return;
            }
            if (match.getFireballFightData().isFinalDeath(player) && player.getKiller() == null) {
                playOpponentKillEffect(match, player);
            }

            match.getFireballFightData().handleDeath(event);

            if (match.getState() == MatchState.ENDING) {
                event.getDrops().removeIf(i -> i.getType() == Material.POTION || i.getType() == Material.GLASS_BOTTLE
                        || i.getType() == Material.MUSHROOM_SOUP || i.getType() == Material.BOWL);
            }
            return;
        }

        if (match.getEmeraldRushData() != null) {
            if (match.isRespawning(player)) {
                event.setKeepInventory(true);
                event.getDrops().clear();
                event.setDroppedExp(0);
                return;
            }
            if (match.getEmeraldRushData().isFinalDeath(player) && player.getKiller() == null) {
                playOpponentKillEffect(match, player);
            }

            match.getEmeraldRushData().handleDeath(event);

            if (match.getState() == MatchState.ENDING) {
                event.getDrops().removeIf(i -> i.getType() == Material.POTION || i.getType() == Material.GLASS_BOTTLE
                        || i.getType() == Material.MUSHROOM_SOUP || i.getType() == Material.BOWL);
            }
            return;
        }

        if (match.getBlockFightData() != null) {
            if (player.getKiller() == null) {
                playOpponentKillEffect(match, player);
            }
            match.getBlockFightData().handleDeath(event);
            return;
        }

        if (match.getSkyWarsData() != null) {
            if (player.getKiller() == null) {
                playOpponentKillEffect(match, player);
            }
            match.getSkyWarsData().handleDeath(event);
            return;
        }

        // aKilleffect already handles normal player kills through PlayerDeathEvent.
        // Only fill in deaths where Bukkit could not attribute a direct killer.
        if (player.getKiller() == null) {
            playOpponentKillEffect(match, player);
        }

        // The match uses an immediate spectator transition to avoid showing the
        // death screen and forcing a client-side terrain reload. A packet-only
        // corpse supplies the smooth visual death independently.
        PlayerUtils.animateDeath(player, true);

        match.markDead(player);
        match.addSpectator(player, null, true);
        player.teleport(player.getLocation().add(0, 2, 0));

        // if we're ending the match we don't drop pots/bowls
        if (match.getState() == MatchState.ENDING) {
            event.getDrops().removeIf(i -> i.getType() == Material.POTION || i.getType() == Material.GLASS_BOTTLE
                    || i.getType() == Material.MUSHROOM_SOUP || i.getType() == Material.BOWL);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        Player player = event.getPlayer();
        lastBoundaryPushNanos.remove(player.getUniqueId());
        outsideSoftBoundary.remove(player.getUniqueId());
        Match match = matchHandler.getMatchPlaying(player);

        if (match == null) {
            return;
        }

        MatchState state = match.getState();

        if (state == MatchState.COUNTDOWN || state == MatchState.IN_PROGRESS) {
            for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
                UUID onlinePlayerUuid = onlinePlayer.getUniqueId();

                // if this player has no relation to the match skip
                if (match.getTeam(onlinePlayerUuid) == null && !match.isSpectator(onlinePlayerUuid)) {
                    continue;
                }

                ChatColor playerColor = MicetPvPNametagProvider.getNameColor(player, onlinePlayer);
                String playerFormatted = playerColor + player.getName();

                onlinePlayer.sendMessage(playerFormatted + ChatColor.GRAY + " disconnected.");
            }
        }

        // run this regardless of match state
        match.markDead(player);
    }

    // "natural" teleports (like enderpearls) are checked against arena bounds;
    // plugin teleports (specifically those originating in this plugin) are ignored.
    @EventHandler
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        switch (event.getCause()) {
            case PLUGIN:
            case COMMAND:
            case UNKNOWN:
                return;
            default:
                break;
        }

        handleMovement(event, true);
    }

    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        handleMovement(event, false);
    }

    private void handleMovement(PlayerMoveEvent event, boolean isNaturalTeleport) {
        Player player = event.getPlayer();
        Location from = event.getFrom();
        Location to = event.getTo();

        if (to == null) {
            return;
        }

        if (from.getX() == to.getX() && from.getY() == to.getY() && from.getZ() == to.getZ()) {
            return;
        }

        boolean sameBlock = from.getBlockX() == to.getBlockX()
                && from.getBlockY() == to.getBlockY()
                && from.getBlockZ() == to.getBlockZ();

        if (!isNaturalTeleport && sameBlock && !outsideSoftBoundary.containsKey(player.getUniqueId())) {
            return;
        }

        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        Match match = matchHandler.getMatchPlayingOrSpectating(player);

        if (match == null) {
            outsideSoftBoundary.remove(player.getUniqueId());
            return;
        }

        Arena arena = match.getArena();

        if (match.getBedFightData() != null
                && shouldProcessVoidDeath(match, player)
                && to.getBlockY() <= match.getBedFightData().getVoidY(player)) {
            outsideSoftBoundary.remove(player.getUniqueId());
            MatchTeam team = match.getTeam(player.getUniqueId());
            if (team != null && match.getBedFightData().isBedAlive(team)) {
                match.getBedFightData().handleNonFinalDeath(player, null);
            } else {
                match.handleVoidFall(player);
            }
            return;
        }

        if (match.getFireballFightData() != null
                && shouldProcessVoidDeath(match, player)
                && to.getBlockY() <= match.getFireballFightData().getVoidY(player)) {
            outsideSoftBoundary.remove(player.getUniqueId());
            MatchTeam team = match.getTeam(player.getUniqueId());
            if (team != null && match.getFireballFightData().isBedAlive(team)) {
                match.getFireballFightData().handleNonFinalDeath(player, null);
            } else {
                match.handleVoidFall(player);
            }
            return;
        }

        if (match.getEmeraldRushData() != null && shouldProcessVoidDeath(match, player)) {
            match.getEmeraldRushData().tryDepositNearLifeBlock(player);
            if (to.getBlockY() <= match.getEmeraldRushData().getVoidY(player)) {
                outsideSoftBoundary.remove(player.getUniqueId());
                MatchTeam team = match.getTeam(player.getUniqueId());
                if (team != null && !match.getEmeraldRushData().isFinalLife(team)) {
                    match.getEmeraldRushData().handleNonFinalDeath(player, null);
                } else {
                    match.handleVoidFall(player);
                }
                return;
            }
        }

        if (match.getBlockFightData() != null
                && shouldProcessVoidDeath(match, player)
                && to.getBlockY() <= match.getBlockFightData().getVoidY(player)) {
            outsideSoftBoundary.remove(player.getUniqueId());
            match.handleVoidFall(player);
            return;
        }

        if (match.getSkyWarsData() != null
                && shouldProcessVoidDeath(match, player)
                && to.getBlockY() <= match.getSkyWarsData().getVoidY(player)) {
            outsideSoftBoundary.remove(player.getUniqueId());
            match.handleVoidFall(player);
            return;
        }

        if (isSumoMatch(match)
                && shouldProcessVoidDeath(match, player)
                && isInEliminationLiquid(to)) {
            outsideSoftBoundary.remove(player.getUniqueId());
            eliminateWithoutDeathEvent(match, player);
            player.teleport(match.getSpectatorReturn(player));
            return;
        }

        Cuboid bounds = arena.getBounds();

        // pretend the vertical bounds of the arena are 2 blocks lower than they
        // are to avoid issues with players hitting their heads on the glass (Jon said
        // to do this)
        // looks kind of funny but in a high frequency event this is by far the fastest
        if (!ArenaBoundaryPolicy.isWithinEffectiveBounds(bounds, to)) {
            // Grounded eliminated players need a safe return point.
            if (match.isSpectator(player.getUniqueId())) {
                outsideSoftBoundary.remove(player.getUniqueId());
                player.teleport(match.getSpectatorReturn(player));
            } else if (match.getState() == MatchState.COUNTDOWN) {
                outsideSoftBoundary.remove(player.getUniqueId());
                MatchTeam team = match.getTeam(player.getUniqueId());

                // A delayed movement packet can arrive after the participant has
                // already been teleported into the arena. During the countdown an
                // out-of-bounds participant must always be returned to their team
                // spawn, never to the spectator spawn.
                if (team != null) {
                    player.teleport(match.getSpawnLocation(team));
                } else {
                    event.setCancelled(true);
                }
                return;
            } else if (match.getKitType().isTopFight() && shouldProcessVoidDeath(match, player)) {
                outsideSoftBoundary.remove(player.getUniqueId());
                Player killer = resolveOpponentForKillEffect(match, player);
                MatchDeathMessageListener.broadcast(match, player, killer, false);
                PlayerUtils.animateDeath(player, true);
                eliminateWithoutDeathEvent(match, player);
                player.teleport(match.getSpectatorReturn(player));
                return;
            } else if (match.getBedFightData() != null) {
                if (to.getBlockY() < bounds.getLowerY()
                        && to.getBlockY() > match.getBedFightData().getVoidY(player)) {
                    outsideSoftBoundary.remove(player.getUniqueId());
                    return;
                }
                if (isNaturalTeleport) {
                    event.setCancelled(true);
                    return;
                }
                applyBoundaryPolicy(event, player, bounds, arena.getSpectatorSpawn());
            } else if (match.getFireballFightData() != null) {
                if (to.getBlockY() < bounds.getLowerY()
                        && to.getBlockY() > match.getFireballFightData().getVoidY(player)) {
                    outsideSoftBoundary.remove(player.getUniqueId());
                    return;
                }
                if (isNaturalTeleport) {
                    event.setCancelled(true);
                    return;
                }
                applyBoundaryPolicy(event, player, bounds, arena.getSpectatorSpawn());
            } else if (match.getEmeraldRushData() != null) {
                if (to.getBlockY() < bounds.getLowerY()
                        && to.getBlockY() > match.getEmeraldRushData().getVoidY(player)) {
                    outsideSoftBoundary.remove(player.getUniqueId());
                    return;
                }
                if (isNaturalTeleport) {
                    event.setCancelled(true);
                    return;
                }
                applyBoundaryPolicy(event, player, bounds, arena.getSpectatorSpawn());
            } else if (match.getBlockFightData() != null) {
                if (to.getBlockY() < bounds.getLowerY()
                        && to.getBlockY() > match.getBlockFightData().getVoidY(player)) {
                    outsideSoftBoundary.remove(player.getUniqueId());
                    return;
                }
                if (isNaturalTeleport) {
                    event.setCancelled(true);
                    return;
                }
                applyBoundaryPolicy(event, player, bounds, arena.getSpectatorSpawn());
            } else if (match.getSkyWarsData() != null) {
                if (to.getBlockY() < bounds.getLowerY()
                        && to.getBlockY() > match.getSkyWarsData().getVoidY(player)) {
                    outsideSoftBoundary.remove(player.getUniqueId());
                    return;
                }
                if (isNaturalTeleport) {
                    event.setCancelled(true);
                    return;
                }
                applyBoundaryPolicy(event, player, bounds, arena.getSpectatorSpawn());
            } else if (to.getBlockY() <= bounds.getLowerY()) { // fell into void
                outsideSoftBoundary.remove(player.getUniqueId());

                if ((isSumoMatch(match) || match.getKitType().getId().equals("SPLEEF"))
                        && shouldProcessVoidDeath(match, player)) {
                    if (bounds.getLowerY() - to.getBlockY() <= 20)
                        return; // let the player fall before eliminating
                    eliminateWithoutDeathEvent(match, player);
                }

                player.teleport(match.getSpectatorReturn(player));
            } else if ((isSumoMatch(match) || match.getKitType().getId().equals("SPLEEF"))
                    && shouldProcessVoidDeath(match, player)) {
                outsideSoftBoundary.remove(player.getUniqueId());
                eliminateWithoutDeathEvent(match, player);
                player.teleport(match.getSpectatorReturn(player));
            } else if (isNaturalTeleport) {
                event.setCancelled(true);
            } else {
                applyBoundaryPolicy(event, player, bounds, arena.getSpectatorSpawn());
            }
        } else {
            outsideSoftBoundary.remove(player.getUniqueId());
            if (!sameBlock && to.getBlockY() + 5 < arena.getSpectatorSpawn().getBlockY()) { // if the player is still in the arena
                                                                                            // bounds but fell down from the spawn
                                                                                            // point
                if (isSumoMatch(match) && shouldProcessVoidDeath(match, player)) {
                    eliminateWithoutDeathEvent(match, player);
                    player.teleport(match.getSpectatorReturn(player));
                }
            }
        }
    }

    private void applyBoundaryPolicy(PlayerMoveEvent event, Player player, Cuboid bounds, Location fallbackSpawn) {
        UUID uuid = player.getUniqueId();
        long now = System.nanoTime();
        Long lastPush = lastBoundaryPushNanos.get(uuid);
        boolean canSoftPush = lastPush == null || (now - lastPush) >= ArenaBoundaryPolicy.PUSH_COOLDOWN_NANOS;

        ArenaBoundaryPolicy.Decision decision = ArenaBoundaryPolicy.resolve(
                bounds,
                event.getFrom(),
                event.getTo(),
                player.getVelocity(),
                fallbackSpawn,
                canSoftPush
        );

        switch (decision.getType()) {
            case SOFT_PUSH:
                outsideSoftBoundary.put(uuid, Boolean.TRUE);
                lastBoundaryPushNanos.put(uuid, now);
                player.setVelocity(decision.getVelocity());
                break;
            case HARD_CLAMP:
                outsideSoftBoundary.remove(uuid);
                lastBoundaryPushNanos.put(uuid, now);
                event.setTo(decision.getClampedLocation());
                player.setVelocity(decision.getVelocity());
                break;
            case ALLOW:
            default:
                outsideSoftBoundary.put(uuid, Boolean.TRUE);
                break;
        }
    }

    private boolean shouldProcessVoidDeath(Match match, Player player) {
        if (match.getState() != MatchState.IN_PROGRESS) {
            return false;
        }

        MatchTeam team = match.getTeam(player.getUniqueId());
        return team != null && team.isAlive(player.getUniqueId())
                && !match.isSpectator(player.getUniqueId())
                && !match.isRespawning(player);
    }

    private boolean isInEliminationLiquid(Location location) {
        int blockX = location.getBlockX();
        int blockY = location.getBlockY();
        int blockZ = location.getBlockZ();

        Material feetMaterial = location.getWorld().getBlockAt(blockX, blockY, blockZ).getType();
        Material headMaterial = location.getWorld().getBlockAt(blockX, blockY + 1, blockZ).getType();
        return isWaterOrLava(feetMaterial) || isWaterOrLava(headMaterial);
    }

    private boolean isWaterOrLava(Material material) {
        return material == Material.WATER || material == Material.STATIONARY_WATER
                || material == Material.LAVA || material == Material.STATIONARY_LAVA;
    }

    private void eliminateWithoutDeathEvent(Match match, Player player) {
        playOpponentKillEffect(match, player);
        match.markDead(player);
        player.getInventory().clear();
        player.getInventory().setArmorContents(null);
        player.updateInventory();
        match.addSpectator(player, null, true);
    }

    private void playOpponentKillEffect(Match match, Player victim) {
        Player killer = resolveOpponentForKillEffect(match, victim);
        if (killer != null) {
            KillEffectBridge.play(victim, killer);
        }
    }

    private Player resolveOpponentForKillEffect(Match match, Player victim) {
        Player directKiller = victim.getKiller();
        if (isAliveOpponent(match, victim, directKiller)) {
            return directKiller;
        }

        UUID lastDamagerUuid = match.getLastDamagers().get(victim.getUniqueId());
        Player lastDamager = lastDamagerUuid == null ? null : Bukkit.getPlayer(lastDamagerUuid);
        if (isAliveOpponent(match, victim, lastDamager)) {
            return lastDamager;
        }

        MatchTeam victimTeam = match.getTeam(victim.getUniqueId());
        if (victimTeam == null) {
            return null;
        }

        Player onlyOpponent = null;
        for (MatchTeam team : match.getTeams()) {
            if (team == victimTeam) {
                continue;
            }

            for (UUID opponentUuid : team.getAliveMembers()) {
                Player opponent = Bukkit.getPlayer(opponentUuid);
                if (opponent == null) {
                    continue;
                }

                if (onlyOpponent != null) {
                    return null;
                }
                onlyOpponent = opponent;
            }
        }

        return onlyOpponent;
    }

    private boolean isAliveOpponent(Match match, Player victim, Player candidate) {
        if (candidate == null || candidate.equals(victim)) {
            return false;
        }

        MatchTeam victimTeam = match.getTeam(victim.getUniqueId());
        MatchTeam candidateTeam = match.getTeam(candidate.getUniqueId());
        return victimTeam != null && candidateTeam != null && victimTeam != candidateTeam;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFallDamage(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player)) {
            return;
        }

        Player player = (Player) event.getEntity();
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(player);
        if (match == null) {
            return;
        }

        String kitId = match.getKitType().getId().toUpperCase();
        if (eu.bcz.micetpvp.nomisplace.NoMisplaceKb.isKit(match.getKitType())
                && event instanceof EntityDamageByEntityEvent
                && ((EntityDamageByEntityEvent) event).getDamager() instanceof org.bukkit.entity.EnderPearl) return;
        if (kitId.contains("BOXING") || kitId.contains("COMBO") || match.getKitType().isBedFight()
                || match.getKitType().isFireballFight() || match.getKitType().isBlockFight()
                || match.getKitType().isEmeraldRush()
                || eu.bcz.micetpvp.nomisplace.NoMisplaceKb.isKit(match.getKitType())) {
            event.setCancelled(true);
            player.setFallDistance(0.0F);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBoxingCactusDamage(EntityDamageEvent event) {
        // Bukkit reports cactus contact as DamageCause.CONTACT on 1.7.
        if (event.getCause() != EntityDamageEvent.DamageCause.CONTACT
                || !(event.getEntity() instanceof Player)) {
            return;
        }

        Player player = (Player) event.getEntity();
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(player);
        if (match != null && match.getKitType().getId().toUpperCase().contains("BOXING")) {
            event.setCancelled(true);
        }
    }

    /**
     * In Sumo, players may only receive zero-damage knockback hits from opposing
     * players in the same match. All environmental and non-player damage is cancelled.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSumoDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }

        Player victim = (Player) event.getEntity();
        Match match = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(victim);
        if (!isSumoMatch(match)) {
            return;
        }

        if (isAllowedSumoPlayerDamage(event, match, victim)) {
            event.setDamage(0.0D);
            return;
        }

        event.setCancelled(true);
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL) {
            victim.setFallDistance(0.0F);
        } else if (event.getCause() == EntityDamageEvent.DamageCause.FIRE
                || event.getCause() == EntityDamageEvent.DamageCause.FIRE_TICK
                || event.getCause() == EntityDamageEvent.DamageCause.LAVA) {
            victim.setFireTicks(0);
        }
    }

    private boolean isAllowedSumoPlayerDamage(EntityDamageEvent event, Match match, Player victim) {
        if (match.getState() != MatchState.IN_PROGRESS || !(event instanceof EntityDamageByEntityEvent)) {
            return false;
        }

        EntityDamageEvent.DamageCause cause = event.getCause();
        if (cause != EntityDamageEvent.DamageCause.ENTITY_ATTACK
                && cause != EntityDamageEvent.DamageCause.PROJECTILE) {
            return false;
        }

        Player damager = PlayerUtils.getDamageSource(((EntityDamageByEntityEvent) event).getDamager());
        if (damager == null || damager.equals(victim)) {
            return false;
        }

        Match damagerMatch = MicetPvP.getInstance().getMatchHandler().getMatchPlaying(damager);
        if (damagerMatch != match) {
            return false;
        }

        MatchTeam victimTeam = match.getTeam(victim.getUniqueId());
        MatchTeam damagerTeam = match.getTeam(damager.getUniqueId());
        return victimTeam != null && damagerTeam != null && victimTeam != damagerTeam
                && victimTeam.isAlive(victim.getUniqueId())
                && damagerTeam.isAlive(damager.getUniqueId());
    }

    private static boolean isSumoMatch(Match match) {
        return match != null && match.getKitType() != null
                && "SUMO".equalsIgnoreCase(match.getKitType().getId());
    }

    /**
     * Prevents (non-fall) damage between ANY two players not on opposing
     * {@link MatchTeam}s.
     * This includes cancelling damage from a player not in a match attacking a
     * player in a match.
     */
    @EventHandler
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        if (event.isCancelled() || event.getEntityType() != EntityType.PLAYER) {
            return;
        }

        // in the context of an EntityDamageByEntityEvent, DamageCause.FALL
        // is the 0 hearts of damage and knockback applied when hitting
        // another player with a thrown enderpearl. We allow this damage
        // in order to be consistent with HCTeams
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL) {
            return;
        }

        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        Player victim = (Player) event.getEntity();
        Player damager = PlayerUtils.getDamageSource(event.getDamager());

        if (damager == null) {
            return;
        }

        Match match = matchHandler.getMatchPlaying(damager);
        boolean isSpleef = match != null && match.getKitType().getId().equals("SPLEEF");
        boolean isSumo = isSumoMatch(match);
        boolean isBoxing = match != null && match.getKitType().getId().toUpperCase().contains("BOXING");
        boolean isBlockFight = match != null && match.getBlockFightData() != null;

        // we only specifically allow damage where both players are in a match together
        // and not on the same team, everything else is cancelled.
        if (match != null) {
            MatchTeam victimTeam = match.getTeam(victim.getUniqueId());
            MatchTeam damagerTeam = match.getTeam(damager.getUniqueId());

            if (event.getDamager() instanceof org.bukkit.entity.Arrow
                    && eu.bcz.micetpvp.builduhc.BuildUhcRules.allowsSelfArrow(
                            match, damager.getUniqueId(), victim.getUniqueId())) {
                return;
            }

            if (match.getState() == MatchState.IN_PROGRESS
                    && victimTeam != null && damagerTeam != null && victimTeam != damagerTeam) {
                match.getLastDamagers().put(victim.getUniqueId(), damager.getUniqueId());
            }

            if (isSpleef && event.getDamager() instanceof Snowball)
                return;

            if (isSumo && victimTeam != null && victimTeam != damagerTeam) {
                // Sumo is knockback-based like boxing, so attacks should not reduce health.
                event.setDamage(0);
                return;
            }

            if ((isBoxing || isBlockFight) && victimTeam != null && victimTeam != damagerTeam) {
                // Boxing and BlockFight are hit-based like sumo, so attacks should not reduce health.
                event.setDamage(0);
                return;
            }

            if (victimTeam != null && victimTeam != damagerTeam && !isSpleef) {
                return;
            }
        }

        event.setCancelled(true);
    }

    @EventHandler
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        Player player = event.getPlayer();

        Match match = matchHandler.getMatchPlaying(player);

        if (match == null) {
            return;
        }

        ItemStack itemStack = event.getItemDrop().getItemStack();

        if ((match.getState() == MatchState.ENDING || match.getState() == MatchState.TERMINATED)
                && QueueItems.isPostMatchActionItem(itemStack)) {
            event.setCancelled(true);
            return;
        }

        Material itemType = itemStack.getType();
        String itemTypeName = itemType.name().toLowerCase();
        int heldSlot = player.getInventory().getHeldItemSlot();

        // don't let players drop swords, axes, and bows in the first slot
        if (!PlayerUtils.hasOwnInventoryOpen(player) && heldSlot == 0
                && (itemTypeName.contains("sword") || itemTypeName.contains("axe") || itemType == Material.BOW)) {
            player.sendMessage(ChatColor.RED + "You can't drop that while you're holding it in slot 1.");
            event.setCancelled(true);
        }

        // glass bottles and bowls are removed from inventories but
        // don't spawn items on the ground
        if (itemType == Material.GLASS_BOTTLE || itemType == Material.BOWL) {
            event.getItemDrop().remove();
        }
    }

    @EventHandler
    public void onPickup(PlayerPickupItemEvent event) {
        MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();
        Player player = event.getPlayer();

        if (!matchHandler.isPlayingMatch(player)) {
            return;
        }

        Match match = matchHandler.getMatchPlaying(event.getPlayer());
        if (match == null)
            return;

        if (match.getState() == MatchState.ENDING || match.getState() == MatchState.TERMINATED) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        ItemStack stack = event.getItem();
        if (stack == null || stack.getType() != Material.POTION)
            return;

        Bukkit.getScheduler().runTaskLater(MicetPvP.getInstance(), () -> {
            // event.getPlayer().setItemInHand(null);
        }, 1L);
    }
}
