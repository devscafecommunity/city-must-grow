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
import com.devscafe.citymustgrow.core.social.Relation;
import com.devscafe.citymustgrow.core.social.Tastes;
import com.devscafe.citymustgrow.core.village.Incidents;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.protocol.Spoken;
import com.devscafe.citymustgrow.protocol.VillagerSays;
import java.util.Comparator;
import java.util.HashMap;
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
        var relation = acquaintances.talk(id, player.getUUID(), day);
        var facts = facts(dimension.get(), person.get(), body);
        var answer = Conversation.answer(id, relation, topic, facts, acquaintances.favour(id, player.getUUID()), day);
        answer.asked().ifPresent(favour -> acquaintances.ask(id, player.getUUID(), favour));
        data.setDirty();
        return Optional.of(says(body, answer.line(), relation));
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
            return Optional.of(says(body, Line.of("citymustgrow.talk.gift.nothing"), acquaintances.of(id, player.getUUID())));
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
            var line = left.isPresent()
                    ? Line.of("citymustgrow.talk.favour.thanks", Line.Part.number(left.get().remaining()),
                            Line.Part.of(Line.Kind.ITEM, item.toString()))
                    : Line.of("citymustgrow.talk.favour.done");
            return Optional.of(says(body, line, acquaintances.of(id, player.getUUID())));
        }
        var tastes = Tastes.of(id, profession(body, person.get().inhabitant()));
        int worth = tastes.worth(item);
        if (worth == 0) {
            return Optional.of(says(body, Line.of("citymustgrow.talk.gift.refused", Line.Part.of(Line.Kind.ITEM, item.toString())),
                    acquaintances.of(id, player.getUUID())));
        }
        held.consume(1, player);
        var relation = acquaintances.gift(id, player.getUUID(), worth, day);
        data.setDirty();
        String how = worth >= Tastes.LOVED ? "loved" : worth >= Tastes.LIKED ? "liked" : worth > 0 ? "plain" : "disliked";
        return Optional.of(says(body, Line.of("citymustgrow.talk.gift." + how, Line.Part.of(Line.Kind.ITEM, item.toString())),
                relation));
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
        data.of(village.id()).deed(village.census(), person.get().id(), player.getUUID(), killed ? Deed.KILLED : Deed.HURT);
        data.setDirty();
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
            var village = dimension.villageAt(player.blockPosition());
            if (village.isEmpty()) {
                continue;
            }
            greet(level, village.get(), player, now);
            overhear(level, village.get(), player, now);
        }
        if (now % com.devscafe.citymustgrow.core.kernel.GameTime.TICKS_PER_DAY < STEP_TICKS) {
            var data = social(level);
            dimension.villages().all().forEach(village -> data.of(village.id()).expire(village.day()));
            data.setDirty();
        }
    }

    private void greet(ServerLevel level, Village village, ServerPlayer player, long now) {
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
            var line = Ambient.greeting(person.get().id(), band, Ambient.Time.of(level.getDayTime()),
                    player.getName().getString(), village.day());
            player.displayClientMessage(Component.translatable("citymustgrow.greet.said", Component.literal(person.get().given()),
                    spoken(line).component(Spoken::plainJob)), true);
            body.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
            return;
        }
    }

    private void overhear(ServerLevel level, Village village, ServerPlayer player, long now) {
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
            var line = Ambient.overheard(who.get().id(), who.get().given(), to.get().given(), band, player.getName().getString(),
                    village.life().chronicle().entries(), village.day());
            player.displayClientMessage(spoken(line).component(Spoken::plainJob).copy()
                    .withStyle(net.minecraft.ChatFormatting.GRAY, net.minecraft.ChatFormatting.ITALIC), true);
            return;
        }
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
        var wanted = village.construction().map(construction -> construction.lot().building())
                .or(() -> growth.lastDecision(village.id()).stream()
                        .filter(attempt -> attempt.outcome() != Outcome.STARTED).map(attempt -> attempt.building()).findFirst());
        return new Conversation.Facts(village.name(), job, serving, level, child, spouse, children, parents,
                village.life().chronicle().entries(), rumours, village.lately(Incidents.Kind.HOSTILES_SEEN),
                village.lately(Incidents.Kind.VILLAGERS_KILLED), growth.prosperity(village), village.life().rationing(), wanted,
                need(dimension, village));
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
    }

    /** The acquaintances of {@code village} in {@code level} (GameTests and commands). */
    public static Acquaintances acquaintances(ServerLevel level, Village village) {
        return social(level).of(village.id());
    }
}
