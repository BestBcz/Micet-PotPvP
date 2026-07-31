package eu.bcz.micetpvp.match;

import eu.bcz.micetpvp.match.listener.MatchDurationLimitListener;

/**
 * Describes a reason for a match's termination
 */
public enum MatchEndReason {

    /**
     * All enemies have been eliminated,
     * leaving only one {@link MatchTeam} with >= 1 alive players.
     */
    ENEMIES_ELIMINATED,

    /**
     * A player voluntarily forfeited, eliminating their team.
     */
    FORFEIT,

    /**
     * The match duration exceeded a predefined limit and ended in a draw.
     * @see MatchDurationLimitListener
     */
    DURATION_LIMIT_EXCEEDED

}
