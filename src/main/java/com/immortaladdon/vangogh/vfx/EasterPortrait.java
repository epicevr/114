package com.immortaladdon.vangogh.vfx;

/** Shared presentation values. The server rolls once, after a successful cast. */
public final class EasterPortrait {
    public static final int NONE = 0, NIGHT = 1, DAY = 2;
    private EasterPortrait() { }

    public static int choose(int roll, boolean daylight) {
        if (roll < 0 || roll >= 10) throw new IllegalArgumentException("Expected one of ten equally likely rolls");
        return roll == 0 ? (daylight ? DAY : NIGHT) : NONE;
    }

    public static boolean valid(int portrait) {
        return portrait >= NONE && portrait <= DAY;
    }
}
