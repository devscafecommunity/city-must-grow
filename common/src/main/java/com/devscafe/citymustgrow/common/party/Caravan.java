package com.devscafe.citymustgrow.common.party;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Foes;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.common.bandit.Bandits;
import com.devscafe.citymustgrow.common.connection.ClientPayloads;
import com.devscafe.citymustgrow.common.defense.DefenseSavedData;
import com.devscafe.citymustgrow.common.server.ServerRuntime;
import com.devscafe.citymustgrow.common.sheet.Sheets;
import com.devscafe.citymustgrow.common.tavern.Companions;
import com.devscafe.citymustgrow.common.tavern.Purse;
import com.devscafe.citymustgrow.common.tavern.RetinueBodies;
import com.devscafe.citymustgrow.common.tavern.RetinueOrders;
import com.devscafe.citymustgrow.common.tavern.Taverns;
import com.devscafe.citymustgrow.core.bandit.BanditKind;
import com.devscafe.citymustgrow.core.defense.troop.Experience;
import com.devscafe.citymustgrow.core.party.Captivity;
import com.devscafe.citymustgrow.core.party.Donation;
import com.devscafe.citymustgrow.core.party.Growth;
import com.devscafe.citymustgrow.core.party.Party;
import com.devscafe.citymustgrow.core.party.Promotion;
import com.devscafe.citymustgrow.core.party.Stance;
import com.devscafe.citymustgrow.core.progression.Sheet;
import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.tavern.Retinue;
import com.devscafe.citymustgrow.core.tavern.Terms;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.protocol.CompanionGearMenu;
import com.devscafe.citymustgrow.protocol.PartyAct;
import com.devscafe.citymustgrow.protocol.PartyView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The caravan master (decision mestre-da-caravana): the player's party managed from one item. Each
 * member of the retinue may be told to follow, to hold their ground or to be stashed in the caravan
 * (out of the world, at half wage: the taverns read these {@link RetinueOrders}); dismissed; a
 * companion's gear swapped with the player's inventory ({@link CompanionGearMenu}) and their points
 * spent; a mercenary promoted along their troop's tree for emeralds. Beaten bandits give in to a
 * player who carries it, and are kept as prisoners: released, won over or ransomed. Every act is
 * checked again here and answered with the party as it now is ({@link PartyView}). The rules are the
 * core's ({@code core.party}).
 */
public final class Caravan implements RetinueOrders {

    /** Ticks between two looks at the parties (gear, growth, days served, who left). */
    static final int EVERY = 10;
    /** A player's kill teaches the members with a body this close to them, half of it. */
    static final double SHARE_REACH = 24;
    /** A beaten bandit gives in to a captor this close. */
    static final double NEAR = 24;
    /** A ransom is paid by someone this close: a tavern keeper, a captain of the guard. */
    static final double RANSOM_REACH = 8;
    /** A soldier of this tier or more is a captain of the guard who pays ransoms. */
    static final int CAPTAIN_TIER = 4;

    /** What an act did, for the action bar: a key under {@code citymustgrow.party.said.} and its arguments. */
    private record Said(String key, Object... args) {

        Component line() {
            return Component.translatable("citymustgrow.party.said." + key, args);
        }
    }

    /** What an act sees: the player, their retinue and party as they stand, and the day. */
    private record Context(ServerPlayer player, ServerLevel level, PartySavedData data, Retinue retinue, Party party, long today) {

        Optional<Retinue.Member> member(String id) {
            return retinue.member(id);
        }
    }

    @FunctionalInterface
    private interface Act {
        Said on(Context context, PartyAct act);
    }

    private final Taverns taverns;
    private final Personas personas;
    private final Companions companions;
    private final Predicate<Entity> broken;
    private final Supplier<Optional<ServerRuntime>> runtime;
    private final Map<PartyAct.Action, Act> acts = new EnumMap<>(PartyAct.Action.class);
    private long ticks;

    /**
     * @param broken whether a bandit's band has broken and runs (they give in more readily)
     */
    public Caravan(Taverns taverns, Personas personas, Companions companions, Predicate<Entity> broken,
                   Supplier<Optional<ServerRuntime>> runtime) {
        this.taverns = taverns;
        this.personas = personas;
        this.companions = companions;
        this.broken = broken;
        this.runtime = runtime;
        acts.put(PartyAct.Action.OPEN, (context, act) -> null);
        acts.put(PartyAct.Action.FOLLOW, (context, act) -> order(context, act.target(), Stance.FOLLOW));
        acts.put(PartyAct.Action.WAIT, (context, act) -> order(context, act.target(), Stance.WAIT));
        acts.put(PartyAct.Action.STASH, (context, act) -> order(context, act.target(), Stance.STASHED));
        acts.put(PartyAct.Action.DISMISS, this::dismiss);
        acts.put(PartyAct.Action.GEAR, this::gear);
        acts.put(PartyAct.Action.SPEND, this::spend);
        acts.put(PartyAct.Action.PROMOTE, this::promote);
        acts.put(PartyAct.Action.RELEASE, this::release);
        acts.put(PartyAct.Action.RECRUIT, this::recruit);
        acts.put(PartyAct.Action.RANSOM, this::ransom);
        acts.put(PartyAct.Action.DONATE, this::donate);
        taverns.ordersBy(this);
    }

    /** The world's parties. */
    public static PartySavedData data(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(PartySavedData.TYPE);
    }

    private static Sheet sheet(ServerPlayer player) {
        var level = player.level();
        return Sheets.on(level) ? Sheets.of(level, player.getUUID()) : Sheet.NEW;
    }

    // --- What the taverns read ---

    private Stance stance(ServerPlayer player, Retinue.Member member) {
        return data(player.level()).party(player.getUUID()).stance(member.id());
    }

    @Override
    public boolean bodied(ServerPlayer player, Retinue.Member member) {
        return stance(player, member).bodied();
    }

    @Override
    public boolean walks(ServerPlayer player, Retinue.Member member) {
        // Followers keep their order here; a formation places those who follow (decision formacoes, RetinueBodies.Steering).
        return stance(player, member).walks();
    }

    @Override
    public int wage(ServerPlayer player, Retinue.Member member) {
        return stance(player, member).wage(member.wage());
    }

    // --- In the world ---

    /** Loader hook, every server tick: every few, each party is looked at. */
    public void tick(MinecraftServer server) {
        if (++ticks % EVERY == 0) {
            server.getPlayerList().getPlayers().forEach(this::keep);
        }
    }

    /**
     * Sees to {@code player}'s party: the gear of those who left goes back to the player, the party
     * forgets them, the days served are counted, and each companion's body wears its gear and growth.
     */
    public void keep(ServerPlayer player) {
        var level = player.level();
        if (!taverns.on(level)) {
            return;
        }
        var data = data(level);
        var uuid = player.getUUID();
        var retinue = Taverns.data(level).retinue(uuid);
        for (var gone : new ArrayList<>(data.geared(uuid))) {
            if (retinue.member(gone).isEmpty()) {
                CompanionGear.giveBack(player, data.gear(uuid, gone));
                data.gear(uuid, gone, List.of());
                player.displayClientMessage(Component.translatable("citymustgrow.party.gear_back"), true);
            }
        }
        var party = data.party(uuid).keepOnly(retinue.members().stream().map(Retinue.Member::id).toList())
                .serve(retinue, Taverns.today(level));
        data.put(uuid, party);
        for (var member : retinue.members()) {
            if (member.kind() != Retinue.Kind.COMPANION) {
                continue;
            }
            var progress = party.progress(member.id());
            taverns.bodies().body(uuid, member.id()).ifPresent(body -> {
                CompanionGear.dress(body, data.gear(uuid, member.id()), personas.get(member.troop()));
                CompanionGear.strengthen(body, progress.level(), progress.learned(Skill.COMBAT));
            });
        }
    }

    /**
     * Loader hook, a living entity was hurt: a bandit beaten to a third of their health by a player
     * carrying the caravan master (or by their retinue) may give in and be taken prisoner, once drawn.
     */
    public void hurt(LivingEntity victim, DamageSource source) {
        if (!(victim instanceof Actor bandit) || !Bandits.bandit(victim) || !victim.isAlive()
                || !Captivity.beaten(victim.getHealth(), victim.getMaxHealth()) || !(victim.level() instanceof ServerLevel level)) {
            return;
        }
        var kind = kind(bandit).filter(found -> found != BanditKind.CHIEF);
        var captor = captor(source.getEntity(), level)
                .filter(player -> player.distanceTo(victim) <= NEAR && CaravanMasterItem.carried(player) && taverns.on(level));
        if (kind.isEmpty() || captor.isEmpty()) {
            return;
        }
        var player = captor.get();
        var data = data(level);
        var party = data.party(player.getUUID());
        int leadership = sheet(player).level(Skill.LEADERSHIP);
        if (party.prisoners().size() >= Captivity.cap(leadership)) {
            return;
        }
        int chance = Captivity.surrenderChance(leadership, broken.test(victim));
        if (!Captivity.surrenders(level.getServer().overworld().getSeed(), who(victim), chance)) {
            return;
        }
        var taken = party.capture(kind.get().persona(), kind.get().tier(), Taverns.today(level));
        data.put(player.getUUID(), taken);
        player.displayClientMessage(Component.translatable("citymustgrow.party.captured", victim.getName(),
                taken.prisoners().size(), Captivity.cap(leadership)), false);
        victim.discard();
    }

    /** Who a bandit is, for the draw of whether they give in: their body's id, folded. */
    public static long who(Entity bandit) {
        return bandit.getUUID().getMostSignificantBits() ^ bandit.getUUID().getLeastSignificantBits();
    }

    /** Whether the bandit {@code bandit} would give in to {@code player} if beaten now (GameTests). */
    public boolean wouldGiveIn(ServerPlayer player, Entity bandit) {
        int chance = Captivity.surrenderChance(sheet(player).level(Skill.LEADERSHIP), broken.test(bandit));
        return Captivity.surrenders(player.level().getServer().overworld().getSeed(), who(bandit), chance);
    }

    private static Optional<BanditKind> kind(Actor bandit) {
        return bandit.persona().flatMap(persona -> Arrays.stream(BanditKind.values()).filter(kind -> kind.persona().equals(persona))
                .findFirst());
    }

    /** The player a blow is from: themselves, or the one a follower who struck it follows. */
    private static Optional<ServerPlayer> captor(Entity attacker, ServerLevel level) {
        if (attacker instanceof ServerPlayer player) {
            return Optional.of(player);
        }
        if (attacker instanceof Actor body && RetinueBodies.follower(body)) {
            return body.leader().map(level.getServer().getPlayerList()::getPlayer);
        }
        return Optional.empty();
    }

    /**
     * Loader hook, a living entity died: a foe killed by one of a retinue teaches them; one killed
     * by the player teaches every member with a body near them half as much.
     */
    public void died(LivingEntity victim, DamageSource source) {
        if (!(victim instanceof Enemy || Foes.outlaw(victim)) || !(victim.level() instanceof ServerLevel level)) {
            return;
        }
        long xp = Experience.forKill(victim.getMaxHealth());
        var killer = source.getEntity();
        if (killer instanceof Actor body && RetinueBodies.follower(body)) {
            body.leader().map(level.getServer().getPlayerList()::getPlayer).ifPresent(player -> taverns.bodies()
                    .member(player.getUUID(), body).ifPresent(member -> teach(player, List.of(member), xp)));
        } else if (killer instanceof ServerPlayer player) {
            var near = taverns.bodies().of(player.getUUID()).stream().filter(body -> body.distanceTo(player) <= SHARE_REACH)
                    .flatMap(body -> taverns.bodies().member(player.getUUID(), body).stream()).toList();
            teach(player, near, xp / 2);
        }
    }

    private static void teach(ServerPlayer player, List<String> members, long xp) {
        var data = data(player.level());
        var party = data.party(player.getUUID());
        for (var member : members) {
            party = party.gain(member, xp);
        }
        data.put(player.getUUID(), party);
    }

    // --- The acts ---

    /** Loader hook: the player opened the caravan master or did something on it; the party is sent back, unless a menu opened. */
    public void onAct(ServerPlayer player, PartyAct act) {
        var said = act(player, act);
        said.ifPresent(line -> player.displayClientMessage(line, true));
        if (act.action() != PartyAct.Action.GEAR || !(player.containerMenu instanceof CompanionGearMenu)) {
            ClientPayloads.send(player, view(player));
        }
    }

    /** Does {@code act} for {@code player}; what it did, for the action bar (nothing for opening). */
    public Optional<Component> act(ServerPlayer player, PartyAct act) {
        var level = player.level();
        if (!taverns.on(level)) {
            return Optional.of(new Said("off").line());
        }
        var data = data(level);
        var context = new Context(player, level, data, Taverns.data(level).retinue(player.getUUID()), data.party(player.getUUID()),
                Taverns.today(level));
        return Optional.ofNullable(acts.get(act.action()).on(context, act)).map(Said::line);
    }

    private Said order(Context context, String id, Stance stance) {
        var member = context.member(id);
        if (member.isEmpty()) {
            return new Said("unknown");
        }
        var was = context.party().stance(id);
        context.data().put(context.player().getUUID(), context.party().order(id, stance));
        if (!stance.bodied()) {
            taverns.bodies().dismiss(context.player().getUUID(), id);
        }
        taverns.follow(context.player());
        var key = was == Stance.STASHED && stance.bodied() ? "recalled" : stance.name().toLowerCase(java.util.Locale.ROOT);
        return new Said(key, name(member.get()));
    }

    private Said dismiss(Context context, PartyAct act) {
        var member = context.member(act.target());
        if (member.isEmpty()) {
            return new Said("unknown");
        }
        var uuid = context.player().getUUID();
        Taverns.data(context.level()).put(uuid, context.retinue().without(act.target()));
        taverns.bodies().dismiss(uuid, act.target());
        keep(context.player());
        return new Said("dismissed", name(member.get()));
    }

    private Said gear(Context context, PartyAct act) {
        var member = context.member(act.target()).filter(found -> found.kind() == Retinue.Kind.COMPANION);
        if (member.isEmpty()) {
            return new Said("unknown");
        }
        var uuid = context.player().getUUID();
        var id = act.target();
        var which = new SimpleContainerData(CompanionGearMenu.DATA);
        which.set(CompanionGearMenu.MEMBER, context.retinue().members().indexOf(member.get()));
        var store = CompanionGear.container(context.data(), uuid, id);
        context.player().openMenu(new SimpleMenuProvider((containerId, inventory, who) -> new CompanionGearMenu(containerId, inventory,
                store, which, opener -> opener.isAlive() && Taverns.data(context.level()).retinue(uuid).member(id).isPresent()),
                Component.translatable("citymustgrow.party.gear.title", name(member.get()))));
        return null;
    }

    private Said spend(Context context, PartyAct act) {
        var member = context.member(act.target()).filter(found -> found.kind() == Retinue.Kind.COMPANION);
        var companion = member.flatMap(found -> companions.get(found.id()));
        var skill = Arrays.stream(Skill.values()).filter(found -> found.key().equals(act.arg())).findFirst();
        if (companion.isEmpty() || skill.isEmpty()) {
            return new Said("unknown");
        }
        var spent = Growth.spend(context.party().progress(act.target()), companion.get(), skill.get());
        if (spent.isEmpty()) {
            return new Said("no_points");
        }
        context.data().put(context.player().getUUID(), context.party().withProgress(act.target(), spent.get()));
        return new Said("spent", name(member.get()), Component.translatable("citymustgrow.sheet.skill." + skill.get().key()));
    }

    private Said promote(Context context, PartyAct act) {
        var member = context.member(act.target()).filter(found -> found.kind() == Retinue.Kind.MERCENARY);
        var tree = personas.tree();
        var from = member.flatMap(found -> tree.troop(found.troop()));
        if (member.isEmpty() || from.isEmpty()) {
            return new Said("unknown");
        }
        var offer = Promotion.offers(tree, member.get().troop(), context.party().progress(act.target()).xp(),
                Taverns.terms(context.player())).stream().filter(found -> found.to().id().toString().equals(act.arg())).findFirst();
        if (offer.isEmpty()) {
            return new Said("unknown");
        }
        if (!offer.get().ready()) {
            return new Said("not_ready");
        }
        if (!Purse.take(context.player(), offer.get().price())) {
            return new Said("purse", offer.get().price());
        }
        var uuid = context.player().getUUID();
        var promoted = Promotion.promote(context.retinue(), context.party(), act.target(), offer.get(), from.get());
        Taverns.data(context.level()).put(uuid, promoted.retinue());
        context.data().put(uuid, promoted.party());
        // A new kit: the body is given again, of the new troop.
        taverns.bodies().dismiss(uuid, act.target());
        taverns.follow(context.player());
        return new Said("promoted", troopName(offer.get().to().id()));
    }

    private Said release(Context context, PartyAct act) {
        var prisoner = context.party().prisoner(act.target());
        if (prisoner.isEmpty()) {
            return new Said("unknown");
        }
        context.data().put(context.player().getUUID(), context.party().release(act.target()));
        return new Said("released", troopName(prisoner.get().persona()));
    }

    private Said recruit(Context context, PartyAct act) {
        var prisoner = context.party().prisoner(act.target());
        if (prisoner.isEmpty()) {
            return new Said("unknown");
        }
        if (!prisoner.get().mayBeAsked(context.today())) {
            return new Said("asked");
        }
        var terms = Taverns.terms(context.player());
        if (context.retinue().size() >= terms.cap()) {
            return new Said("full");
        }
        var uuid = context.player().getUUID();
        int chance = Captivity.recruitChance(sheet(context.player()).level(Skill.LEADERSHIP), prisoner.get().daysHeld(context.today()));
        if (!Captivity.recruits(context.level().getServer().overworld().getSeed(), act.target(), context.today(), chance)) {
            context.data().put(uuid, context.party().tried(act.target(), context.today()));
            return new Said("refused", troopName(prisoner.get().persona()));
        }
        var joined = context.retinue().hire(prisoner.get().persona(), 1, terms.wage(Terms.baseWage(prisoner.get().tier())),
                context.today());
        Taverns.data(context.level()).put(uuid, joined);
        context.data().put(uuid, context.party().release(act.target()));
        taverns.follow(context.player());
        return new Said("joined", troopName(prisoner.get().persona()));
    }

    private Said ransom(Context context, PartyAct act) {
        var prisoner = context.party().prisoner(act.target());
        if (prisoner.isEmpty()) {
            return new Said("unknown");
        }
        if (!ransomHere(context.player())) {
            return new Said("no_buyer");
        }
        int price = Captivity.ransom(prisoner.get().tier(), sheet(context.player()).level(Skill.TRADE));
        context.data().put(context.player().getUUID(), context.party().release(act.target()));
        CompanionGear.giveBack(context.player(), List.of(new ItemStack(Items.EMERALD, price)));
        return new Said("ransomed", troopName(prisoner.get().persona()), price);
    }

    /**
     * {@code member} is handed over to the garrison of the village whose land {@code player} stands
     * on, free (decision guarnicao-doacao-de-tropas: a contrast to a village hiring a new guard of its
     * own for emeralds). They leave the retinue and the party, stop following and start obeying the
     * village's guard orders (patrol, posts), kept in {@link DefenseSavedData}'s roster like any guard
     * the village hired. Only one with a body here (not stashed) may be donated.
     */
    private Said donate(Context context, PartyAct act) {
        var member = context.member(act.target());
        if (member.isEmpty() || !Donation.eligible(context.party().stance(act.target()))) {
            return new Said("unknown");
        }
        var village = villageAt(context.player());
        if (village.isEmpty()) {
            return new Said("not_here");
        }
        var uuid = context.player().getUUID();
        var handedOver = taverns.bodies().handOver(uuid, act.target());
        if (handedOver.isEmpty()) {
            return new Said("unknown");
        }
        Taverns.data(context.level()).put(uuid, context.retinue().without(act.target()));
        var actor = handedOver.get();
        actor.removeTag(RetinueBodies.TAG);
        actor.clearLeader();
        personas.get(member.get().troop())
                .ifPresent(persona -> actor.serve(village.get().id(), village.get().name(), persona));
        context.level().getServer().overworld().getDataStorage().computeIfAbsent(DefenseSavedData.TYPE)
                .hire(village.get().id(), actor.getUUID(), context.level().getGameTime());
        keep(context.player());
        return new Said("donated", name(member.get()), Component.literal(village.get().name()));
    }

    /** The village whose land {@code player} stands on, if any (the only place a follower may be donated to it). */
    private Optional<Village> villageAt(ServerPlayer player) {
        return runtime.get().flatMap(server -> server.dimension(player.level().dimension()))
                .flatMap(dimension -> dimension.villageAt(player.blockPosition()));
    }

    /** Whether someone who pays ransoms stands by {@code player}: a tavern keeper, or a captain of the guard (a soldier of tier 4+). */
    public boolean ransomHere(ServerPlayer player) {
        var tree = personas.tree();
        return !player.level().getEntitiesOfClass(Actor.class, player.getBoundingBox().inflate(RANSOM_REACH), actor -> actor.isAlive()
                && !RetinueBodies.follower(actor) && !Foes.outlaw(actor) && actor.persona().filter(persona -> persona.equals(Taverns.KEEPER)
                        || tree.troop(persona).filter(troop -> troop.tier() >= CAPTAIN_TIER).isPresent()).isPresent()).isEmpty();
    }

    private Component name(Retinue.Member member) {
        if (member.kind() == Retinue.Kind.COMPANION) {
            return Component.literal(companions.get(member.id()).map(com.devscafe.citymustgrow.core.tavern.Companion::name)
                    .orElse(member.id()));
        }
        return Component.translatable("citymustgrow.tavern.mercenary", troopName(member.troop()));
    }

    private Component troopName(ResourceId persona) {
        return personas.get(persona).<Component>map(found -> Component.translatable(found.nameKey()))
                .orElse(Component.literal(persona.path()));
    }

    // --- The view ---

    /** {@code player}'s party as the caravan master shows it. */
    public PartyView view(ServerPlayer player) {
        var donateVillage = villageAt(player).map(Village::name).orElse("");
        return PartyViews.of(player, this, personas, companions, taverns, donateVillage);
    }

    PartySavedData dataOf(ServerPlayer player) {
        return data(player.level());
    }
}
