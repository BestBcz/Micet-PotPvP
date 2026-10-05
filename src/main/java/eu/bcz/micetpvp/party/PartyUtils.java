package eu.bcz.micetpvp.party;

import com.google.common.collect.ImmutableList;

import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.Micet.botduel.BotDuelHandler;
import eu.bcz.micetpvp.kittype.KitType;
import eu.bcz.micetpvp.kittype.menu.select.SelectKitTypeMenu;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.party.menu.oddmanout.OddManOutMenu;
import eu.revils.revilspvp.kt.util.Callback;
import eu.bcz.micetpvp.validation.MicetPvPValidation;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import lombok.experimental.UtilityClass;

@UtilityClass
public final class PartyUtils {

    public static void startTeamSplit(Party party, Player initiator) {
        // will be called again but we fail fast if possible
        if (!MicetPvPValidation.canStartTeamSplit(party, initiator)) {
            return;
        }

        new SelectKitTypeMenu(kitType -> {
            initiator.closeInventory();

            if (party.getMembers().size() % 2 == 0) {
                eu.bcz.micetpvp.match.MatchOptionFlow.choose(initiator, kitType,
                        (kb, mode) -> startTeamSplit(party, initiator, kitType, false, kb, mode));
            } else {
                new OddManOutMenu(addBot -> {
                    initiator.closeInventory();
                    eu.bcz.micetpvp.match.MatchOptionFlow.choose(initiator, kitType,
                            (kb, mode) -> startTeamSplit(party, initiator, kitType, addBot, kb, mode));
                }).openMenu(initiator);
            }
        }, "Start a Team Split...").openMenu(initiator);
    }

    public static void startTeamSplit(Party party, Player initiator, KitType kitType, boolean addBot) {
        startTeamSplit(party, initiator, kitType, addBot, null);
    }

    public static void startTeamSplit(Party party, Player initiator, KitType kitType, boolean addBot,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection) {
        startTeamSplit(party, initiator, kitType, addBot, kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode.NORMAL);
    }

    public static void startTeamSplit(Party party, Player initiator, KitType kitType, boolean addBot,
            eu.bcz.micetpvp.nomisplace.KbSelection kbSelection, eu.bcz.micetpvp.builduhc.BuildUhcMode mode) {
        if (!eu.bcz.micetpvp.nomisplace.NoMisplaceKb.validate(kitType, kbSelection, initiator)) return;
        if (!MicetPvPValidation.canStartTeamSplit(party, initiator)) {
            return;
        }

        List<UUID> members = new ArrayList<>(party.getMembers());
        Collections.shuffle(members);

        Set<UUID> team1 = new HashSet<>();
        Set<UUID> team2 = new HashSet<>();
        while (members.size() >= 2) {
            team1.add(members.remove(0));
            team2.add(members.remove(0));
        }

        if (!members.isEmpty()) {
            team1.add(members.remove(0));
        }

        if (addBot) {
            int botTeamIndex = team1.size() < team2.size() ? 0 : 1;
            BotDuelHandler.getInstance().requestSplitBotBalance(
                    initiator,
                    team1,
                    team2,
                    botTeamIndex,
                    kitType, kbSelection, mode
            );
            return;
        }

        Match match = MicetPvP.getInstance().getMatchHandler().startMatch(
                ImmutableList.of(
                        new MatchTeam(team1),
                        new MatchTeam(team2)),
                kitType,
                false,
                false, new eu.bcz.micetpvp.match.MatchContext(eu.bcz.micetpvp.match.MatchKind.PARTY_TEAM_SPLIT, party).withKbSelection(kbSelection).withBuildUhcMode(mode));

        if (match == null) {
            initiator.sendMessage(ChatColor.RED + "Failed to start team split.");
            return;
        }
    }

}
