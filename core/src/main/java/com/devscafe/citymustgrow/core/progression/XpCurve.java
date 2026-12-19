package com.devscafe.citymustgrow.core.progression;

/**
 * How much experience each skill level asks for (decision ficha-do-jogador §3): level {@code L}
 * needs {@code 50 × L × (L + 3)} in all, so each asks for more than the last; 20 is the most.
 */
public final class XpCurve {

    public static final int MAX_LEVEL = 20;
    private static final long STEP = 50;
    private static final int OFFSET = 3;

    /** How far into a level: its number, the experience past its threshold and what the next asks (0 at the top). */
    public record Progress(int level, long into, long span) {

        /** The share of the level under way that is done; full at the top. */
        public double fraction() {
            return span == 0 ? 1.0 : (double) into / span;
        }
    }

    private XpCurve() {
    }

    /** The experience in all that level {@code level} asks for. */
    public static long threshold(int level) {
        long clamped = Math.clamp(level, 0, MAX_LEVEL);
        return STEP * clamped * (clamped + OFFSET);
    }

    /** The level {@code xp} experience reaches. */
    public static int level(long xp) {
        int level = 0;
        while (level < MAX_LEVEL && threshold(level + 1) <= xp) {
            level++;
        }
        return level;
    }

    public static Progress progress(long xp) {
        int level = level(xp);
        long span = level == MAX_LEVEL ? 0 : threshold(level + 1) - threshold(level);
        return new Progress(level, span == 0 ? 0 : xp - threshold(level), span);
    }
}
