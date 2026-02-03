package eu.revils.revilspvp.postmatchinv;

import eu.revils.revilspvp.RevilsPvP;
import lombok.experimental.UtilityClass;
import eu.revils.revilspvp.match.MatchTeam;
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
        INVENTORY_HEADER = RevilsPvP.getInstance().getMessageConfig().get("post-match-inventory.header");
        WINNER = RevilsPvP.getInstance().getMessageConfig().get("post-match-inventory.winner");
        LOSER = RevilsPvP.getInstance().getMessageConfig().get("post-match-inventory.loser");
        PARTICIPANTS = RevilsPvP.getInstance().getMessageConfig().get("post-match-inventory.participants");
    }

    static {
        reload();
    }

    private static final TextComponent COMMA_COMPONENT = new TextComponent(", ");

    static {
        COMMA_COMPONENT.setColor(ChatColor.YELLOW);
    }

    static Object[] gen1v1PlayerInvs(UUID winner, UUID loser, Map<UUID, PostMatchPlayer> playerData) {
        PostMatchPlayer winnerData = playerData.get(winner);
        PostMatchPlayer loserData = playerData.get(loser);

        boolean bothZeroPots = getHealsLeft(winnerData) == 0 && getHealsLeft(loserData) == 0;

        String winnerInfo = getPlayerInfo(winnerData, bothZeroPots);
        String loserInfo = getPlayerInfo(loserData, bothZeroPots);

        return new Object[] {
                new TextComponent[] {
                        new TextComponent(ChatColor.AQUA + "Winner: "),
                        clickToViewLine(winner, winnerInfo),
                },
                new TextComponent[] {
                        new TextComponent(ChatColor.AQUA + "Loser: "),
                        clickToViewLine(loser, loserInfo),
                }
        };
    }

    private static String getPlayerInfo(PostMatchPlayer player, boolean showHealth) {
        if (player == null)
            return "0";

        if (showHealth) {
            double health = player.getHealth() / 2.0D;
            return (health % 1 == 0 ? String.valueOf((int) health) : String.valueOf(health)) + "❤";
        } else {
            return String.valueOf(getHealsLeft(player));
        }
    }

    private static int getHealsLeft(PostMatchPlayer player) {
        if (player.getHealingMethodUsed() == null)
            return 0;
        return player.getHealingMethodUsed().count(player.getInventory());
    }

    // when viewing a 2 team match as a spectator
    static Object[] genSpectatorInvs(MatchTeam winner, MatchTeam loser) {
        return new Object[] {
                WINNER,
                clickToViewLine(winner.getAllMembers()),
                LOSER,
                clickToViewLine(loser.getAllMembers()),
        };
    }

    // when viewing a 2 team match as a participant
    static Object[] genTeamInvs(MatchTeam viewer, MatchTeam winner, MatchTeam loser) {
        return new Object[] {
                WINNER + (viewer == winner
                        ? RevilsPvP.getInstance().getMessageConfig().get("post-match-inventory.winner-team")
                        : RevilsPvP.getInstance().getMessageConfig().get("post-match-inventory.enemy-team")),
                clickToViewLine(winner.getAllMembers()),
                LOSER + (viewer == loser
                        ? RevilsPvP.getInstance().getMessageConfig().get("post-match-inventory.winner-team")
                        : RevilsPvP.getInstance().getMessageConfig().get("post-match-inventory.enemy-team")),
                clickToViewLine(loser.getAllMembers()),
        };
    }

    // when viewing a non-2 team match from any perspective
    static Object[] genGenericInvs(Collection<MatchTeam> teams) {
        Set<UUID> members = teams.stream()
                .flatMap(t -> t.getAllMembers().stream())
                .collect(Collectors.toSet());

        return new Object[] {
                PARTICIPANTS,
                clickToViewLine(members),
        };
    }

    private static TextComponent clickToViewLine(UUID member) {
        return clickToViewLine(member, null);
    }

    private static TextComponent clickToViewLine(UUID member, String pots) {
        String memberName = RevilsPvP.getInstance().getUuidCache().name(member);
        TextComponent component = new TextComponent();

        component.setText(memberName);
        component.setColor(ChatColor.WHITE);
        component.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                new ComponentBuilder(RevilsPvP.getInstance().getMessageConfig()
                        .get("post-match-inventory.click-to-view-hover").replace("<player>", memberName))
                        .create()));
        component.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/_ " + memberName));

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

    private static TextComponent[] clickToViewLine(Set<UUID> members) {
        List<TextComponent> components = new ArrayList<>();

        for (UUID member : members) {
            components.add(clickToViewLine(member));
            components.add(COMMA_COMPONENT);
        }

        components.remove(components.size() - 1); // remove trailing comma
        return components.toArray(new TextComponent[components.size()]);
    }

}