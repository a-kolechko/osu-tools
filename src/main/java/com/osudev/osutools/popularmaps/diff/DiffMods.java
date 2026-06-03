package com.osudev.osutools.popularmaps.diff;

/** osu! legacy mod bits relevant to std difficulty/pp, with derived helpers. */
public final class DiffMods {

    public static final int EZ = 1 << 1;
    public static final int HD = 1 << 3;
    public static final int HR = 1 << 4;
    public static final int DT = 1 << 6;
    public static final int HT = 1 << 8;
    public static final int NC = 1 << 9;
    public static final int FL = 1 << 10;

    public final int bits;
    public final boolean hr, ez, hd, fl;
    public final double clockRate;

    public DiffMods(int bits) {
        this.bits = bits;
        this.hr = (bits & HR) != 0;
        this.ez = (bits & EZ) != 0;
        this.hd = (bits & HD) != 0;
        this.fl = (bits & FL) != 0;
        if ((bits & DT) != 0 || (bits & NC) != 0) {
            this.clockRate = 1.5;
        } else if ((bits & HT) != 0) {
            this.clockRate = 0.75;
        } else {
            this.clockRate = 1.0;
        }
    }

    /** Apply HR/EZ to a difficulty stat (CS/AR/OD), capped at 10. */
    public double adjust(double value) {
        if (hr) {
            return Math.min(value * 1.4, 10.0);
        }
        if (ez) {
            return value * 0.5;
        }
        return value;
    }

    /** CS uses a 1.3 multiplier under HR (not 1.4). */
    public double adjustCs(double cs) {
        if (hr) {
            return Math.min(cs * 1.3, 10.0);
        }
        if (ez) {
            return cs * 0.5;
        }
        return cs;
    }
}
