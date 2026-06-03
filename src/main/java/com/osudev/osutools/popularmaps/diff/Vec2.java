package com.osudev.osutools.popularmaps.diff;

/** Minimal 2D vector (osu! playfield coordinates). */
public record Vec2(double x, double y) {

    public Vec2 add(Vec2 o) {
        return new Vec2(x + o.x, y + o.y);
    }

    public Vec2 sub(Vec2 o) {
        return new Vec2(x - o.x, y - o.y);
    }

    public Vec2 scale(double s) {
        return new Vec2(x * s, y * s);
    }

    public double dot(Vec2 o) {
        return x * o.x + y * o.y;
    }

    public double length() {
        return Math.sqrt(x * x + y * y);
    }

    public double distance(Vec2 o) {
        return sub(o).length();
    }
}
