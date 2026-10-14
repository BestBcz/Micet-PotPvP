package eu.bcz.micetpvp.Micet.botduel;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.match.*;
import eu.revils.revilspvp.kt.util.Cuboid;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BlockVector;
import java.io.IOException;
import java.util.*;

/** Synchronizes navigation permissions and confirms block actions on the Bukkit main thread. */
public final class BotNavigationTask extends BukkitRunnable implements PluginMessageListener {
    private static final class Session {
        Match match; String token; UUID world;
        long revision=0; int lastSnapshot=-100;
        long bedSequence; int lastBedSnapshot=-100; byte[] lastBedState;
        boolean building; long terrainRevision=-1; int centerX,centerY,centerZ;
        Set<NavigationWire.Position> positions=Collections.emptySet();
        NavigationWire.Check pending; int deadline;
    }
    private final Map<UUID,Session> sessions=new HashMap<>();
    private int tick;
    private static int serverTick;
    public static int getServerTick() { return serverTick; }
    @Override public void run() {
        tick++; serverTick++;
        Set<UUID> active=new HashSet<>();
        BotDuelHandler handler=BotDuelHandler.getInstance();
        for(UUID botId:handler.getActiveBots()) {
            active.add(botId);
            Player bot=Bukkit.getPlayer(botId); Match match=handler.getBotMatch(botId);
            PendingBotDuel duel=handler.getActiveDuel(botId);
            if(bot==null || match==null || duel==null || !bot.isOnline()) { sessions.remove(botId); continue; }
            Session s=sessions.get(botId);
            if(s==null || s.match!=match || !s.token.equals(duel.getRequestToken()) || !s.world.equals(bot.getWorld().getUID())) {
                long previousRevision=s!=null && s.token.equals(duel.getRequestToken()) ? s.revision : 0;
                long previousBedSequence=s!=null && s.token.equals(duel.getRequestToken()) ? s.bedSequence : 0;
                s=new Session(); s.revision=previousRevision; s.bedSequence=previousBedSequence; s.match=match; s.token=duel.getRequestToken(); s.world=bot.getWorld().getUID(); sessions.put(botId,s);
            }
            try {
                if(s.pending!=null) {
                    NavigationWire.Check check=s.pending;
                    Block block=bot.getWorld().getBlockAt(check.position.x,check.position.y,check.position.z);
                    boolean done=check.kind==0 ? block.isEmpty() || block.isLiquid() : block.getTypeId()==check.blockId && (block.getData()&15)==check.metadata;
                    if(done || tick>s.deadline || !MatchBuildRules.active(match,bot)) {
                        bot.sendPluginMessage(MicetPvP.getInstance(),"MineralBot",NavigationWire.result(check,done?2:0)); s.pending=null; if(done) match.navigationChanged();
                    }
                }
                if(tick%5==0 || s.revision==0) synchronize(bot,s);
                synchronizeBedFight(bot,s);
            } catch(IOException error) { MicetPvP.getInstance().getLogger().warning("Bot navigation sync failed: "+error.getMessage()); }
        }
        sessions.keySet().retainAll(active);
    }
    private void synchronizeBedFight(Player bot, Session s) throws IOException {
        eu.bcz.micetpvp.bedfight.BedFightMatchData data = s.match.getBedFightData();
        if (data == null) return;
        MatchTeam own = s.match.getPreviousTeam(bot.getUniqueId());
        List<BedFightWire.Bed> beds = new ArrayList<>();
        List<BedFightWire.Opponent> opponents = new ArrayList<>();
        for (int teamIndex = 0; teamIndex < s.match.getTeams().size(); teamIndex++) {
            MatchTeam team = s.match.getTeams().get(teamIndex);
            if (team == own) continue;
            Set<NavigationWire.Position> blocks = new HashSet<>();
            for (BlockVector p : data.getBedBlocks(team)) blocks.add(new NavigationWire.Position(p.getBlockX(), p.getBlockY(), p.getBlockZ()));
            beds.add(new BedFightWire.Bed(teamIndex, data.isBedAlive(team), blocks));
            for (UUID uuid : team.getAllMembers()) {
                Player enemy = Bukkit.getPlayer(uuid);
                int life = enemy == null || !enemy.isOnline() || !team.isAlive(uuid) ? BedFightWire.ELIMINATED
                        : data.isRespawning(enemy) ? BedFightWire.RESPAWNING : BedFightWire.ALIVE;
                opponents.add(new BedFightWire.Opponent(uuid, life,
                        life == BedFightWire.RESPAWNING ? data.getRemainingRespawnTicks(enemy) : 0));
            }
        }
        boolean active = s.match.getState() == MatchState.IN_PROGRESS && own != null && own.isAlive(bot.getUniqueId());
        byte[] comparison = BedFightWire.snapshot(s.token, s.match.getHistoryId(), s.world, 1, active,
                data.isRespawning(bot), beds, opponents);
        if (Arrays.equals(comparison, s.lastBedState) && tick - s.lastBedSnapshot < 20) return;
        bot.sendPluginMessage(MicetPvP.getInstance(), "MineralBot", BedFightWire.snapshot(s.token,
                s.match.getHistoryId(), s.world, ++s.bedSequence, active, data.isRespawning(bot), beds, opponents));
        s.lastBedState = comparison; s.lastBedSnapshot = tick;
    }

    private void synchronize(Player bot,Session s) throws IOException {
        boolean building=MatchBuildRules.active(s.match,bot);
        boolean full=s.revision==0 || s.building!=building || tick-s.lastSnapshot>=100
                || Math.abs(bot.getLocation().getBlockX()-s.centerX)>12
                || Math.abs(bot.getLocation().getBlockY()-s.centerY)>12
                || Math.abs(bot.getLocation().getBlockZ()-s.centerZ)>12;
        if(full) { s.centerX=bot.getLocation().getBlockX(); s.centerY=bot.getLocation().getBlockY(); s.centerZ=bot.getLocation().getBlockZ(); }
        if(!full && s.terrainRevision==s.match.getNavigationRevision()) return;
        s.terrainRevision=s.match.getNavigationRevision();
        Set<NavigationWire.Position> positions=new HashSet<>();
        if(building) for(BlockVector vector:s.match.getNavigationCandidates()) {
            if(Math.abs(vector.getBlockX()-s.centerX)>48 || Math.abs(vector.getBlockY()-s.centerY)>48 || Math.abs(vector.getBlockZ()-s.centerZ)>48) continue;
            Block b=bot.getWorld().getBlockAt(vector.getBlockX(),vector.getBlockY(),vector.getBlockZ());
            if(!b.isEmpty() && MatchBuildRules.canBreak(s.match,bot,b)) positions.add(new NavigationWire.Position(b.getX(),b.getY(),b.getZ()));
        }
        Set<NavigationWire.Position> added=new HashSet<>(positions); added.removeAll(s.positions);
        Set<NavigationWire.Position> removed=new HashSet<>(s.positions); removed.removeAll(positions);
        if(added.size()+removed.size()>2000) full=true;
        if(!full && added.isEmpty() && removed.isEmpty()) return;
        long previous=s.revision; s.revision++;
        if(full) {
            Cuboid b=s.match.getArena().getBounds();
            int[] bounds={b.getLowerX(),Math.max(0,b.getLowerY()),b.getLowerZ(),b.getUpperX(),Math.min(255,b.getUpperY()),b.getUpperZ()};
            String kit=s.match.getKitType().getId();
            boolean all="CAVEUHC".equalsIgnoreCase(kit);
            Set<Integer> materials=new HashSet<>();
            if("SPLEEF".equalsIgnoreCase(kit)) materials.addAll(Arrays.asList(Material.SNOW_BLOCK.getId(),Material.GRASS.getId(),Material.DIRT.getId()));
            int maxY=s.match.getBedFightData()==null ? bounds[4] : Math.min(bounds[4],s.match.getBedFightData().getMaxBuildY(bot));
            for(byte[] payload:NavigationWire.snapshot(s.token,s.match.getHistoryId(),s.world,s.revision,building,all,bounds,maxY,materials,positions))
                bot.sendPluginMessage(MicetPvP.getInstance(),"MineralBot",payload);
            s.lastSnapshot=tick;
        } else bot.sendPluginMessage(MicetPvP.getInstance(),"MineralBot",NavigationWire.delta(s.token,s.match.getHistoryId(),s.world,s.revision,previous,added,removed));
        s.positions=positions; s.building=building;
    }
    @Override public void onPluginMessageReceived(String channel,Player bot,byte[] payload) {
        if(!"MineralBot".equals(channel)) return;
        try {
            NavigationWire.Check check=NavigationWire.readCheck(payload);
            if(check==null) return;
            Session s=sessions.get(bot.getUniqueId());
            if(s==null || !s.token.equals(check.token) || !s.match.getHistoryId().equals(check.session)
                    || !s.world.equals(check.world) || check.revision>s.revision || check.revision<0) return;
            if(check.cancel) { if(s.pending!=null && s.pending.actionId==check.actionId) s.pending=null; return; }
            NavigationWire.Position p=check.position;
            Cuboid bounds=s.match.getArena().getBounds();
            if(!MatchBuildRules.active(s.match,bot) || !bot.getWorld().getUID().equals(s.world)
                    || p.x<bounds.getLowerX() || p.x>bounds.getUpperX() || p.y<bounds.getLowerY()
                    || p.y>bounds.getUpperY() || p.z<bounds.getLowerZ() || p.z>bounds.getUpperZ()) {
                bot.sendPluginMessage(MicetPvP.getInstance(),"MineralBot",NavigationWire.result(check,0)); return;
            }
            Block block=bot.getWorld().getBlockAt(p.x,p.y,p.z);
            boolean allowed=bot.getEyeLocation().distanceSquared(block.getLocation().add(0.5,0.5,0.5))<=36;
            if(check.kind==0) allowed &= block.getTypeId()==check.blockId && (block.getData()&15)==check.metadata && MatchBuildRules.canBreak(s.match,bot,block);
            else allowed &= replaceable(block) && MatchBuildRules.canPlace(s.match,bot,block) && hasMaterial(bot,check.blockId,check.metadata);
            if(s.pending!=null && s.pending.actionId!=check.actionId) allowed=false;
            bot.sendPluginMessage(MicetPvP.getInstance(),"MineralBot",NavigationWire.result(check,allowed?1:0));
            if(allowed) { s.pending=check; s.deadline=tick+300; }
        } catch(Exception ignored) { /* Unknown subchannels and malformed messages cannot grant permissions. */ }
    }
    private boolean replaceable(Block block) {
        int id=block.getTypeId();
        return block.isEmpty() || block.isLiquid() || id==31 || id==32 || id==37 || id==38
                || id==39 || id==40 || id==106 || (id==78 && block.getData()==0);
    }
    private boolean hasMaterial(Player bot,int id,int metadata) {
        if(id==Material.AIR.getId() || id==Material.BEDROCK.getId() || Material.getMaterial(id)==null || !Material.getMaterial(id).isBlock()) return false;
        for(org.bukkit.inventory.ItemStack stack:bot.getInventory().getContents())
            if(stack!=null && stack.getTypeId()==id && stack.getDurability()==metadata && stack.getAmount()>0) return true;
        return false;
    }
}





