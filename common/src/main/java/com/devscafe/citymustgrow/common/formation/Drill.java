package com.devscafe.citymustgrow.common.formation;

/**
 * What a soldier's standing orders ask of his body for a little while (decision formacoes §5): his
 * bow kept down (hold fire), his shield kept up (shield wall), his feet on the ground (dismount), his
 * eyes to the front at his post.
 * Each lasts until a tick of the world and is renewed by every step of his formation, so a soldier
 * no one commands any more goes back to his own ways within a second or two. Never saved.
 */
public final class Drill {

    /** A man keeping a post takes on foes this close to it, in blocks; farther, he lets them come. */
    public static final double REACH = 10;

    private long holdFireUntil = Long.MIN_VALUE;
    private long shieldWallUntil = Long.MIN_VALUE;
    private long onFootUntil = Long.MIN_VALUE;
    private long eyesFrontUntil = Long.MIN_VALUE;
    private long postUntil = Long.MIN_VALUE;
    private double postX;
    private double postZ;

    /** He keeps his bow down until {@code until}. */
    public void holdFireUntil(long until) {
        holdFireUntil = until;
    }

    /** He keeps his shield up, facing the front, until {@code until}. */
    public void shieldWallUntil(long until) {
        shieldWallUntil = until;
    }

    /** He stays off his horse until {@code until}. */
    public void onFootUntil(long until) {
        onFootUntil = until;
    }

    /** He stands at his post facing the front, and does not look about, until {@code until}. */
    public void eyesFrontUntil(long until) {
        eyesFrontUntil = until;
    }

    public boolean eyesFront(long now) {
        return now <= eyesFrontUntil;
    }

    /** He keeps a post at ({@code x}, {@code z}) until {@code until}: he takes on only foes near it. */
    public void postUntil(double x, double z, long until) {
        postX = x;
        postZ = z;
        postUntil = until;
    }

    /**
     * Whether a foe at ({@code x}, {@code z}) is one for him to take on: any, unless he keeps a post;
     * then only one within {@link #REACH} of it (a man holding a line lets a far foe come).
     */
    public boolean mayEngage(double x, double z, long now) {
        return now > postUntil || (x - postX) * (x - postX) + (z - postZ) * (z - postZ) <= REACH * REACH;
    }

    public boolean holdsFire(long now) {
        return now <= holdFireUntil;
    }

    public boolean inShieldWall(long now) {
        return now <= shieldWallUntil;
    }

    public boolean onFoot(long now) {
        return now <= onFootUntil;
    }
}
