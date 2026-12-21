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
import com.devscafe.citymustgrow.core.tavern.Retinue;
import com.devscafe.citymustgrow.core.tavern.TavernRoster;
import com.devscafe.citymustgrow.core.tavern.Terms;
import com.devscafe.citymustgrow.core.tavern.Week;
import com.devscafe.citymustgrow.core.tavern.Whereabouts;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.protocol.ActorView;
import com.devscafe.citymustgrow.protocol.Face;
import com.devscafe.citymustgrow.protocol.MarketOffer;
import com.devscafe.citymustgrow.protocol.TavernAct;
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
 * Taverns and the people for hire in them (decision tavernas-e-mercenarios): the server side. A
 * village's tavern has its keeper behind the bar; using the keeper opens the tavern
 * ({@link TavernView}): this week's mercenary bands and the companions sitting there. A hire
 * ({@link TavernAct}) is checked again here, paid from the player's purse and joins the player's
 * retinue, whose bodies follow them ({@link RetinueBodies}). Every day the retinue is paid its
 * wages or those unpaid leave ({@link Payroll}). The rules are the core's ({@code core.tavern}); the
 * world's state is {@link TavernSavedData}. With the {@code taverns} system off no keeper stands,
 * nothing is for hire and no one is paid (those who follow still follow).
 */
public final class Taverns {

    public static final ResourceId KEEPER = ResourceId.parse("citymustgrow:tavern_keeper");
    /** A player this close to the keeper is at the bar. */
    public static final double AT_THE_BAR = 6;
    private static final long DAY = 24_000L;
    /** Bodies are seen to twice a second; keepers every five seconds. */
    private static final int FOLLOW_EVERY = 10;
    private static final int KEEP_EVERY = 100;
    /** A keeper this far from their place behind the bar walks back to it. */
    private static final double KEEPER_LEASH = 2;
    private static final double LOOK_FOR_KEEPER = 24;

    private final Personas personas;
    private final Companions companions;
    private final RetinueBodies bodies = new RetinueBodies();
    private volatile Predicate<ServerLevel> enabled = level -> true;
    private long ticks;

    public Taverns(Personas personas, Companions companions) {
        this.personas = personas;
        this.companions = companions;
    }

    /** Set once by the composition root: whether the system runs in a level (the {@code taverns} switch). */
    public void enabledBy(Predicate<ServerLevel> switchedOn) {
        enabled = switchedOn;
    }

    public Companions companions() {
        return companions;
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

    /** Loader hook: a use on a tavern's keeper opens the tavern. */
    public InteractionResult onEntityUse(Player player, InteractionHand hand, Entity target) {
        if (!(target instanceof Actor keeper) || keeper.persona().filter(KEEPER::equals).isEmpty()
                || !(player instanceof ServerPlayer drinker) || drinker.isSpectator() || hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        var view = keeper.village().flatMap(village -> view(drinker, village));
        if (view.isEmpty()) {
            drinker.displayClientMessage(Component.translatable("citymustgrow.tavern.closed"), true);
            return InteractionResult.SUCCESS;
        }
        ClientPayloads.send(drinker, view.get());
        return InteractionResult.SUCCESS;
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
        for (var tavern : TavernPlaces.of(level)) {
            var spot = tavern.keeper();
            if (!level.isPositionEntityTicking(spot)) {
                continue;
            }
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
        var bands = bands(level, tavern).stream().map(band -> {
            var verdict = Hiring.band(new Hiring.BandAsk(!data.hired(tavern.id(), week, band.index()), band.count(),
                    terms.cap() - retinue.size(), band.price(terms), purse));
            var who = UUID.nameUUIDFromBytes((tavern.id().value() + "/" + week + "/" + band.index()).getBytes(StandardCharsets.UTF_8));
            return new TavernView.Band(band.index(), band.troop().toString(), band.tier(), band.count(), band.price(terms),
                    band.wage(terms), new Face(band.troop().path(), who, ActorView.Sex.UNKNOWN), Gears.of(personas.get(band.troop())),
                    TavernView.Verdict.valueOf(verdict.name()));
        }).toList();
        var heroes = seated(level).getOrDefault(tavern.id(), List.of()).stream()
                .map(companion -> hero(player, companion, retinue, terms, purse)).toList();
        var keeper = tavern.keeper();
        return new TavernView(tavern.village().name(), tavern.id().value().toString(),
                new MarketOffer.Anchor(keeper.getX() + 0.5, keeper.getY(), keeper.getZ() + 0.5, AT_THE_BAR + 2), purse,
                terms.hireDiscount(), terms.wageDiscount(), retinue.size(), terms.cap(), retinue.dailyWages(),
                Week.DAYS - Math.floorMod(today(level), Week.DAYS), bands, heroes);
    }

    private TavernView.Hero hero(ServerPlayer player, Companion companion, Retinue retinue, Terms terms, int purse) {
        var verdict = Hiring.companion(ask(player, companion, retinue, terms, purse));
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

    /** Loader hook: the player hires a band or asks a companion at a tavern; the tavern is sent again as it now is. */
    public void onAct(ServerPlayer player, TavernAct act) {
        var verdict = act(player, act);
        player.displayClientMessage(Component.translatable("citymustgrow.tavern.verdict." + verdict.name().toLowerCase(java.util.Locale.ROOT)),
                true);
        parseVillage(act.tavern()).flatMap(village -> view(player, village)).ifPresent(view -> ClientPayloads.send(player, view));
    }

    /** What the player's act comes to: done ({@code OK}) or why not. */
    public Hiring.Verdict act(ServerPlayer player, TavernAct act) {
        var level = player.level();
        var tavern = parseVillage(act.tavern()).flatMap(village -> TavernPlaces.of(level, village))
                .filter(found -> enabled.test(level))
                .filter(found -> player.position().closerThan(found.keeper().getBottomCenter(), AT_THE_BAR));
        if (tavern.isEmpty()) {
            return Hiring.Verdict.GONE;
        }
        return switch (act.action()) {
            case HIRE -> hire(player, tavern.get(), act.band());
            case RECRUIT -> recruit(player, tavern.get(), act.companion());
        };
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
        var verdict = band.map(found -> Hiring.band(new Hiring.BandAsk(!data.hired(tavern.id(), week, index), found.count(),
                terms.cap() - retinue.size(), found.price(terms), purse))).orElse(Hiring.Verdict.GONE);
        if (verdict != Hiring.Verdict.OK || !Purse.take(player, band.get().price(terms))) {
            return verdict == Hiring.Verdict.OK ? Hiring.Verdict.PURSE : verdict;
        }
        data.hire(tavern.id(), week, index);
        data.put(player.getUUID(), retinue.hire(band.get().troop(), band.get().count(), band.get().wage(terms), today));
        follow(player);
        return Hiring.Verdict.OK;
    }

    private Hiring.Verdict recruit(ServerPlayer player, TavernPlaces.Tavern tavern, String id) {
        var level = player.level();
        var data = data(level);
        var companion = companions.get(id);
        boolean here = companion.isPresent() && seated(level).getOrDefault(tavern.id(), List.of()).contains(companion.get());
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
        var fallen = bodies.step(player, retinue, this::look);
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
        var settled = Payroll.settle(retinue, today, Purse.count(player));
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
