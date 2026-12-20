package com.devscafe.citymustgrow.common.tavern;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Gears;
import com.devscafe.citymustgrow.common.actor.Persona;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.common.connection.ClientPayloads;
import com.devscafe.citymustgrow.common.sheet.Sheets;
import com.devscafe.citymustgrow.core.progression.PerkTree;
import com.devscafe.citymustgrow.core.progression.Sheet;
import com.devscafe.citymustgrow.core.tavern.Companion;
import com.devscafe.citymustgrow.core.tavern.Hiring;
import com.devscafe.citymustgrow.core.tavern.MercenaryBand;
import com.devscafe.citymustgrow.core.tavern.Payroll;
import com.devscafe.citymustgrow.core.tavern.Presence;
import com.devscafe.citymustgrow.core.tavern.Retinue;
import com.devscafe.citymustgrow.core.tavern.TavernRoster;
import com.devscafe.citymustgrow.core.tavern.Terms;
import com.devscafe.citymustgrow.core.tavern.Visitor;
import com.devscafe.citymustgrow.core.tavern.Week;
import com.devscafe.citymustgrow.core.tavern.Whereabouts;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.protocol.ActorView;
import com.devscafe.citymustgrow.protocol.Face;
import com.devscafe.citymustgrow.protocol.MarketOffer;
import com.devscafe.citymustgrow.protocol.TavernAct;
import com.devscafe.citymustgrow.protocol.TavernTalk;
import com.devscafe.citymustgrow.protocol.TavernView;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/**
 * Taverns and the people in them (decision tavernas-e-mercenarios, «taberna viva»): the server side.
 * A village's tavern has its keeper behind the bar, who sells the tavern's drink, food and a bed for
 * the night ({@link Stall}). The people for hire are there in body, not every day
 * ({@link Presence}): one man for each band in today, standing, and the companions sitting at the
 * tables ({@link TavernFolk}); using one opens a talk with them ({@link TavernTalk}: plain with a
 * band's man, richer with a companion), and from it a hire ({@link TavernAct}) is checked again
 * here, paid from the player's purse and joins the player's retinue, whose bodies follow them
 * ({@link RetinueBodies}). Travellers (a bard, a bookseller, a travelling merchant in place of
 * vanilla's wandering trader) come for a few days now and then. Every day the retinue is paid its
 * wages or those unpaid leave ({@link Payroll}). The rules are the core's ({@code core.tavern}); the
 * world's state is {@link TavernSavedData}. With the {@code taverns} system off no keeper stands,
 * nothing is for hire and no one is paid (those who follow still follow); with {@code visitors} off
 * no traveller comes and vanilla's wandering trader is left alone.
 */
public final class Taverns {

    public static final ResourceId KEEPER = ResourceId.parse("citymustgrow:tavern_keeper");
    /** A talk ends when the player walks this far from whom they talk with. */
    public static final double AT_THE_BAR = 6;
    /** A player this close to a tavern's walls (and a few blocks up or down) is in it. */
    static final int IN_THE_TAVERN = 3;
    private static final long DAY = 24_000L;
    /** Bodies are seen to twice a second; keepers every five seconds. */
    private static final int FOLLOW_EVERY = 10;
    private static final int KEEP_EVERY = 100;
    /** A keeper this far from their place behind the bar walks back to it. */
    private static final double KEEPER_LEASH = 2;
    private static final double LOOK_FOR_KEEPER = 24;

    private final Personas personas;
    private final Companions companions;
    private final Visitors visitors;
    private final RetinueBodies bodies = new RetinueBodies();
    private RetinueOrders orders = RetinueOrders.NONE;
    private final TavernFolk folk = new TavernFolk();
    /** The keeper's and the travellers' wares, by who sells them (tavern and keeper or visitor). */
    private final Map<String, Stall> stalls = new java.util.LinkedHashMap<>();
    /** The day each player last heard a bard's song (a song cheers once a day). */
    private final Map<UUID, Long> songs = new java.util.LinkedHashMap<>();
    private volatile Predicate<ServerLevel> enabled = level -> true;
    private volatile Predicate<ServerLevel> travelling = level -> true;
    private long ticks;

    public Taverns(Personas personas, Companions companions, Visitors visitors) {
        this.personas = personas;
        this.companions = companions;
        this.visitors = visitors;
    }

    /** Set once by the composition root: whether the system runs in a level (the {@code taverns} switch). */
    public void enabledBy(Predicate<ServerLevel> switchedOn) {
        enabled = switchedOn;
    }

    /** Whether the taverns (and so the retinue) are on in {@code level}. */
    public boolean on(ServerLevel level) {
        return enabled.test(level);
    }

    /** Set once by the composition root: whether travellers come in a level (the {@code visitors} switch). */
    public void visitorsBy(Predicate<ServerLevel> switchedOn) {
        travelling = switchedOn;
    }

    public Companions companions() {
        return companions;
    }

    public Visitors visitors() {
        return visitors;
    }

    /** The people in the taverns in body. */
    public TavernFolk folk() {
        return folk;
    }

    /** The caravan master tells the taverns what each player told their followers (decision mestre-da-caravana). */
    public void ordersBy(RetinueOrders told) {
        orders = java.util.Objects.requireNonNull(told, "told");
    }

    public RetinueBodies bodies() {
        return bodies;
    }

    /** The world's taverns' state. */
    public static TavernSavedData data(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(TavernSavedData.TYPE);
    }

    /** The day of the world, for weeks and wages. */
    public static long today(ServerLevel level) {
        return level.getServer().overworld().getDayTime() / DAY;
    }

    /** The body a companion always has: the same face on the tavern's card and in the world. */
    public static UUID companionBody(String id) {
        return UUID.nameUUIDFromBytes(("citymustgrow:companion/" + id).getBytes(StandardCharsets.UTF_8));
    }

    // --- The keeper ---

    /**
     * Loader hook: a use on a tavern's keeper opens what the tavern sells; a use on one of the people
     * in it opens a talk with them. The off hand opens nothing more.
     */
    public InteractionResult onEntityUse(Player player, InteractionHand hand, Entity target) {
        boolean keeper = target instanceof Actor actor && actor.persona().filter(KEEPER::equals).isPresent();
        var who = folk.who(target);
        if ((!keeper && who.isEmpty()) || !(player instanceof ServerPlayer drinker) || drinker.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.SUCCESS;
        }
        if (keeper) {
            serve(drinker, (Actor) target);
            return InteractionResult.SUCCESS;
        }
        var talk = talk(drinker, who.get());
        if (talk.isEmpty()) {
            drinker.displayClientMessage(Component.translatable("citymustgrow.tavern.closed"), true);
            return InteractionResult.SUCCESS;
        }
        ClientPayloads.send(drinker, talk.get());
        return InteractionResult.SUCCESS;
    }

    /** The keeper opens the tavern's goods to {@code drinker}: drink, food, a bed for the night. */
    private void serve(ServerPlayer drinker, Actor keeper) {
        var level = drinker.level();
        var tavern = keeper.village().filter(village -> enabled.test(level)).flatMap(village -> TavernPlaces.of(level, village));
        if (tavern.isEmpty()) {
            drinker.displayClientMessage(Component.translatable("citymustgrow.tavern.closed"), true);
            return;
        }
        var stall = stalls.computeIfAbsent(tavern.get().id().value() + "/keeper", key -> new Stall(keeper, KEEPER));
        stall.open(drinker, today(level), Component.translatable("citymustgrow.tavern.goods", tavern.get().village().name()));
    }

    /** Keeps a keeper behind each tavern's bar: one is given where none stands, one away walks back. */
    public void keep(ServerLevel level) {
        if (!enabled.test(level)) {
            return;
        }
        var persona = personas.get(KEEPER);
        if (persona.isEmpty()) {
            return;
        }
        if (travelling.test(level) && level == level.getServer().overworld()) {
            Travellers.retireWanderingTrader(level);
        }
        for (var tavern : TavernPlaces.of(level)) {
            var spot = tavern.keeper();
            if (!level.isPositionEntityTicking(spot)) {
                continue;
            }
            keepFolk(level, tavern);
            var keepers = level.getEntitiesOfClass(Actor.class, new AABB(spot).inflate(LOOK_FOR_KEEPER),
                    actor -> actor.isAlive() && actor.persona().filter(KEEPER::equals).isPresent()
                            && actor.village().filter(tavern.id()::equals).isPresent());
            if (keepers.isEmpty()) {
                var keeper = Actor.spawn(level, persona.get(), spot);
                keeper.serve(tavern.id(), tavern.village().name(), persona.get());
                continue;
            }
            var keeper = keepers.getFirst();
            keepers.stream().skip(1).forEach(Actor::discard);
            if (keeper.position().distanceTo(spot.getBottomCenter()) > KEEPER_LEASH) {
                keeper.followOrdersUntil(level.getGameTime() + KEEP_EVERY);
                keeper.getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 0.6);
            } else {
                // Stays behind the bar: no strolling off it.
                keeper.followOrdersUntil(level.getGameTime() + KEEP_EVERY + 1);
                keeper.getNavigation().stop();
            }
        }
    }

    // --- Who is in today ---

    /** Who is in {@code tavern} today: the men of this week's bands still for hire, the companions seated there, the travellers. */
    public Presence.Today today(ServerLevel level, TavernPlaces.Tavern tavern) {
        long day = today(level);
        long week = Week.of(day);
        var data = data(level);
        var guests = travelling.test(level) ? visitors.all().values() : List.<Visitor>of();
        // The week's bands all draw their day; one hired since has no man here (and lets no other in).
        var drawn = Presence.of(level.getServer().overworld().getSeed(), tavern.id(), day, bands(level, tavern),
                seated(level).getOrDefault(tavern.id(), List.of()), guests);
        return new Presence.Today(drawn.bands().stream().filter(index -> !data.hired(tavern.id(), week, index)).toList(),
                drawn.companions(), drawn.visitors());
    }

    /** Gives a body to whoever is in {@code tavern} today and sends away those who are not. */
    public void keepFolk(ServerLevel level, TavernPlaces.Tavern tavern) {
        var today = today(level, tavern);
        var spots = TavernRoom.of(level, tavern);
        var wanted = new java.util.ArrayList<TavernFolk.Wanted>();
        var floor = spots.floor().iterator();
        var chairs = spots.chairs().iterator();
        long week = Week.of(today(level));
        var bands = bands(level, tavern);
        for (int index : today.bands()) {
            var band = bands.stream().filter(found -> found.index() == index).findFirst();
            var persona = band.flatMap(found -> personas.get(found.troop()));
            if (persona.isEmpty() || !floor.hasNext()) {
                continue;
            }
            wanted.add(new TavernFolk.Wanted(new TavernFolk.Who(tavern.id(), TavernFolk.Kind.BAND, Integer.toString(index)), persona.get(),
                    Component.translatable("citymustgrow.tavern.mercenary", Component.translatable(persona.get().nameKey())),
                    Optional.of(bandFace(tavern, week, index)), Optional.empty(), floor.next(), Optional.empty()));
        }
        for (var id : today.companions()) {
            var companion = companions.get(id);
            var persona = companion.flatMap(found -> personas.get(found.troop()));
            if (persona.isEmpty()) {
                continue;
            }
            var chair = chairs.hasNext() ? Optional.of(chairs.next()) : Optional.<TavernRoom.Chair>empty();
            var at = chair.map(TavernRoom.Chair::at).or(() -> floor.hasNext() ? Optional.of(floor.next()) : Optional.empty());
            if (at.isEmpty()) {
                continue;
            }
            wanted.add(new TavernFolk.Wanted(new TavernFolk.Who(tavern.id(), TavernFolk.Kind.COMPANION, id), persona.get(),
                    Component.literal(companion.get().name()), Optional.of(companionBody(id)),
                    Optional.of(companion.get().woman() ? ActorView.Sex.WOMAN : ActorView.Sex.MAN), at.get(), chair));
        }
        for (var visitor : today.visitors()) {
            var persona = personas.get(visitor.persona());
            if (persona.isEmpty() || !floor.hasNext()) {
                continue;
            }
            wanted.add(new TavernFolk.Wanted(new TavernFolk.Who(tavern.id(), TavernFolk.Kind.VISITOR, visitor.id().toString()),
                    persona.get(), Component.translatable(VisitorFiles.nameKey(visitor.id())), Optional.empty(), Optional.empty(),
                    floor.next(), Optional.empty()));
        }
        folk.keep(level, tavern, wanted);
    }

    /** The face of the man band {@code index} sent this week: the same in the world and in the talk. */
    static UUID bandFace(TavernPlaces.Tavern tavern, long week, int index) {
        return UUID.nameUUIDFromBytes((tavern.id().value() + "/" + week + "/" + index).getBytes(StandardCharsets.UTF_8));
    }

    // --- What the tavern shows ---

    /** This week's bands in the tavern of {@code village}. */
    public List<MercenaryBand> bands(ServerLevel level, TavernPlaces.Tavern tavern) {
        var tree = personas.tree();
        return TavernRoster.bands(tree, tree.cultureOf(tavern.village().site().landscape()), tavern.village().level(),
                level.getServer().overworld().getSeed(), tavern.id(), Week.of(today(level)));
    }

    /** The companions sitting in each tavern of the level this week. */
    public Map<VillageId, List<Companion>> seated(ServerLevel level) {
        var taverns = TavernPlaces.of(level).stream().map(TavernPlaces.Tavern::id).toList();
        return Whereabouts.of(companions.all().values(), data(level).taken(), taverns, level.getServer().overworld().getSeed(),
                Week.of(today(level)));
    }

    /** The terms {@code player} hires on. */
    public static Terms terms(ServerPlayer player) {
        var level = player.level();
        var sheet = Sheets.on(level) ? Sheets.of(level, player.getUUID()) : Sheet.NEW;
        return Terms.of(sheet, PerkTree.DEFAULT);
    }

    /** The tavern of {@code village} as {@code player} sees it from its bar; empty if it has none standing (or the system is off). */
    public Optional<TavernView> view(ServerPlayer player, VillageId village) {
        var level = player.level();
        if (!enabled.test(level)) {
            return Optional.empty();
        }
        return TavernPlaces.of(level, village).map(tavern -> view(player, tavern));
    }

    private TavernView view(ServerPlayer player, TavernPlaces.Tavern tavern) {
        var level = player.level();
        var data = data(level);
        var terms = terms(player);
        var retinue = data.retinue(player.getUUID());
        int purse = Purse.count(player);
        long week = Week.of(today(level));
        var today = today(level, tavern);
        var bands = bands(level, tavern).stream().map(band -> {
            var verdict = Hiring.band(new Hiring.BandAsk(today.bands().contains(band.index()), band.count(),
                    terms.cap() - retinue.size(), band.price(terms), purse));
            var who = bandFace(tavern, week, band.index());
            return new TavernView.Band(band.index(), band.troop().toString(), band.tier(), band.count(), band.price(terms),
                    band.wage(terms), new Face(band.troop().path(), who, ActorView.Sex.UNKNOWN), Gears.of(personas.get(band.troop())),
                    TavernView.Verdict.valueOf(verdict.name()));
        }).toList();
        var heroes = seated(level).getOrDefault(tavern.id(), List.of()).stream()
                .map(companion -> hero(player, companion, retinue, terms, purse, today.companions().contains(companion.id()))).toList();
        var keeper = tavern.keeper();
        return new TavernView(tavern.village().name(), tavern.id().value().toString(),
                new MarketOffer.Anchor(keeper.getX() + 0.5, keeper.getY(), keeper.getZ() + 0.5, AT_THE_BAR + 2), purse,
                terms.hireDiscount(), terms.wageDiscount(), retinue.size(), terms.cap(), retinue.dailyWages(),
                Week.DAYS - Math.floorMod(today(level), Week.DAYS), bands, heroes);
    }

    private TavernView.Hero hero(ServerPlayer player, Companion companion, Retinue retinue, Terms terms, int purse, boolean in) {
        var asked = Hiring.companion(ask(player, companion, retinue, terms, purse));
        // One who is not down in the taproom today cannot be asked today.
        var verdict = asked == Hiring.Verdict.OK && !in ? Hiring.Verdict.GONE : asked;
        var skills = companion.skills().entrySet().stream()
                .map(entry -> new TavernView.Skill(entry.getKey().key(), entry.getValue())).toList();
        return new TavernView.Hero(companion.id(), companion.name(), companion.culture().toString(), companion.troop().toString(),
                new Face(companion.troop().path(), companionBody(companion.id()), companion.woman() ? ActorView.Sex.WOMAN : ActorView.Sex.MAN),
                Gears.of(personas.get(companion.troop())), companion.story(), skills, companion.traits(), companion.price(),
                companion.wage(), companion.minLevel(), names(companion.likes()), names(companion.dislikes()),
                TavernView.Verdict.valueOf(verdict.name()));
    }

    private Hiring.CompanionAsk ask(ServerPlayer player, Companion companion, Retinue retinue, Terms terms, int purse) {
        var level = player.level();
        int mainLevel = (Sheets.on(level) ? Sheets.of(level, player.getUUID()) : Sheet.NEW).mainLevel();
        return new Hiring.CompanionAsk(companion, data(level).owner(companion.id()), player.getUUID(), retinue, terms.cap(),
                mainLevel, purse);
    }

    private List<String> names(List<String> ids) {
        return ids.stream().map(id -> companions.get(id).map(Companion::name).orElse(id)).toList();
    }

    // --- Hiring ---

    /**
     * Loader hook: the player acts in a talk at a tavern (hires, asks to join, asks for a song or the
     * wares); a hire is answered on the action bar and the talk is sent again as it now is.
     */
    public void onAct(ServerPlayer player, TavernAct act) {
        var verdict = act(player, act);
        if (act.action() == TavernAct.Action.HIRE || act.action() == TavernAct.Action.RECRUIT) {
            player.displayClientMessage(Component.translatable("citymustgrow.tavern.verdict." + verdict.name().toLowerCase(java.util.Locale.ROOT)),
                    true);
        }
        if (act.action() == TavernAct.Action.TRADE && verdict == Hiring.Verdict.OK) {
            return;
        }
        var kind = switch (act.action()) {
            case HIRE -> TavernFolk.Kind.BAND;
            case RECRUIT -> TavernFolk.Kind.COMPANION;
            case LISTEN, TRADE -> TavernFolk.Kind.VISITOR;
        };
        var id = act.action() == TavernAct.Action.HIRE ? Integer.toString(act.band()) : act.companion();
        parseVillage(act.tavern()).flatMap(village -> talk(player, new TavernFolk.Who(village, kind, id)))
                .ifPresent(talk -> ClientPayloads.send(player, talk));
    }

    /** What the player's act comes to: done ({@code OK}) or why not. */
    public Hiring.Verdict act(ServerPlayer player, TavernAct act) {
        var level = player.level();
        var tavern = parseVillage(act.tavern()).flatMap(village -> TavernPlaces.of(level, village))
                .filter(found -> enabled.test(level))
                .filter(found -> inside(player, found));
        if (tavern.isEmpty()) {
            return Hiring.Verdict.GONE;
        }
        return switch (act.action()) {
            case HIRE -> hire(player, tavern.get(), act.band());
            case RECRUIT -> recruit(player, tavern.get(), act.companion());
            case LISTEN -> listen(player, tavern.get(), act.companion());
            case TRADE -> trade(player, tavern.get(), act.companion());
        };
    }

    /** Whether {@code player} is in {@code tavern}: within its walls, a few blocks either way. */
    static boolean inside(ServerPlayer player, TavernPlaces.Tavern tavern) {
        var lot = tavern.lot();
        var at = player.blockPosition();
        return at.getX() >= lot.origin().x() - IN_THE_TAVERN && at.getX() <= lot.maxX() + IN_THE_TAVERN
                && at.getZ() >= lot.origin().z() - IN_THE_TAVERN && at.getZ() <= lot.maxZ() + IN_THE_TAVERN
                && Math.abs(at.getY() - tavern.keeper().getY()) <= 2 * IN_THE_TAVERN;
    }

    /**
     * A talk with {@code who} in their tavern as {@code player} sees it; empty if the tavern is gone,
     * closed, or they are not in today.
     */
    public Optional<TavernTalk> talk(ServerPlayer player, TavernFolk.Who who) {
        var level = player.level();
        if (!enabled.test(level)) {
            return Optional.empty();
        }
        return TavernPlaces.of(level, who.tavern()).flatMap(tavern -> talk(player, tavern, who));
    }

    private Optional<TavernTalk> talk(ServerPlayer player, TavernPlaces.Tavern tavern, TavernFolk.Who who) {
        var level = player.level();
        var view = view(player, tavern);
        var body = folk.body(who);
        // Where they are; one who left the taproom (hired, now following) is where the player is.
        var at = body.map(Entity::position).orElse(player.position());
        var anchor = new MarketOffer.Anchor(at.x, at.y, at.z, AT_THE_BAR + 2);
        return switch (who.kind()) {
            case BAND -> view.bands().stream().filter(band -> Integer.toString(band.index()).equals(who.id())).findFirst()
                    .map(band -> new TavernTalk(TavernTalk.Subject.BAND, who.id(), "", band.face(), band.gear(), List.of(), anchor, view));
            case COMPANION -> companionTalk(player, view, who.id(), anchor);
            case VISITOR -> visiting(level, tavern, who.id()).map(visitor -> new TavernTalk(TavernTalk.Subject.valueOf(visitor.kind().name()),
                    who.id(), VisitorFiles.nameKey(visitor.id()), body.map(Actor::face)
                    .orElse(new Face(visitor.persona().path(), UUID.nameUUIDFromBytes(who.key().getBytes(StandardCharsets.UTF_8)),
                            ActorView.Sex.UNKNOWN)),
                    Gears.of(personas.get(visitor.persona())),
                    Travellers.said(level, visitor, tavern.id(), today(level), level.getServer().overworld().getSeed()), anchor, view));
        };
    }

    /**
     * A talk with the companion {@code id}: one sitting here, or one who has just joined this player
     * (no longer seated anywhere: the talk says they follow the player now).
     */
    private Optional<TavernTalk> companionTalk(ServerPlayer player, TavernView view, String id, MarketOffer.Anchor anchor) {
        var shown = view.companions().stream().filter(hero -> hero.id().equals(id)).findFirst().map(hero -> view)
                .or(() -> companions.get(id).filter(companion -> data(player.level()).owner(id).filter(player.getUUID()::equals).isPresent())
                        .map(companion -> {
                            var heroes = new java.util.ArrayList<>(view.companions());
                            heroes.add(hero(player, companion, data(player.level()).retinue(player.getUUID()), terms(player),
                                    Purse.count(player), false));
                            return new TavernView(view.village(), view.tavern(), view.anchor(), view.purse(), view.hireDiscount(),
                                    view.wageDiscount(), view.retinue(), view.cap(), view.dailyWages(), view.daysLeft(), view.bands(), heroes);
                        }));
        return shown.flatMap(tavern -> tavern.companions().stream().filter(hero -> hero.id().equals(id)).findFirst()
                .map(hero -> new TavernTalk(TavernTalk.Subject.COMPANION, id, hero.name(), hero.face(), hero.gear(), List.of(), anchor,
                        tavern)));
    }

    /** The visitor {@code id} if they stay at {@code tavern} today. */
    private Optional<Visitor> visiting(ServerLevel level, TavernPlaces.Tavern tavern, String id) {
        return today(level, tavern).visitors().stream().filter(visitor -> visitor.id().toString().equals(id)).findFirst();
    }

    /** How long a bard's song cheers: regeneration a short while, luck a good while. */
    private static final int CHEER_TICKS = 20 * 20;
    private static final int LUCK_TICKS = 20 * 60 * 5;
    /** Who hears a song: this close to the bard. */
    private static final double EARSHOT = 10;

    /**
     * The bard plays: a tune everyone near hears, and each player near who has not heard a song today
     * is cheered (a while of regeneration and of luck).
     */
    private Hiring.Verdict listen(ServerPlayer player, TavernPlaces.Tavern tavern, String id) {
        var level = player.level();
        var bard = visiting(level, tavern, id).filter(visitor -> visitor.kind() == Visitor.Kind.BARD);
        var body = folk.body(new TavernFolk.Who(tavern.id(), TavernFolk.Kind.VISITOR, id));
        if (bard.isEmpty() || body.isEmpty()) {
            return Hiring.Verdict.GONE;
        }
        var at = body.get();
        long day = today(level);
        level.playSound(null, at.blockPosition(), net.minecraft.sounds.SoundEvents.NOTE_BLOCK_HARP.value(),
                net.minecraft.sounds.SoundSource.NEUTRAL, 1.0f, 1.0f);
        level.playSound(null, at.blockPosition(), net.minecraft.sounds.SoundEvents.NOTE_BLOCK_FLUTE.value(),
                net.minecraft.sounds.SoundSource.NEUTRAL, 0.8f, 1.2f);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.NOTE, at.getX(), at.getY() + 2.2, at.getZ(), 6, 0.5, 0.3, 0.5, 1);
        for (var listener : level.getEntitiesOfClass(ServerPlayer.class, at.getBoundingBox().inflate(EARSHOT))) {
            if (songs.getOrDefault(listener.getUUID(), Long.MIN_VALUE) == day) {
                continue;
            }
            songs.put(listener.getUUID(), day);
            listener.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.REGENERATION, CHEER_TICKS));
            listener.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.LUCK, LUCK_TICKS));
            listener.displayClientMessage(Component.translatable("citymustgrow.tavern.song"), true);
        }
        return Hiring.Verdict.OK;
    }

    /** A bookseller's or a merchant's wares open to {@code player}. */
    private Hiring.Verdict trade(ServerPlayer player, TavernPlaces.Tavern tavern, String id) {
        var level = player.level();
        var visitor = visiting(level, tavern, id).filter(found -> found.kind() != Visitor.Kind.BARD);
        var body = folk.body(new TavernFolk.Who(tavern.id(), TavernFolk.Kind.VISITOR, id));
        if (visitor.isEmpty() || body.isEmpty()) {
            return Hiring.Verdict.GONE;
        }
        var stall = stalls.computeIfAbsent(tavern.id().value() + "/" + id, key -> new Stall(body.get(), VisitorFiles.wares(visitor.get().id())));
        return stall.open(player, today(level), Component.translatable(VisitorFiles.nameKey(visitor.get().id())))
                ? Hiring.Verdict.OK : Hiring.Verdict.GONE;
    }

    private Hiring.Verdict hire(ServerPlayer player, TavernPlaces.Tavern tavern, int index) {
        var level = player.level();
        var data = data(level);
        long today = today(level);
        long week = Week.of(today);
        var band = bands(level, tavern).stream().filter(found -> found.index() == index).findFirst();
        var terms = terms(player);
        var retinue = data.retinue(player.getUUID());
        int purse = Purse.count(player);
        boolean in = today(level, tavern).bands().contains(index);
        var verdict = band.map(found -> Hiring.band(new Hiring.BandAsk(in, found.count(),
                terms.cap() - retinue.size(), found.price(terms), purse))).orElse(Hiring.Verdict.GONE);
        if (verdict != Hiring.Verdict.OK || !Purse.take(player, band.get().price(terms))) {
            return verdict == Hiring.Verdict.OK ? Hiring.Verdict.PURSE : verdict;
        }
        data.hire(tavern.id(), week, index);
        data.put(player.getUUID(), retinue.hire(band.get().troop(), band.get().count(), band.get().wage(terms), today));
        // The man who spoke for the band leaves the taproom; the band follows its player.
        keepFolk(level, tavern);
        follow(player);
        return Hiring.Verdict.OK;
    }

    private Hiring.Verdict recruit(ServerPlayer player, TavernPlaces.Tavern tavern, String id) {
        var level = player.level();
        var data = data(level);
        var companion = companions.get(id);
        boolean here = companion.isPresent() && today(level, tavern).companions().contains(id);
        var retinue = data.retinue(player.getUUID());
        var verdict = companion.map(found -> Hiring.companion(ask(player, found, retinue, terms(player), Purse.count(player))))
                .orElse(Hiring.Verdict.GONE);
        // One already with someone is not seated anywhere: say why, rather than that they are gone.
        if (verdict == Hiring.Verdict.OK && !here) {
            return Hiring.Verdict.GONE;
        }
        if (verdict != Hiring.Verdict.OK || !Purse.take(player, companion.get().price())) {
            return verdict == Hiring.Verdict.OK ? Hiring.Verdict.PURSE : verdict;
        }
        data.put(player.getUUID(), retinue.recruit(companion.get(), today(level)));
        // They get up from their table (their body is theirs: the same one cannot be in two places).
        keepFolk(level, tavern);
        follow(player);
        return Hiring.Verdict.OK;
    }

    private static Optional<VillageId> parseVillage(String text) {
        try {
            return Optional.of(VillageId.parse(text));
        } catch (IllegalArgumentException unreadable) {
            return Optional.empty();
        }
    }

    // --- The retinue in the world ---

    /** Loader hook, every server tick: bodies follow, keepers keep, and pay day comes. */
    public void tick(MinecraftServer server) {
        ticks++;
        if (ticks % FOLLOW_EVERY == 0) {
            // A player who left takes their followers' bodies with them; they come back with the player.
            bodies.keepOnly(server.getPlayerList().getPlayers().stream().map(Entity::getUUID).collect(java.util.stream.Collectors.toSet()));
            server.getPlayerList().getPlayers().forEach(this::follow);
            server.getPlayerList().getPlayers().forEach(this::payday);
        }
        if (ticks % KEEP_EVERY == 0) {
            server.getAllLevels().forEach(this::keep);
        }
    }

    /** {@code player}'s followers walk after them; one killed is gone from the retinue. */
    public void follow(ServerPlayer player) {
        var data = data(player.level());
        var retinue = data.retinue(player.getUUID());
        if (retinue.members().isEmpty() || player.isSpectator()) {
            return;
        }
        // The caravan master's orders: the stashed have no body, those told to wait hold their ground.
        var bodied = new Retinue(retinue.members().stream().filter(member -> orders.bodied(player, member)).toList(),
                retinue.paidUntil(), retinue.nextNumber());
        var fallen = bodies.step(player, bodied, this::look, member -> !orders.walks(player, member));
        if (fallen.isEmpty()) {
            return;
        }
        var left = retinue;
        for (var member : fallen) {
            left = left.without(member.id());
            player.displayClientMessage(Component.translatable("citymustgrow.tavern.fallen", look(member)
                    .map(RetinueBodies.Look::name).orElse(Component.literal(member.id()))), false);
        }
        data.put(player.getUUID(), left);
    }

    /** Pays {@code player}'s retinue for the days owed from their purse; whoever is unpaid leaves. */
    public void payday(ServerPlayer player) {
        var level = player.level();
        var data = data(level);
        var retinue = data.retinue(player.getUUID());
        long today = today(level);
        if (!enabled.test(level) || Payroll.daysOwed(retinue, today) == 0) {
            return;
        }
        var settled = Payroll.settle(retinue, today, Purse.count(player), member -> orders.wage(player, member));
        Purse.take(player, (int) settled.paid());
        data.put(player.getUUID(), settled.retinue());
        if (settled.paid() > 0) {
            player.displayClientMessage(Component.translatable("citymustgrow.tavern.paid", settled.paid(), settled.retinue().size()),
                    true);
        }
        for (var member : settled.left()) {
            bodies.dismiss(player.getUUID(), member.id());
            player.displayClientMessage(Component.translatable("citymustgrow.tavern.unpaid", look(member)
                    .map(RetinueBodies.Look::name).orElse(Component.literal(member.id()))), false);
        }
    }

    /**
     * Who of the taverns' world shows on the kingdom's map (decision mapa-do-reino §7): each tavern
     * with companions sitting in it this week ({@code tavern}, the companions' names on its plate, the
     * village under them), and each player's retinue where its people are ({@code retinue}, the
     * player's name, how many).
     */
    public List<com.devscafe.citymustgrow.protocol.KingdomMap.Party> parties(ServerLevel level) {
        if (!enabled.test(level)) {
            return List.of();
        }
        var parties = new java.util.ArrayList<com.devscafe.citymustgrow.protocol.KingdomMap.Party>();
        var seated = seated(level);
        for (var tavern : TavernPlaces.of(level)) {
            var sitting = seated.getOrDefault(tavern.id(), List.of());
            if (!sitting.isEmpty()) {
                parties.add(new com.devscafe.citymustgrow.protocol.KingdomMap.Party(TAVERN_PARTY,
                        String.join(", ", sitting.stream().map(Companion::name).toList()), tavern.keeper().getX(),
                        tavern.keeper().getZ(), tavern.village().name()));
            }
        }
        var data = data(level);
        for (var player : level.players()) {
            var retinue = data.retinue(player.getUUID());
            var here = bodies.of(player.getUUID()).stream().filter(body -> body.level() == level).toList();
            if (retinue.members().isEmpty() || here.isEmpty()) {
                continue;
            }
            int x = (int) Math.floor(here.stream().mapToDouble(Entity::getX).average().orElse(player.getX()));
            int z = (int) Math.floor(here.stream().mapToDouble(Entity::getZ).average().orElse(player.getZ()));
            parties.add(new com.devscafe.citymustgrow.protocol.KingdomMap.Party(RETINUE_PARTY, player.getName().getString(), x, z,
                    Integer.toString(retinue.size())));
        }
        return parties;
    }

    /** The kinds of party the taverns put on the map. */
    public static final String TAVERN_PARTY = "tavern";
    public static final String RETINUE_PARTY = "retinue";

    /** How a follower's body is made: their troop's persona; a companion by name, with their own face. */
    Optional<RetinueBodies.Look> look(Retinue.Member member) {
        Optional<Persona> persona = personas.get(member.troop());
        if (member.kind() == Retinue.Kind.COMPANION) {
            var companion = companions.get(member.id());
            return persona.map(found -> new RetinueBodies.Look(found,
                    Component.literal(companion.map(Companion::name).orElse(member.id())), Optional.of(companionBody(member.id())),
                    companion.map(known -> known.woman() ? ActorView.Sex.WOMAN : ActorView.Sex.MAN)));
        }
        return persona.map(found -> new RetinueBodies.Look(found, Component.translatable("citymustgrow.tavern.mercenary",
                Component.translatable(found.nameKey())), Optional.empty(), Optional.empty()));
    }
}
