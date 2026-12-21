package com.devscafe.citymustgrow.core.progression;

import static com.devscafe.citymustgrow.core.progression.Effect.ARROW_DAMAGE;
import static com.devscafe.citymustgrow.core.progression.Effect.ATTACK_SPEED;
import static com.devscafe.citymustgrow.core.progression.Effect.GUARD_CAP;
import static com.devscafe.citymustgrow.core.progression.Effect.MAX_HEALTH;
import static com.devscafe.citymustgrow.core.progression.Effect.MELEE_DAMAGE;
import static com.devscafe.citymustgrow.core.progression.Effect.MOUNT_JUMP;
import static com.devscafe.citymustgrow.core.progression.Effect.MOUNT_SPEED;
import static com.devscafe.citymustgrow.core.progression.Effect.MOVEMENT_SPEED;
import static com.devscafe.citymustgrow.core.progression.Effect.PRICE;
import static com.devscafe.citymustgrow.core.progression.Effect.RELATION_GAIN;
import static com.devscafe.citymustgrow.core.progression.Effect.WORK_SPEED;
import static com.devscafe.citymustgrow.core.progression.Effect.XP_GAIN;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Every perk and the tiers they stand in (decision ficha-do-jogador §3-4): at skill level 2 a pair,
 * at 5 a pair, at 10 (with main level 6) a master's perk. The table is the decision's.
 */
public final class PerkTree {

    /** A tier: its place, the skill level it opens at, and the main level it asks for besides. */
    public record Tier(int index, int skillLevel, int mainLevel) {
    }

    public static final List<Tier> TIERS = List.of(new Tier(0, 2, 0), new Tier(1, 5, 0), new Tier(2, 10, 6));
    /** The apprentice's perks: +25% experience of their own skill. */
    static final int APPRENTICE = 25;

    public static final PerkTree DEFAULT = new Table()
            .perk("strong_arm", Skill.COMBAT, 0, MELEE_DAMAGE, 10)
            .perk("quick_hand", Skill.COMBAT, 0, ATTACK_SPEED, 10)
            .perk("thick_skin", Skill.COMBAT, 1, MAX_HEALTH, 4)
            .perk("true_strike", Skill.COMBAT, 1, MELEE_DAMAGE, 15)
            .perk("veteran", Skill.COMBAT, 2, MELEE_DAMAGE, 10, MAX_HEALTH, 2)
            .perk("hawk_eye", Skill.ARCHERY, 0, ARROW_DAMAGE, 10)
            .perk("hunter", Skill.ARCHERY, 0, XP_GAIN, APPRENTICE)
            .perk("deep_shot", Skill.ARCHERY, 1, ARROW_DAMAGE, 15)
            .perk("light_step", Skill.ARCHERY, 1, MOVEMENT_SPEED, 5)
            .perk("master_archer", Skill.ARCHERY, 2, ARROW_DAMAGE, 20)
            .perk("gallop", Skill.RIDING, 0, MOUNT_SPEED, 10)
            .perk("leaper", Skill.RIDING, 0, MOUNT_JUMP, 15)
            .perk("horseman", Skill.RIDING, 1, MOUNT_SPEED, 10)
            .perk("squire", Skill.RIDING, 1, MOUNT_JUMP, 10, MOUNT_SPEED, 5)
            .perk("centaur", Skill.RIDING, 2, MOUNT_SPEED, 15)
            .perk("captain", Skill.LEADERSHIP, 0, GUARD_CAP, 1)
            .perk("drillmaster", Skill.LEADERSHIP, 0, XP_GAIN, APPRENTICE)
            .perk("commander", Skill.LEADERSHIP, 1, GUARD_CAP, 1)
            .perk("rallying_voice", Skill.LEADERSHIP, 1, RELATION_GAIN, 10)
            .perk("warlord", Skill.LEADERSHIP, 2, GUARD_CAP, 2)
            .perk("haggler", Skill.TRADE, 0, PRICE, 150)
            .perk("eye_for_business", Skill.TRADE, 0, XP_GAIN, APPRENTICE)
            .perk("merchant", Skill.TRADE, 1, PRICE, 100)
            .perk("regular", Skill.TRADE, 1, RELATION_GAIN, 10)
            .perk("master_merchant", Skill.TRADE, 2, PRICE, 50)
            .perk("foreman", Skill.ENGINEERING, 0, WORK_SPEED, 25)
            .perk("apprentice", Skill.ENGINEERING, 0, XP_GAIN, APPRENTICE)
            .perk("master_builder", Skill.ENGINEERING, 1, WORK_SPEED, 25)
            .perk("stonehand", Skill.ENGINEERING, 1, WORK_SPEED, 10, MELEE_DAMAGE, 5)
            .perk("architect", Skill.ENGINEERING, 2, WORK_SPEED, 50)
            .perk("silver_tongue", Skill.SPEECH, 0, RELATION_GAIN, 20)
            .perk("good_listener", Skill.SPEECH, 0, XP_GAIN, APPRENTICE)
            .perk("persuasive", Skill.SPEECH, 1, RELATION_GAIN, 20)
            .perk("smooth_talker", Skill.SPEECH, 1, PRICE, 50)
            .perk("orator", Skill.SPEECH, 2, RELATION_GAIN, 30)
            .tree();

    private final List<Perk> perks;

    private PerkTree(List<Perk> perks) {
        this.perks = List.copyOf(perks);
    }

    /** Every perk, skill by skill, tier by tier. */
    public List<Perk> perks() {
        return perks;
    }

    public Optional<Perk> find(String id) {
        return perks.stream().filter(perk -> perk.id().equals(id)).findFirst();
    }

    public List<Perk> of(Skill skill) {
        return perks.stream().filter(perk -> perk.skill() == skill).toList();
    }

    public List<Perk> of(Skill skill, int tier) {
        return perks.stream().filter(perk -> perk.skill() == skill && perk.tier() == tier).toList();
    }

    /** The table being written: one line a perk. */
    private static final class Table {

        private final List<Perk> perks = new ArrayList<>();

        Table perk(String id, Skill skill, int tier, Effect effect, int value) {
            perks.add(new Perk(id, skill, tier, List.of(new Perk.Modifier(effect, value))));
            return this;
        }

        Table perk(String id, Skill skill, int tier, Effect effect, int value, Effect second, int secondValue) {
            perks.add(new Perk(id, skill, tier, List.of(new Perk.Modifier(effect, value), new Perk.Modifier(second, secondValue))));
            return this;
        }

        PerkTree tree() {
            return new PerkTree(perks);
        }
    }
}
