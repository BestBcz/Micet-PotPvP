package eu.bcz.micetpvp.party.command;

import eu.bcz.micetpvp.MicetPvPLang;
import eu.bcz.micetpvp.MicetPvP;
import eu.bcz.micetpvp.kittype.menu.select.SelectKitTypeMenu;
import eu.bcz.micetpvp.match.Match;
import eu.bcz.micetpvp.match.MatchHandler;
import eu.bcz.micetpvp.match.MatchTeam;
import eu.bcz.micetpvp.party.Party;
import eu.bcz.micetpvp.party.PartyHandler;
import eu.bcz.micetpvp.validation.MicetPvPValidation;
import eu.revils.revilspvp.kt.command.Command;
import eu.revils.revilspvp.kt.command.data.parameter.Param;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public final class PartyFfaCommand {

    @Command(names = { "party ffa", "p ffa", "t ffa", "team ffa", "f ffa" }, permission = "")
    public static void partyFfa(Player sender) {
        PartyHandler partyHandler = MicetPvP.getInstance().getPartyHandler();
        Party party = partyHandler.getParty(sender);

        if (party == null) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.not-in-party"));
        } else if (!party.isLeader(sender.getUniqueId())) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.not-leader"));
        } else {
            MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();

            if (!MicetPvPValidation.canStartFfa(party, sender)) {
                return;
            }

            new SelectKitTypeMenu(kitType -> {
                sender.closeInventory();
                eu.bcz.micetpvp.match.MatchOptionFlow.choose(sender, kitType, (kb, mode) -> {
                if (!MicetPvPValidation.canStartFfa(party, sender)) {
                    return;
                }
                if (!eu.bcz.micetpvp.nomisplace.NoMisplaceKb.validate(kitType, kb, sender)) return;

                List<MatchTeam> teams = new ArrayList<>();

                for (UUID member : party.getMembers()) {
                    teams.add(new MatchTeam(member));
                }

                if (matchHandler.startMatch(teams, kitType, false, false, new eu.bcz.micetpvp.match.MatchContext(eu.bcz.micetpvp.match.MatchKind.PARTY_FFA, party).withKbSelection(kb).withBuildUhcMode(mode)) == null)
                    sender.sendMessage(org.bukkit.ChatColor.RED + "Party FFA could not start. Check arena availability and safe center spawns.");
                });
            }, "menu.start-party-ffa", kit -> !kit.isBedFight() && !kit.isFireballFight() && !kit.isEmeraldRush()).openMenu(sender);
        }
    }

    @Command(names = { "party devffa", "p devffa", "t devffa", "team devffa", "f devffa" }, permission = "")
    public static void partyDevFfa(Player sender, @Param(name = "team size", defaultValue = "1") int teamSize) {
        if (teamSize < 1) {
            sender.sendMessage(org.bukkit.ChatColor.RED + "Team size must be positive.");
            return;
        }
        PartyHandler partyHandler = MicetPvP.getInstance().getPartyHandler();
        Party party = partyHandler.getParty(sender);

        if (party == null) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.not-in-party"));
        } else if (!party.isLeader(sender.getUniqueId())) {
            sender.sendMessage(MicetPvP.getInstance().getMessageConfig().get("party.not-leader"));
        } else {
            MatchHandler matchHandler = MicetPvP.getInstance().getMatchHandler();

            if (!MicetPvPValidation.canStartFfa(party, sender)) {
                return;
            }

            new SelectKitTypeMenu(kitType -> {
                sender.closeInventory();
                eu.bcz.micetpvp.match.MatchOptionFlow.choose(sender, kitType, (kb, mode) -> {
                if (!MicetPvPValidation.canStartFfa(party, sender)) {
                    return;
                }
                if (!eu.bcz.micetpvp.nomisplace.NoMisplaceKb.validate(kitType, kb, sender)) return;

                List<UUID> availableMembers = new ArrayList<>(party.getMembers());
                Collections.shuffle(availableMembers);

                List<MatchTeam> teams = new ArrayList<>();

                while (availableMembers.size() >= teamSize) {
                    List<UUID> teamMembers = new ArrayList<>();

                    for (int i = 0; i < teamSize; i++) {
                        teamMembers.add(availableMembers.remove(0));
                    }

                    teams.add(new MatchTeam(teamMembers));
                }

                Match match = matchHandler.startMatch(teams, kitType, false, false, new eu.bcz.micetpvp.match.MatchContext(eu.bcz.micetpvp.match.MatchKind.PARTY_FFA, party).withKbSelection(kb).withBuildUhcMode(mode));

                if (match != null) {
                    for (UUID leftOut : availableMembers) {
                        match.addSpectator(Bukkit.getPlayer(leftOut), null);
                    }
                }
                });
            }, "menu.start-dev-party-ffa", kit -> !kit.isBedFight() && !kit.isFireballFight() && !kit.isEmeraldRush()).openMenu(sender);
        }
    }

}
