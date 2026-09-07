package eu.bcz.micetpvp.postmatchinv;

import eu.bcz.micetpvp.MicetPvP;
import lombok.experimental.UtilityClass;
import eu.bcz.micetpvp.match.MatchTeam;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;

import java.util.*;
import java.util.stream.Collectors;

@UtilityClass
public final class PostMatchInvLang {

    static final String LINE = ChatColor.DARK_GRAY.toString() + ChatColor.STRIKETHROUGH
            + "-----------------------------------------";
    static String INVENTORY_HEADER;
    private static String WINNER;
    private static String LOSER;
    private static String PARTICIPANTS;

    public static void reload() {
        INVENTORY_HEADER = MicetPvP.getInstance().getMessageConfig().get("post-match-inventory.header");
        WINNER = MicetPvP.getInstance().getMessageConfig().get("post-match-inventory.winner");
        LOSER = MicetPvP.getInstance().getMessageConfig().get("post-match-inventory.loser");
        PARTICIPANTS = MicetPvP.getInstance().getMessageConfig().get("post-match-inventory.participants");
    }

    static {
        reload();
    }

    private static final TextComponent COMMA_COMPONENT = new TextComponent(", ");

    static {
        COMMA_COMPONENT.setColor(ChatColor.YELLOW);
    }

    static Object[] gen1v1PlayerInvs(UUID matchId, UUID winner, UUID loser, Map<UUID, PostMatchPlayer> playerData) {
        PostMatchPlayer winnerData = playerData.get(winner);
        PostMatchPlayer loserData = playerData.get(loser);

        boolean bothZeroPots = getHealsLeft(winnerData) == 0 && getHealsLeft(loserData) == 0;

        String winnerInfo = getPlayerInfo(winnerData, bothZeroPots);
        String loserInfo = getPlayerInfo(loserData, bothZeroPots);

        return new Object[] {
                new TextComponent[] {
                        new TextComponent(ChatColor.AQUA + "Winner: "),
                        clickToViewLine(matchId, winner, winnerInfo, playerData),
                },
                new TextComponent[] {
                        new TextComponent(ChatColor.AQUA + "Loser: "),
                        clickToViewLine(matchId, loser, loserInfo, playerData),
                }
        };
    }

    private static String getPlayerInfo(PostMatchPlayer player, boolean showHealth) {
        if (player == null)
            return "0";

        if (showHealth) {
            double health = player.getHealth();
            return (health % 1 == 0 ? String.valueOf((int) health) : String.valueOf(health)) + "❤";
        } else {
            return String.valueOf(getHealsLeft(player));
        }
    }

    private static int getHealsLeft(PostMatchPlayer player) {
        if (player == null || player.getHealingMethodUsed() == null)
            return 0;
        return player.getHealingMethodUsed().count(player.getInventory());
    }

    // when viewing a 2 team match as a spectator
    static Object[] genSpectatorInvs(UUID matchId, MatchTeam winner, MatchTeam loser, Map<UUID, PostMatchPlayer> playerData) {
        return new Object[] {
                WINNER,
                clickToViewLine(matchId, winner.getAllMembers(), playerData),
                LOSER,
                clickToViewLine(matchId, loser.getAllMembers(), playerData),
        };
    }

    // when viewing a 2 team match as a participant
    static Object[] genTeamInvs(UUID matchId, MatchTeam viewer, MatchTeam winner, MatchTeam loser,
                               Map<UUID, PostMatchPlayer> playerData) {
        return new Object[] {
                WINNER + (viewer == winner
                        ? MicetPvP.getInstance().getMessageConfig().get("post-match-inventory.winner-team")
                        : MicetPvP.getInstance().getMessageConfig().get("post-match-inventory.enemy-team")),
                clickToViewLine(matchId, winner.getAllMembers(), playerData),
                LOSER + (viewer == loser
                        ? MicetPvP.getInstance().getMessageConfig().get("post-match-inventory.winner-team")
                        : MicetPvP.getInstance().getMessageConfig().get("post-match-inventory.enemy-team")),
                clickToViewLine(matchId, loser.getAllMembers(), playerData),
        };
    }

    // when viewing a non-2 team match from any perspective
    static Object[] genGenericInvs(UUID matchId, Collection<MatchTeam> teams, Map<UUID, PostMatchPlayer> playerData) {
        Set<UUID> members = teams.stream()
                .flatMap(t -> t.getAllMembers().stream())
                .collect(Collectors.toSet());

        return new Object[] {
                PARTICIPANTS,
                clickToViewLine(matchId, members, playerData),
        };
    }

    private static TextComponent clickToViewLine(UUID matchId, UUID member, String pots,
                                                  Map<UUID, PostMatchPlayer> playerData) {
        PostMatchPlayer snapshot = playerData.get(member);
        String memberName = snapshot == null ? member.toString().substring(0, 8) : snapshot.getLastUsername();
        TextComponent component = new TextComponent();

        component.setText(memberName);
        component.setColor(ChatColor.WHITE);
        component.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                new ComponentBuilder(MicetPvP.getInstance().getMessageConfig()
                        .get("post-match-inventory.click-to-view-hover").replace("<player>", memberName))
                        .create()));
        component.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/_ " + member + " " + matchId));

        if (pots != null) {
            TextComponent count = new TextComponent(pots);
            count.setColor(ChatColor.YELLOW);

            TextComponent wrapper = new TextComponent("");
            wrapper.addExtra(component);
            wrapper.addExtra(new TextComponent(ChatColor.GRAY + "["));
            wrapper.addExtra(count);
            wrapper.addExtra(new TextComponent(ChatColor.GRAY + "]"));
            return wrapper;
        }

        return component;
    }

    private static TextComponent[] clickToViewLine(UUID matchId, Set<UUID> members, Map<UUID, PostMatchPlayer> playerData) {
        List<TextComponent> components = new ArrayList<>();

        for (UUID member : members) {
            components.add(clickToViewLine(matchId, member, null, playerData));
            components.add(COMMA_COMPONENT);
        }

        if (!components.isEmpty()) components.remove(components.size() - 1);
        return components.toArray(new TextComponent[components.size()]);
    }

}
