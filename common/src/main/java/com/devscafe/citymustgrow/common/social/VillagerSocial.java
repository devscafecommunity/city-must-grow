package com.devscafe.citymustgrow.common.social;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.common.server.ServerRuntime;
import com.devscafe.citymustgrow.common.trade.Goods;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.social.Acquaintances;
import com.devscafe.citymustgrow.core.social.Ambient;
import com.devscafe.citymustgrow.core.social.Conversation;
import com.devscafe.citymustgrow.core.social.Conversation.Topic;
import com.devscafe.citymustgrow.core.social.Deed;
import com.devscafe.citymustgrow.core.social.Line;
import com.devscafe.citymustgrow.core.social.Mood;
import com.devscafe.citymustgrow.core.social.Conduct;
import com.devscafe.citymustgrow.core.social.Courtship;
import com.devscafe.citymustgrow.core.social.Speech;
import com.devscafe.citymustgrow.core.social.Gesture;
import com.devscafe.citymustgrow.core.social.Memory;
import com.devscafe.citymustgrow.core.social.Bond;
import com.devscafe.citymustgrow.core.social.Relation;
import com.devscafe.citymustgrow.core.social.Tastes;
import com.devscafe.citymustgrow.core.village.Incidents;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.protocol.Spoken;
import com.devscafe.citymustgrow.protocol.VillagerSays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.StreamSupport;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.phys.AABB;

/**
 * The player and a village's people (decision conversas-e-relacoes): what they answer from their
 * card, the gifts and favours they take, what they remember of a player who hurt one of them, and
 * the greetings and talk the player hears walking through the village. Who stands how with whom is
 * kept in {@link SocialSavedData}; the rules are the core's ({@code core.social}).
 */
public final class VillagerSocial {

    /** A person greets a player who comes this close (blocks). */
    static final double GREET_REACH = 4;
    /** A player overhears two people talking this close to them (blocks). */
    static final double OVERHEAR_REACH = 7;
    /** Two people this close to each other are talking (blocks). */
    static final double TOGETHER = 3;
    /** The ambient life is looked at this often (ticks). */
    public static final long STEP_TICKS = 20;
    /** When the village lacks food, a favour asks for this much bread. */
    static final int BREAD = 16;
    private static final ResourceId BREAD_ID = ResourceId.parse("minecraft:bread");

    /** Someone of a village, and the village. */
    public record Person(Village village, Inhabitant inhabitant) {
    }

    private final Supplier<Optional<ServerRuntime>> runtime;
    /** When each person last greeted each player (game time), so nobody greets twice in half a day. */
    private final Map<UUID, Map<UUID, Long>> greeted = new HashMap<>();
    /** When each player last overheard anyone (game time). */
    private final Map<UUID, Long> overheard = new HashMap<>();
    /** The answer each player is still to hear of a talk they overheard. */
    private final Map<UUID, Answering> answers = new HashMap<>();

    /** An answer still to be heard: shown from {@code next} (game time); {@code since}, when the talk began. */
    private record Answering(Component line, long since, long next) {
    }

    /** The answer of a talk overheard comes this long after what was said (ticks): time to read it. */
    static final long ANSWER_TICKS = 60;

    public VillagerSocial(Supplier<Optional<ServerRuntime>> runtime) {
        this.runtime = runtime;
    }

    /** Who {@code body} is in the census of a village of its dimension, if anyone. */
    public Optional<Person> who(Entity body) {
        if (!(body.level() instanceof ServerLevel level)) {
            return Optional.empty();
        }
        return dimension(level).flatMap(dimension -> dimension.villages().all().stream()
                .flatMap(village -> village.census().byBody(body.getUUID())
                        .filter(Inhabitant::living).map(person -> new Person(village, person)).stream())
                .findFirst());
    }

    /** How {@code person} stands with {@code player}. */
    public Relation relation(ServerLevel level, Person person, UUID player) {
        return social(level).of(person.village().id()).of(person.inhabitant().id(), player);
    }

    /** {@code player} talks with {@code body} about {@code topic}: their answer, and the relation after. */
    public Optional<VillagerSays> talk(ServerPlayer player, Entity body, Topic topic) {
        var level = player.level();
        var person = who(body);
        var dimension = dimension(level);
        if (person.isEmpty() || dimension.isEmpty()) {
            return Optional.empty();
        }
        var village = person.get().village();
        var id = person.get().inhabitant().id();
        var data = social(level);
        var acquaintances = data.of(village.id());
        long day = village.day();
        var temper = com.devscafe.citymustgrow.core.social.Temper.of(id);
        var relation = acquaintances.talk(id, player.getUUID(), day, data.conduct(player.getUUID()).firstImpression(temper));
        var facts = facts(dimension.get(), person.get(), body);
        var encounter = Conversation.encounter(id, relation, acquaintances.ties(id, player.getUUID()), topic, facts,
                acquaintances.favour(id, player.getUUID()), day, wed(data, player.getUUID(), village, id));
        encounter.asked().ifPresent(favour -> acquaintances.ask(id, player.getUUID(), favour));
        if (encounter.refused()) {
            // What they would not tell, the player may press them on today.
            acquaintances.refused(id, player.getUUID(), topic, day);
        }
        if (encounter.recalled()) {
            acquaintances.recalled(id, player.getUUID());
        }
        encounter.keepsake().ifPresent(keepsake -> {
            // A friend's keepsake, made by their hands: into the player's pack, or at their feet if it is full.
            BuiltInRegistries.ITEM.getOptional(Identifier.parse(keepsake.item().toString())).ifPresent(item -> {
                var stack = new net.minecraft.world.item.ItemStack(item, keepsake.count());
                if (!player.getInventory().add(stack)) {
                    player.drop(stack, false);
                }
            });
            acquaintances.keepsake(id, player.getUUID(), day);
        });
        data.setDirty();
        return Optional.of(says(body, encounter.line(), relation));
    }

    /** {@code player} makes {@code gesture} to {@code body}: how it is taken, and the relation after. */
    public Optional<VillagerSays> gesture(ServerPlayer player, Entity body, Gesture gesture) {
        var level = player.level();
        var person = who(body);
        var dimension = dimension(level);
        if (person.isEmpty() || dimension.isEmpty()) {
            return Optional.empty();
        }
        var village = person.get().village();
        var id = person.get().inhabitant().id();
        var data = social(level);
        var acquaintances = data.of(village.id());
        long day = village.day();
        var mood = mood(dimension.get(), village);
        var reaction = gesture.taken(id, acquaintances.of(id, player.getUUID()), acquaintances.ties(id, player.getUUID()), mood, day);
        var relation = acquaintances.of(id, player.getUUID());
        if (reaction.counted()) {
            relation = acquaintances.gesture(id, player.getUUID(), reaction.delta(), day);
            if (gesture == Gesture.COMFORT && reaction.delta() > 0) {
                data.showed(player.getUUID(), Conduct.Event.COMFORTED);
                acquaintances.remember(id, player.getUUID(), Memory.of(Memory.Kind.COMFORTED, day));
            }
            data.setDirty();
        }
        return Optional.of(says(body, reaction.line(), relation));
    }

    /**
     * {@code player} gives {@code body} what they hold: what a favour asked for goes to the village's
     * stock (as much as it asked, and as fits); anything else is a gift, one at a time, and what is no
     * gift is not taken. Their answer, and the relation after.
     */
    public Optional<VillagerSays> give(ServerPlayer player, Entity body) {
        var level = player.level();
        var person = who(body);
        var held = player.getMainHandItem();
        if (person.isEmpty()) {
            return Optional.empty();
        }
        var village = person.get().village();
        var id = person.get().inhabitant().id();
        var data = social(level);
        var acquaintances = data.of(village.id());
        long day = village.day();
        if (held.isEmpty()) {
            return Optional.of(says(body, Conversation.gift(id, Conversation.Gift.NOTHING, Optional.empty(), day),
                    acquaintances.of(id, player.getUUID())));
        }
        var item = Goods.id(held.getItem());
        var favour = acquaintances.favour(id, player.getUUID()).filter(open -> open.item().equals(item));
        if (favour.isPresent()) {
            int fits = (int) Math.min(Math.min(held.getCount(), favour.get().remaining()), village.stockpile().room(item));
            int taken = acquaintances.bring(id, player.getUUID(), item, fits);
            village.stockpile().deposit(item, taken);
            held.shrink(taken);
            dimension(level).ifPresent(dimension -> dimension.villages().save(village));
            data.setDirty();
            var left = acquaintances.favour(id, player.getUUID());
            if (left.isEmpty() && taken > 0) {
                data.showed(player.getUUID(), Conduct.Event.FAVOUR_DONE);
            }
            var line = left.isPresent()
                    ? Conversation.favourThanks(id, left.get().remaining(), item, day)
                    : Conversation.favourDone(id, day);
            return Optional.of(says(body, line, acquaintances.of(id, player.getUUID())));
        }
        var tastes = Tastes.of(id, profession(body, person.get().inhabitant()));
        int worth = tastes.worth(item);
        if (worth == 0) {
            return Optional.of(says(body, Conversation.gift(id, Conversation.Gift.REFUSED, Optional.of(item), day),
                    acquaintances.of(id, player.getUUID())));
        }
        held.consume(1, player);
        var relation = acquaintances.gift(id, player.getUUID(), worth, day, Optional.of(item));
        data.showed(player.getUUID(), Conduct.Event.GIFT);
        // A gift they loved warms a courtship; one they disliked cools it.
        courting(data, player.getUUID(), village, id).ifPresent(court -> data.setHeart(player.getUUID(),
                new Courtship.Heart(Optional.of(court.moved(worth >= Tastes.LOVED ? GIFT_WARMS : worth < 0 ? -GIFT_WARMS : 0)),
                        data.heart(player.getUUID()).married())));
        data.setDirty();
        var how = worth >= Tastes.LOVED ? Conversation.Gift.LOVED : worth >= Tastes.LIKED ? Conversation.Gift.LIKED
                : worth > 0 ? Conversation.Gift.PLAIN : Conversation.Gift.DISLIKED;
        return Optional.of(says(body, Conversation.gift(id, how, Optional.of(item), day), relation));
    }

    /**
     * {@code player} hurt (or killed) {@code creature} of {@code village}: if it is one of the
     * village's people, they, their family and the village remember it.
     */
    public void harmed(Village village, ServerPlayer player, LivingEntity creature, boolean killed) {
        var person = village.census().byBody(creature.getUUID());
        if (person.isEmpty()) {
            return;
        }
        var data = social(player.level());
        var deed = killed ? Deed.KILLED : Deed.HURT;
        boolean known = data.of(village.id()).deed(village.census(), person.get().id(), player.getUUID(), deed, village.day(),
                witnesses(village, player, creature));
        if (known) {
            // What is known tells of the player: the villages come to know it.
            data.showed(player.getUUID(), killed ? Conduct.Event.KILLED : Conduct.Event.HURT);
            courting(data, player.getUUID(), village, person.get().id()).ifPresent(court -> data.setHeart(player.getUUID(),
                    new Courtship.Heart(Optional.of(court.moved(-BLOW_COOLS)), data.heart(player.getUUID()).married())));
        }
        data.setDirty();
    }

    /** A spouse who died leaves the player widowed; the family remembers. */
    private static void widowed(SocialSavedData data, Village village) {
        for (var entry : List.copyOf(data.hearts().entrySet())) {
            var marriage = entry.getValue().married().filter(wed -> !wed.widowed() && wed.village().equals(village.id()));
            if (marriage.isPresent() && village.census().find(marriage.get().spouse()).filter(Inhabitant::living).isEmpty()) {
                var gone = marriage.get();
                data.setHeart(entry.getKey(), new Courtship.Heart(entry.getValue().courting(),
                        Optional.of(new Courtship.Marriage(gone.village(), gone.spouse(), gone.since(), true))));
            }
        }
    }

    /**
     * {@code player} presses {@code body} on what they would not tell today ({@link Speech}): if they
     * give in, their answer to it; else what they say. The relation after.
     */
    public Optional<VillagerSays> press(ServerPlayer player, Entity body, Speech.Approach approach) {
        var level = player.level();
        var person = who(body);
        var dimension = dimension(level);
        if (person.isEmpty() || dimension.isEmpty()) {
            return Optional.empty();
        }
        var village = person.get().village();
        var id = person.get().inhabitant().id();
        var data = social(level);
        var acquaintances = data.of(village.id());
        long day = village.day();
        var ties = acquaintances.ties(id, player.getUUID());
        var outcome = Speech.press(approach, id, acquaintances.of(id, player.getUUID()), ties, data.conduct(player.getUUID()),
                appearance(player), day);
        var relation = acquaintances.of(id, player.getUUID());
        var line = outcome.line();
        boolean counted = ties.speechDay() != day && ties.refused().filter(refusal -> refusal.day() == day).isPresent()
                && relation.band() != com.devscafe.citymustgrow.core.social.Band.HOSTILE;
        if (counted) {
            relation = acquaintances.pressed(id, player.getUUID(), outcome.delta(), day);
            if (outcome.success()) {
                // They give in: how they do it shows above the hotbar, and what they tell on the card.
                player.displayClientMessage(Component.translatable("citymustgrow.greet.said",
                        Component.literal(person.get().inhabitant().given()), spoken(line).component(Spoken::plainJob)), true);
                var topic = ties.refused().orElseThrow().topic();
                var answer = Conversation.yielded(id, relation, topic, facts(dimension.get(), person.get(), body),
                        acquaintances.favour(id, player.getUUID()), day);
                answer.asked().ifPresent(favour -> acquaintances.ask(id, player.getUUID(), favour));
                line = answer.line();
            }
            data.setDirty();
        }
        return Optional.of(says(body, line, relation));
    }

    /** What the player looks like to the village: the armour worn, and gold on them. */
    static Speech.Appearance appearance(ServerPlayer player) {
        boolean finery = false;
        for (var slot : new net.minecraft.world.entity.EquipmentSlot[] {net.minecraft.world.entity.EquipmentSlot.HEAD,
                net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS,
                net.minecraft.world.entity.EquipmentSlot.FEET}) {
            finery |= BuiltInRegistries.ITEM.getKey(player.getItemBySlot(slot).getItem()).getPath().startsWith("golden_");
        }
        return new Speech.Appearance(player.getArmorValue(), finery);
    }

    /** {@code player} courts {@code body}: begins it, or a scene of it. What they say, and the relation after. */
    public Optional<VillagerSays> court(ServerPlayer player, Entity body) {
        var level = player.level();
        var person = who(body);
        var dimension = dimension(level);
        if (person.isEmpty() || dimension.isEmpty()) {
            return Optional.empty();
        }
        var village = person.get().village();
        var inhabitant = person.get().inhabitant();
        var id = inhabitant.id();
        var data = social(level);
        var acquaintances = data.of(village.id());
        long day = village.day();
        var heart = data.heart(player.getUUID());
        var relation = acquaintances.of(id, player.getUUID());
        var current = courting(data, player.getUUID(), village, id);
        Courtship.Step step;
        if (current.isPresent()) {
            step = current.get().scene(relation, data.conduct(player.getUUID()), mood(dimension.get(), village), day);
        } else {
            boolean child = body instanceof Villager villager && villager.isBaby();
            boolean married = inhabitant.spouse().filter(spouse -> !spouse.value().equals(player.getUUID())).isPresent()
                    && inhabitant.spouse().flatMap(village.census()::find).filter(Inhabitant::living).isPresent();
            step = Courtship.begin(village.id(), id, new Courtship.Suitor(!child && inhabitant.adult(day), inhabitant.soldier(), married),
                    relation, acquaintances.ties(id, player.getUUID()), data.conduct(player.getUUID()), heart, day);
            if (step.refusedForGood()) {
                acquaintances.closeCourting(id, player.getUUID(), day + Courtship.CLOSED_DAYS);
            }
            // Courting another while married: the spouse hears of it.
            heart.married().filter(wed -> !wed.widowed() && !wed.spouse().equals(id)).ifPresent(wed -> data.of(wed.village())
                    .moved(wed.spouse(), player.getUUID(), Courtship.JEALOUSY));
        }
        relation = acquaintances.moved(id, player.getUUID(), step.delta());
        if (step.courtship().isPresent() || current.isPresent()) {
            data.setHeart(player.getUUID(), new Courtship.Heart(step.courtship().or(() -> current), heart.married()));
        }
        data.setDirty();
        return Optional.of(says(body, step.line(), relation));
    }

    /**
     * {@code player} asks {@code body} to marry them: ripe, a confidant, the family not against it, and
     * the dowry ({@link Courtship#DOWRY} emeralds from the player's pack, for the village's stock).
     */
    public Optional<VillagerSays> propose(ServerPlayer player, Entity body) {
        var level = player.level();
        var person = who(body);
        var dimension = dimension(level);
        if (person.isEmpty() || dimension.isEmpty()) {
            return Optional.empty();
        }
        var village = person.get().village();
        var inhabitant = person.get().inhabitant();
        var id = inhabitant.id();
        var data = social(level);
        var acquaintances = data.of(village.id());
        long day = village.day();
        var current = courting(data, player.getUUID(), village, id);
        var relation = acquaintances.of(id, player.getUUID());
        if (current.isEmpty()) {
            return Optional.of(says(body, Courtship.notCourted(id, day), relation));
        }
        var census = village.census();
        var against = census.livingPeople().stream()
                .filter(other -> inhabitant.parents().contains(other.id()) || census.kin(inhabitant, other)
                        && !other.parents().contains(id))
                .filter(other -> !acquaintances.of(other.id(), player.getUUID()).band()
                        .atLeast(com.devscafe.citymustgrow.core.social.Band.NEUTRAL))
                .map(Inhabitant::given).toList();
        int emeralds = player.getInventory().countItem(net.minecraft.world.item.Items.EMERALD);
        var step = current.get().propose(relation, against, emeralds >= Courtship.DOWRY, day);
        relation = acquaintances.moved(id, player.getUUID(), step.delta());
        if (step.wed()) {
            takeEmeralds(player, Courtship.DOWRY);
            village.stockpile().deposit(com.devscafe.citymustgrow.api.ResourceId.parse("minecraft:emerald"), Courtship.DOWRY);
            census.wedOutsider(id, new com.devscafe.citymustgrow.core.village.InhabitantId(player.getUUID()));
            dimension.get().villages().save(village);
            // The family takes the player in.
            census.livingPeople().stream().filter(other -> !other.id().equals(id) && census.kin(inhabitant, other))
                    .forEach(other -> acquaintances.moved(other.id(), player.getUUID(), Courtship.WEDDING_TO_FAMILY));
            data.setHeart(player.getUUID(), new Courtship.Heart(Optional.empty(),
                    Optional.of(new Courtship.Marriage(village.id(), id, day, false))));
            village.life().chronicle().record(day, "wedding", 1);
        } else {
            data.setHeart(player.getUUID(), new Courtship.Heart(step.courtship(), data.heart(player.getUUID()).married()));
        }
        data.setDirty();
        return Optional.of(says(body, step.line(), relation));
    }

    private static void takeEmeralds(ServerPlayer player, int count) {
        int left = count;
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize() && left > 0; slot++) {
            var stack = inventory.getItem(slot);
            if (stack.is(net.minecraft.world.item.Items.EMERALD)) {
                int taken = Math.min(left, stack.getCount());
                stack.shrink(taken);
                left -= taken;
            }
        }
    }

    /** People of the village who see a blow: this near the one struck, with the player in sight. */
    static final double WITNESS_REACH = 16;

    /** Who of {@code village} saw {@code player} strike {@code creature}: living people near it, who can see the player. */
    private static java.util.Set<com.devscafe.citymustgrow.core.village.InhabitantId> witnesses(Village village, ServerPlayer player,
                                                                                            LivingEntity creature) {
        var seen = new java.util.TreeSet<com.devscafe.citymustgrow.core.village.InhabitantId>();
        var level = player.level();
        for (var body : level.getEntitiesOfClass(LivingEntity.class, creature.getBoundingBox().inflate(WITNESS_REACH),
                body -> body != creature && body.isAlive() && (body instanceof Villager || body instanceof Actor))) {
            if (body.hasLineOfSight(player)) {
                village.census().byBody(body.getUUID()).filter(Inhabitant::living).ifPresent(witness -> seen.add(witness.id()));
            }
        }
        return seen;
    }

    /** What a loved gift adds to a courtship, a disliked one takes; what a blow to the one courted takes. */
    static final int GIFT_WARMS = 5;
    static final int BLOW_COOLS = 30;

    /** The courtship {@code player} has with {@code person} of {@code village}, if any. */
    private static Optional<Courtship> courting(SocialSavedData data, UUID player, Village village,
                                                com.devscafe.citymustgrow.core.village.InhabitantId person) {
        return data.heart(player).courting().filter(court -> court.village().equals(village.id()) && court.person().equals(person));
    }

    /** Whether {@code player} is married to {@code person} of {@code village}. */
    private static boolean wed(SocialSavedData data, UUID player, Village village, com.devscafe.citymustgrow.core.village.InhabitantId person) {
        return data.heart(player).married().filter(marriage -> !marriage.widowed() && marriage.village().equals(village.id())
                && marriage.spouse().equals(person)).isPresent();
    }

    /**
     * Scheduler job: a player walking through a village is greeted by whoever they pass, and now and
     * then overhears two of its people talking. Favours not done in time are given up.
     */
    public void step(DimensionRuntime dimension) {
        var level = dimension.level();
        long now = level.getGameTime();
        for (var player : level.players()) {
            if (player.isSpectator() || !player.isAlive()) {
                continue;
            }
            if (answering(player, now)) {
                // A talk overheard is still going on: its answer comes before anything else.
                continue;
            }
            var village = dimension.villageAt(player.blockPosition());
            if (village.isEmpty()) {
                continue;
            }
            var mood = mood(dimension, village.get());
            valor(level, player, now);
            greet(level, village.get(), player, mood, now);
            overhear(dimension, village.get(), player, mood, now);
        }
        if (now % com.devscafe.citymustgrow.core.kernel.GameTime.TICKS_PER_DAY < STEP_TICKS) {
            var data = social(level);
            for (var village : dimension.villages().all()) {
                var acquaintances = data.of(village.id());
                // Favours left undone tell of the player; what was done yesterday reaches the rest of the village.
                acquaintances.expire(village.day()).forEach(player -> data.showed(player, Conduct.Event.FAVOUR_ABANDONED));
                acquaintances.spread(village.census(), village.day());
                widowed(data, village);
            }
            data.setDirty();
        }
    }

    /** Monsters already counted to a player's valour, by their id (they lie dying for a second). */
    private final java.util.Set<UUID> slain = new java.util.HashSet<>();
    /** A monster killed this near a player inside a village counts to their valour. */
    static final double VALOR_REACH = 24;

    /** Monsters {@code player} killed inside a village show their valour (Mount &amp; Blade's trait). */
    private void valor(ServerLevel level, ServerPlayer player, long now) {
        for (var dying : level.getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class,
                player.getBoundingBox().inflate(VALOR_REACH), monster -> monster.isDeadOrDying() && monster.getKillCredit() == player)) {
            if (slain.add(dying.getUUID())) {
                social(level).showed(player.getUUID(), Conduct.Event.HOSTILE_KILLED);
            }
        }
        if (slain.size() > SLAIN_KEPT) {
            slain.clear();
        }
    }

    static final int SLAIN_KEPT = 4096;

    /** Shows the next line of a talk {@code player} overhears, when its time comes; whether one is still to come. */
    private boolean answering(ServerPlayer player, long now) {
        var talk = answers.get(player.getUUID());
        if (talk == null) {
            return false;
        }
        if (now >= talk.next() || now < talk.since()) {
            player.displayClientMessage(talk.line(), true);
            answers.remove(player.getUUID());
        }
        return true;
    }

    /** What weighs on {@code village} these days. */
    static Mood mood(DimensionRuntime dimension, Village village) {
        return Mood.of(village.life().rationing(), village.lately(Incidents.Kind.HOSTILES_SEEN),
                village.lately(Incidents.Kind.VILLAGERS_KILLED), dimension.growth().prosperity(village));
    }

    private void greet(ServerLevel level, Village village, ServerPlayer player, Mood mood, long now) {
        var near = level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(GREET_REACH),
                        body -> (body instanceof Villager villager && !villager.isBaby() || body instanceof Actor)
                                && body.hasLineOfSight(player))
                .stream().sorted(Comparator.comparingDouble(body -> body.distanceToSqr(player))).toList();
        for (var body : near) {
            var person = village.census().byBody(body.getUUID()).filter(Inhabitant::living);
            if (person.isEmpty()) {
                continue;
            }
            var last = greeted.computeIfAbsent(person.get().id().value(), id -> new HashMap<>());
            Long when = last.get(player.getUUID());
            if (when != null && now - when < Ambient.GREET_TICKS && now >= when) {
                continue;
            }
            last.put(player.getUUID(), now);
            var band = relation(level, new Person(village, person.get()), player.getUUID()).band();
            var time = Ambient.Time.of(level.getDayTime());
            var line = wed(social(level), player.getUUID(), village, person.get().id())
                    ? Ambient.spouseGreeting(person.get().id(), time, player.getName().getString(), village.day())
                    : Ambient.greeting(person.get().id(), band, time, mood, player.getName().getString(), village.day());
            player.displayClientMessage(Component.translatable("citymustgrow.greet.said", Component.literal(person.get().given()),
                    spoken(line).component(Spoken::plainJob)), true);
            body.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
            return;
        }
    }

    private void overhear(DimensionRuntime dimension, Village village, ServerPlayer player, Mood mood, long now) {
        var level = dimension.level();
        Long last = overheard.get(player.getUUID());
        if (last != null && now - last < Ambient.OVERHEAR_TICKS && now >= last) {
            return;
        }
        var talking = level.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(OVERHEAR_REACH),
                villager -> !villager.isBaby() && villager.getBrain().getActiveNonCoreActivity()
                        .filter(activity -> activity == Activity.MEET || activity == Activity.IDLE).isPresent());
        for (var speaker : talking) {
            var listener = talking.stream().filter(other -> other != speaker && other.distanceTo(speaker) <= TOGETHER).findFirst();
            var who = village.census().byBody(speaker.getUUID()).filter(Inhabitant::living);
            var to = listener.flatMap(other -> village.census().byBody(other.getUUID())).filter(Inhabitant::living);
            if (who.isEmpty() || to.isEmpty()) {
                continue;
            }
            overheard.put(player.getUUID(), now);
            var band = relation(level, new Person(village, who.get()), player.getUUID()).band();
            long moment = now / Ambient.OVERHEAR_TICKS;
            var scene = new Ambient.Scene(voice(speaker, who.get()), voice(listener.get(), to.get()), kin(who.get(), to.get()), band,
                    player.getName().getString(), village.life().chronicle().entries(), mood, wanted(dimension, village),
                    Ambient.Time.of(level.getDayTime()), village.day(), moment, third(village, who.get(), to.get(), moment));
            var talk = Ambient.exchange(scene);
            player.displayClientMessage(overheardLine(talk.lines().getFirst()), true);
            // The other answers a moment later, when the first has been read.
            answers.put(player.getUUID(), new Answering(overheardLine(talk.lines().getLast()), now, now + ANSWER_TICKS));
            // Word of mouth: what the listener heard of the player moves them a little.
            if (social(level).of(village.id()).hearsay(to.get().id(), player.getUUID(), talk.hearsay(), village.day())) {
                social(level).setDirty();
            }
            return;
        }
    }

    private static Component overheardLine(Line line) {
        return spoken(line).component(Spoken::plainJob).copy()
                .withStyle(net.minecraft.ChatFormatting.GRAY, net.minecraft.ChatFormatting.ITALIC);
    }

    /**
     * Someone the speaker has on their mind, besides the one they talk with: a friend or a rival of
     * theirs, a different one now and then.
     */
    private static Optional<Ambient.Third> third(Village village, Inhabitant speaker, Inhabitant listener, long moment) {
        var bonded = village.census().livingPeople().stream()
                .filter(other -> !other.id().equals(speaker.id()) && !other.id().equals(listener.id()))
                .filter(other -> Bond.between(speaker.id(), other.id()) != Bond.NONE)
                .toList();
        if (bonded.isEmpty()) {
            return Optional.empty();
        }
        var other = bonded.get((int) Math.floorMod(moment, (long) bonded.size()));
        return Optional.of(new Ambient.Third(other.given(), Bond.between(speaker.id(), other.id())));
    }

    /** Everyone else of the village, as {@code inhabitant} knows them: what they are to them, if kin. */
    static List<Conversation.Other> others(Village village, Inhabitant inhabitant) {
        return village.census().livingPeople().stream().filter(other -> !other.id().equals(inhabitant.id()))
                .map(other -> new Conversation.Other(other.id(), other.given(), kin(inhabitant, other)))
                .toList();
    }

    /** What {@code body} is doing, as a talk with them knows it. */
    static Conversation.Routine routine(Entity body) {
        if (body instanceof LivingEntity living && living.isSleeping()) {
            return Conversation.Routine.ASLEEP;
        }
        if (body instanceof Villager villager && villager.getBrain().getActiveNonCoreActivity()
                .filter(activity -> activity == Activity.WORK).isPresent()) {
            return Conversation.Routine.WORKING;
        }
        return Conversation.Routine.FREE;
    }

    /** One of two who talk, as the talk knows them. */
    private static Ambient.Voice voice(Entity body, Inhabitant inhabitant) {
        var job = inhabitant.serving() ? inhabitant.office() : profession(body, inhabitant);
        return new Ambient.Voice(inhabitant.id(), inhabitant.given(), job);
    }

    /** What {@code listener} is to {@code speaker}. */
    static Ambient.Kin kin(Inhabitant speaker, Inhabitant listener) {
        if (speaker.spouse().filter(listener.id()::equals).isPresent()) {
            return Ambient.Kin.SPOUSES;
        }
        if (listener.parents().contains(speaker.id())) {
            return Ambient.Kin.PARENT;
        }
        if (speaker.parents().contains(listener.id())) {
            return Ambient.Kin.CHILD;
        }
        if (speaker.parents().stream().anyMatch(listener.parents()::contains)) {
            return Ambient.Kin.SIBLINGS;
        }
        return Ambient.Kin.NONE;
    }

    /** What the village builds or wants built next, if anything. */
    private static Optional<ResourceId> wanted(DimensionRuntime dimension, Village village) {
        return village.construction().map(construction -> construction.lot().building())
                .or(() -> dimension.growth().lastDecision(village.id()).stream()
                        .filter(attempt -> attempt.outcome() != Outcome.STARTED).map(attempt -> attempt.building()).findFirst());
    }

    /** What {@code person} knows, as the conversation reads it. */
    Conversation.Facts facts(DimensionRuntime dimension, Person person, Entity body) {
        var village = person.village();
        var census = village.census();
        var inhabitant = person.inhabitant();
        var spouse = inhabitant.spouse().flatMap(census::find).map(Inhabitant::fullName);
        int children = (int) census.livingPeople().stream().filter(other -> other.parents().contains(inhabitant.id())).count();
        var parents = inhabitant.parents().stream().flatMap(id -> census.find(id).stream()).map(Inhabitant::fullName).toList();
        boolean serving = inhabitant.serving();
        var job = serving ? inhabitant.office() : profession(body, inhabitant);
        int level = body instanceof Villager villager ? villager.getVillagerData().level() : 0;
        boolean child = body instanceof Villager villager && villager.isBaby();
        var book = dimension.network().network().colonies();
        var rumours = dimension.villages().all().stream().filter(other -> !other.id().equals(village.id()))
                .sorted(Comparator.comparingLong((Village other) -> other.site().center().distanceSquared(village.site().center()))
                        .thenComparing(Village::id))
                .limit(3)
                .map(other -> new Conversation.Rumour(other.name(), other.level(),
                        book.capitalOf(other.id()).filter(other.id()::equals).isPresent()))
                .toList();
        var growth = dimension.growth();
        var wanted = wanted(dimension, village);
        return new Conversation.Facts(village.name(), job, serving, level, child, spouse, children, parents,
                village.life().chronicle().entries(), rumours, village.lately(Incidents.Kind.HOSTILES_SEEN),
                village.lately(Incidents.Kind.VILLAGERS_KILLED), growth.prosperity(village), village.life().rationing(), wanted,
                need(dimension, village), others(village, inhabitant), routine(body));
    }

    /** What a favour may ask for: food when the village rations, else what its next building lacks most. */
    private static Optional<Conversation.Need> need(DimensionRuntime dimension, Village village) {
        if (village.life().rationing()) {
            return Optional.of(new Conversation.Need(BREAD_ID, BREAD));
        }
        return dimension.growth().materialsWanted(village.id()).entrySet().stream()
                .flatMap(entry -> itemFor(entry.getKey())
                        .map(item -> new Conversation.Need(item, (int) Math.min(Integer.MAX_VALUE,
                                Math.max(0, entry.getValue() - village.stockpile().amount(item))))).stream())
                .filter(need -> need.count() > 0)
                .max(Comparator.comparingInt(Conversation.Need::count).thenComparing(need -> need.item()));
    }

    private static Optional<ResourceId> itemFor(MaterialKey key) {
        return switch (key) {
            case MaterialKey.Item item -> Optional.of(item.id());
            case MaterialKey.Tag tag -> Optional.ofNullable(Identifier.tryBuild(tag.id().namespace(), tag.id().path()))
                    .flatMap(id -> StreamSupport.stream(BuiltInRegistries.ITEM
                            .getTagOrEmpty(TagKey.create(Registries.ITEM, id)).spliterator(), false).findFirst())
                    .map(holder -> Goods.id(holder.value()));
        };
    }

    /** The vanilla profession of a villager; for one serving, the trade they had. */
    private static Optional<ResourceId> profession(Entity body, Inhabitant inhabitant) {
        if (body instanceof Villager villager) {
            return villager.getVillagerData().profession().unwrapKey()
                    .filter(key -> !key.identifier().getPath().equals("none") && !key.identifier().getPath().equals("nitwit"))
                    .map(key -> ResourceId.of(key.identifier().getNamespace(), key.identifier().getPath()));
        }
        return inhabitant.trade();
    }

    private static VillagerSays says(Entity body, Line line, Relation relation) {
        return new VillagerSays(body.getId(), spoken(line), relation.value(), relation.band().key());
    }

    /** The core's line as the wire carries it. */
    public static Spoken spoken(Line line) {
        return new Spoken(line.key(), line.fallback(), line.args().stream()
                .map(part -> new Spoken.Part(Spoken.Kind.valueOf(part.kind().name()), part.value(), part.amount()))
                .toList());
    }

    private Optional<DimensionRuntime> dimension(ServerLevel level) {
        return runtime.get().flatMap(server -> server.dimension(level.dimension()));
    }

    private static SocialSavedData social(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(SocialSavedData.TYPE);
    }

    /** For GameTests: forgets who greeted and overheard whom. */
    public void forgetAmbient() {
        greeted.clear();
        overheard.clear();
        answers.clear();
    }

    /** The acquaintances of {@code village} in {@code level} (GameTests and commands). */
    public static Acquaintances acquaintances(ServerLevel level, Village village) {
        return social(level).of(village.id());
    }
}
