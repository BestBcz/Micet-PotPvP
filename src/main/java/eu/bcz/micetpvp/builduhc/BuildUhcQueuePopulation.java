package eu.bcz.micetpvp.builduhc;

public final class BuildUhcQueuePopulation {
    private final int queued;
    private final int fighting;

    public BuildUhcQueuePopulation(int queued, int fighting) {
        this.queued = queued;
        this.fighting = fighting;
    }

    public int getQueued() { return queued; }
    public int getFighting() { return fighting; }

    public int getStackSize() {
        if (queued == 1 && fighting == 0) return 2;
        return (int) Math.max(1L, Math.min(64L, (long) queued + fighting));
    }
}
