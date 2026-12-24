package eu.bcz.micetpvp.event.mode;

import eu.bcz.micetpvp.event.EventTeam;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Random-shuffle tournament round pairing strategy with anti-consecutive bye protection.
 */
public final class TournamentPairingStrategy {

    private TournamentPairingStrategy() {
    }

    public static PairResult pairRound(List<EventTeam> activeTeams, int roundNumber, Random random) {
        if (activeTeams == null || activeTeams.size() < 2) {
            return new PairResult(Collections.emptyList(),
                    activeTeams != null && activeTeams.size() == 1 ? activeTeams.get(0) : null);
        }

        List<EventTeam> pool = new ArrayList<>(activeTeams);
        Collections.shuffle(pool, random);

        EventTeam byeTeam = null;
        if ((pool.size() & 1) == 1) {
            byeTeam = selectFairByeTeam(pool, roundNumber, random);
            pool.remove(byeTeam);
            byeTeam.recordBye(roundNumber);
        }

        List<MatchPairing> pairings = new ArrayList<>(pool.size() / 2);
        for (int i = 0; i + 1 < pool.size(); i += 2) {
            pairings.add(new MatchPairing(pool.get(i), pool.get(i + 1)));
        }
        return new PairResult(pairings, byeTeam);
    }

    private static EventTeam selectFairByeTeam(List<EventTeam> pool, int roundNumber, Random random) {
        // Priority 1: avoid consecutive byes (lastByeRound != roundNumber - 1)
        // Priority 2: lowest cumulative byeCount
        List<EventTeam> bestCandidates = new ArrayList<>();
        boolean bestWasConsecutive = true;
        int bestByeCount = Integer.MAX_VALUE;

        for (EventTeam candidate : pool) {
            boolean consecutive = roundNumber > 1 && candidate.getLastByeRound() == roundNumber - 1;
            int byeCount = candidate.getByeCount();

            if (!consecutive && bestWasConsecutive) {
                bestWasConsecutive = false;
                bestByeCount = byeCount;
                bestCandidates.clear();
                bestCandidates.add(candidate);
            } else if (consecutive == bestWasConsecutive) {
                if (byeCount < bestByeCount) {
                    bestByeCount = byeCount;
                    bestCandidates.clear();
                    bestCandidates.add(candidate);
                } else if (byeCount == bestByeCount) {
                    bestCandidates.add(candidate);
                }
            }
        }
        return bestCandidates.get(random.nextInt(bestCandidates.size()));
    }

    public static final class MatchPairing {
        private final EventTeam first;
        private final EventTeam second;

        public MatchPairing(EventTeam first, EventTeam second) {
            this.first = first;
            this.second = second;
        }

        public EventTeam getFirst() {
            return first;
        }

        public EventTeam getSecond() {
            return second;
        }
    }

    public static final class PairResult {
        private final List<MatchPairing> pairings;
        private final EventTeam byeTeam;

        public PairResult(List<MatchPairing> pairings, EventTeam byeTeam) {
            this.pairings = Collections.unmodifiableList(pairings);
            this.byeTeam = byeTeam;
        }

        public List<MatchPairing> getPairings() {
            return pairings;
        }

        public EventTeam getByeTeam() {
            return byeTeam;
        }
    }
}
