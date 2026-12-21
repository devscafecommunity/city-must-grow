package com.devscafe.citymustgrow.core.progression;

/**
 * Something a player did that teaches a skill (decision ficha-do-jogador §2), and how much: in
 * hundredths of an experience point per unit (a point of damage, a block ridden, an emerald traded),
 * so slow skills (riding) can teach a fraction at a time.
 */
public enum Practice {
    /** A point of melee damage dealt to a monster. */
    MELEE_HIT(Skill.COMBAT, 100),
    /** A monster killed in melee. */
    MELEE_KILL(Skill.COMBAT, 1_000),
    /** A point of arrow damage dealt to a monster. */
    ARROW_HIT(Skill.ARCHERY, 100),
    /** A monster killed by an arrow. */
    ARROW_KILL(Skill.ARCHERY, 1_000),
    /** A block ridden on a living mount: one point every four. */
    RIDDEN_BLOCK(Skill.RIDING, 25),
    /** A monster a soldier killed near the player. */
    TROOP_KILL(Skill.LEADERSHIP, 800),
    /** A soldier's branch chosen at the strategist's table. */
    GARRISON_ORDER(Skill.LEADERSHIP, 2_000),
    /** An emerald traded at a village's market. */
    TRADED_EMERALD(Skill.TRADE, 200),
    /** A step a builder took near the player (supervising the works). */
    SUPERVISED_STEP(Skill.ENGINEERING, 100),
    /** A point of relation won with someone. */
    RELATION_GAINED(Skill.SPEECH, 400),
    /** A mission settled. */
    QUEST_DONE(Skill.SPEECH, 6_000),
    /** An emerald a good of no use but its worth fetched far from where it is made (a trade run, decision comercios). */
    TRADE_RUN_EMERALD(Skill.TRADE, 300);

    private final Skill skill;
    private final int hundredths;

    Practice(Skill skill, int hundredths) {
        this.skill = skill;
        this.hundredths = hundredths;
    }

    public Skill skill() {
        return skill;
    }

    /** Hundredths of an experience point a unit of it teaches. */
    public int hundredths() {
        return hundredths;
    }
}
