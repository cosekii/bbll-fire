package com.xx.blbl.ui.playback;

/** Tells that a player which says it is playing has not moved for 10 seconds. */
final class StallWatch {
    /** The player's timer runs every 500 ms. */
    private static final int LIMIT = 20;

    private long last = -1;
    private int still;

    boolean stuck(long position) {
        still = position == last ? still + 1 : 0;
        last = position;
        return still >= LIMIT;
    }

    void reset() {
        last = -1;
        still = 0;
    }
}
