package com.devscafe.citymustgrow.core.social;

import java.util.Locale;

/**
 * What a player has shown of themselves to the villages, as Mount &amp; Blade's traits: generous or
 * stingy, honest or false, merciful or cruel, brave or not, each from −{@link #MOST} to {@link #MOST}.
 * Every village comes to know it (word travels); a stranger meets the player by it, and each temper
 * weighs it its own way ({@link #regard}).
 */
public record Conduct(int generosity, int honesty, int mercy, int valor) {

    public static final int MOST = 100;
    public static final Conduct UNKNOWN = new Conduct(0, 0, 0, 0);

    /** What moves it. */
    public enum Event {
        /** A gift given, taken. */
        GIFT(1, 0, 0, 0),
        /** A favour done. */
        FAVOUR_DONE(2, 5, 0, 0),
        /** A favour asked and left undone. */
        FAVOUR_ABANDONED(0, -4, 0, 0),
        /** One of a village's people struck, and it was known. */
        HURT(0, 0, -8, 0),
        /** One of a village's people killed, and it was known. */
        KILLED(0, 0, -25, 0),
        /** A monster killed inside a village. */
        HOSTILE_KILLED(0, 0, 0, 1),
        /** A word of comfort in a bad hour. */
        COMFORTED(0, 0, 2, 0),
        /** Ran off with one of a village's people against their family's will. */
        ELOPED(0, -4, 0, 0),
        /** Settled a quarrel or a wrong for the one who was right (decision missoes). */
        JUDGED_FAIRLY(0, 5, 0, 0),
        /** Sided with the one who lied. */
        JUDGED_FALSELY(0, -5, 0, 0),
        /** Sided with one of two set at odds by a third, and never saw it. */
        TAKEN_IN(0, -1, 0, 0),
        /** Made two rivals shake hands. */
        RECONCILED(0, 2, 4, 0),
        /** Accused someone of what they did not do. */
        ACCUSED_WRONGLY(0, -4, -2, 0),
        /** Let a wrong go unpunished. */
        SPARED(0, 0, 3, 0),
        /** Gave up a mission taken. */
        QUEST_ABANDONED(0, -3, 0, 0);

        final int generosity;
        final int honesty;
        final int mercy;
        final int valor;

        Event(int generosity, int honesty, int mercy, int valor) {
            this.generosity = generosity;
            this.honesty = honesty;
            this.mercy = mercy;
            this.valor = valor;
        }
    }

    /** A trait, as a word: an axis and which way it leans. */
    public enum Trait {
        GENEROUS, STINGY, HONEST, FALSE, MERCIFUL, CRUEL, BRAVE, TIMID;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** From here an axis is a trait the villages name. */
    public static final int TRAIT_AT = 20;

    public Conduct {
        generosity = Math.clamp(generosity, -MOST, MOST);
        honesty = Math.clamp(honesty, -MOST, MOST);
        mercy = Math.clamp(mercy, -MOST, MOST);
        valor = Math.clamp(valor, -MOST, MOST);
    }

    public Conduct after(Event event) {
        return new Conduct(generosity + event.generosity, honesty + event.honesty, mercy + event.mercy, valor + event.valor);
    }

    /** How the villages know the player: the sum of it, a quarter of each. */
    public int fame() {
        return (generosity + honesty + mercy + valor) / 4;
    }

    /** What {@code temper} thinks of it, −100 to 100: each temper weighs what it cares for most. */
    public int regard(Temper temper) {
        int weighed = switch (temper) {
            case CHEERFUL -> (2 * generosity + mercy + honesty) / 4;
            case GRUFF -> (2 * valor + honesty + generosity) / 4;
            case SHY -> (2 * mercy + generosity + honesty) / 4;
            case CHATTY -> fame();
            case WISE -> (2 * honesty + mercy + valor) / 4;
        };
        return Math.clamp(weighed, -MOST, MOST);
    }

    /** What a stranger of {@code temper} makes of the player before a word: −10 to 10. */
    public int firstImpression(Temper temper) {
        return Math.clamp(regard(temper) / 10, -10, 10);
    }

    /** The traits it shows, the strongest first. */
    public java.util.List<Trait> traits() {
        var shown = new java.util.ArrayList<Trait>();
        record Axis(int value, Trait up, Trait down) {
        }
        var axes = new java.util.ArrayList<>(java.util.List.of(new Axis(generosity, Trait.GENEROUS, Trait.STINGY),
                new Axis(honesty, Trait.HONEST, Trait.FALSE), new Axis(mercy, Trait.MERCIFUL, Trait.CRUEL),
                new Axis(valor, Trait.BRAVE, Trait.TIMID)));
        axes.sort(java.util.Comparator.comparingInt((Axis axis) -> -Math.abs(axis.value())));
        for (var axis : axes) {
            if (Math.abs(axis.value()) >= TRAIT_AT) {
                shown.add(axis.value() > 0 ? axis.up() : axis.down());
            }
        }
        return java.util.List.copyOf(shown);
    }
}
