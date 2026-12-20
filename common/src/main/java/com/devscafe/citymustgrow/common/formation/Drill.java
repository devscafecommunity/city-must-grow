package com.devscafe.citymustgrow.common.formation;

/**
 * What a soldier's standing orders ask of his body for a little while (decision formacoes §5): his
 * bow kept down (hold fire), his shield kept up (shield wall), his feet on the ground (dismount).
 * Each lasts until a tick of the world and is renewed by every step of his formation, so a soldier
 * no one commands any more goes back to his own ways within a second or two. Never saved.
 */
public final class Drill {

    private long holdFireUntil = Long.MIN_VALUE;
    private long shieldWallUntil = Long.MIN_VALUE;
    private long onFootUntil = Long.MIN_VALUE;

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
