package com.devscafe.citymustgrow.common.request;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.connection.ClientPayloads;
import com.devscafe.citymustgrow.common.trade.Goods;
import com.devscafe.citymustgrow.common.trade.MarketPrices;
import com.devscafe.citymustgrow.common.trade.PlayerPurse;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.request.Quality;
import com.devscafe.citymustgrow.core.request.Request;
import com.devscafe.citymustgrow.core.request.RequestBook;
import com.devscafe.citymustgrow.core.request.RequestDesk;
import com.devscafe.citymustgrow.core.request.RequestOption;
import com.devscafe.citymustgrow.core.request.RequestRules;
import com.devscafe.citymustgrow.core.trade.OrderLimiter;
import com.devscafe.citymustgrow.core.trade.TradeGood;
import com.devscafe.citymustgrow.core.trade.TraderId;
import com.devscafe.citymustgrow.protocol.MarketOffer;
import com.devscafe.citymustgrow.protocol.RequestAction;
import com.devscafe.citymustgrow.protocol.RequestState;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import com.devscafe.citymustgrow.common.actor.Townsfolk;
import com.devscafe.citymustgrow.common.actor.Actor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.AABB;

/**
 * Requests to villagers (R1.35-R1.38), shown on the client's requests screen. A player opens a
 * villager's requests from its card (a use on the villager, {@code VillagerCards}), or by sneaking
 * and using a plain book on an adult villager whose profession makes things on request; operators
 * can open the nearest villager's by command. On the screen the player asks the villager to make
 * an enchanted item from real materials for a fee, and collects it when it is ready.
 *
 * <p>The server decides everything and trusts nothing the client says: what a villager makes and
 * at which level, the grade, the rare enchantment, the materials, the fee (derived from vanilla
 * prices by {@link RequestDesk}), the queue and the weekly caps. Materials and fee are consumed
 * (a sink) in the same tick the request is placed; the item itself is only rolled, from a recorded
 * seed, when it is collected, within the vanilla ranges of the villager's level.
 */
public final class Requests {

    /** The screen closes when the player walks this far from the villager. */
    public static final double REACH = 8;

    private final Map<ServerPlayer, Session> open = new WeakHashMap<>();
    private final RequestTable table;
    private final MarketPrices prices;
    private OrderLimiter limiter = new OrderLimiter(OrderLimiter.DEFAULT);

    private record Session(Actor villager) {
    }

    public Requests(RequestTable table, MarketPrices prices) {
        this.table = table;
        this.prices = prices;
    }

    /** Loader hook: {@code PASS} unless this use opened a requests screen (then the market and vanilla must not act). */
    public InteractionResult onEntityUse(Player player, InteractionHand hand, Entity target) {
        if (!(player instanceof ServerPlayer requester) || !(target instanceof Actor villager) || !villager.townsfolk()
                || hand != InteractionHand.MAIN_HAND || !requester.isShiftKeyDown() || requester.isSpectator()
                || villager.child() || !requester.getMainHandItem().is(Items.BOOK)
                || table.rules().options(profession(villager)).isEmpty()) {
            return InteractionResult.PASS;
        }
        open(requester, villager);
        return InteractionResult.SUCCESS;
    }

    /** Opens the requests of the nearest villager (adult, with a profession that makes things) within {@code range} blocks. */
    public boolean openNearest(ServerPlayer player, double range) {
        var box = new AABB(player.blockPosition()).inflate(range);
        return Townsfolk.around(player.level(), box, villager -> !villager.child()
                        && !table.rules().options(profession(villager)).isEmpty()).stream()
                .min((a, b) -> Double.compare(a.distanceToSqr(player), b.distanceToSqr(player)))
                .map(villager -> {
                    open(player, villager);
                    return true;
                })
                .orElse(false);
    }

    /**
     * Loader hook: the player acts on the requests screen they have open. Returns what was sent back
     * ({@link RequestState#CLOSED} when there is no screen to act on), for tests.
     */
    public RequestState onAction(ServerPlayer player, RequestAction action) {
        var session = open.get(player);
        if (session == null || !reaches(player, session.villager())) {
            onClose(player);
            ClientPayloads.send(player, RequestState.CLOSED);
            return RequestState.CLOSED;
        }
        var notice = limiter.allow(new TraderId(player.getUUID()), player.level().getGameTime())
                ? act(player, session.villager(), action)
                : refusal("rate_limited", "");
        var answer = state(player, session.villager(), notice);
        ClientPayloads.send(player, answer);
        return answer;
    }

    /** Loader hook: the player closed the screen. */
    public void onClose(ServerPlayer player) {
        open.remove(player);
        limiter.forget(new TraderId(player.getUUID()));
    }

    /** What the player's open screen shows right now, if they have one open (tests and commands). */
    public Optional<RequestState> showing(ServerPlayer player) {
        return Optional.ofNullable(open.get(player))
                .filter(session -> reaches(player, session.villager()))
                .map(session -> state(player, session.villager(), RequestState.Notice.NONE));
    }

    /** Replaces the click-rate limit on actions (tests drive far more of them than a player would). */
    public void limitActions(OrderLimiter.Rate rate) {
        limiter = new OrderLimiter(rate);
    }

    public RequestRules rules() {
        return table.rules();
    }

    /** The queues and weekly counts, saved with the villager's level. */
    public static RequestSavedData data(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(RequestSavedData.TYPE);
    }

    /** Whether the villager makes things on request: an adult of a profession that has options. */
    public boolean makes(Actor villager) {
        return !villager.child() && !table.rules().options(profession(villager)).isEmpty();
    }

    /** Opens the villager's requests for the player (asked from its card), if it makes things and is within reach. */
    public boolean openFor(ServerPlayer player, Actor villager) {
        if (player.isSpectator() || !makes(villager) || !reaches(player, villager)) {
            return false;
        }
        open(player, villager);
        return true;
    }

    private void open(ServerPlayer player, Actor villager) {
        open.put(player, new Session(villager));
        ClientPayloads.send(player, state(player, villager, RequestState.Notice.NONE));
    }

    private static boolean reaches(ServerPlayer player, Actor villager) {
        return player.isAlive() && villager.isAlive() && !villager.isRemoved() && villager.level() == player.level()
                && villager.distanceToSqr(player) <= REACH * REACH;
    }

    private static ResourceId profession(Actor villager) {
        return villager.getVillagerData().profession().unwrapKey()
                .map(key -> ResourceId.of(key.identifier().getNamespace(), key.identifier().getPath()))
                .orElse(ResourceId.parse("citymustgrow:none"));
    }

    private static int level(Actor villager) {
        return villager.getVillagerData().level();
    }

    private RequestState.Notice act(ServerPlayer player, Actor villager, RequestAction action) {
        return switch (action.kind()) {
            case PLACE -> place(player, villager, action);
            case COLLECT -> collect(player, villager, action.id());
        };
    }

    private RequestState.Notice place(ServerPlayer player, Actor villager, RequestAction action) {
        var rules = table.rules();
        ResourceId item;
        Optional<ResourceId> rare;
        try {
            item = ResourceId.parse(action.item());
            rare = action.rare().isEmpty() ? Optional.empty() : Optional.of(ResourceId.parse(action.rare()));
        } catch (IllegalArgumentException malformed) {
            return refusal("not_offered", "");
        }
        var result = RequestDesk.quote(rules, profession(villager), level(villager), item, action.grade(), rare, this::milli);
        if (result.quote().isEmpty()) {
            return refusal(result.refusal().orElseThrow().name().toLowerCase(Locale.ROOT), action.item());
        }
        var quote = result.quote().get();
        var level = player.level();
        var made = Goods.item(item);
        var materials = new ArrayList<Map.Entry<net.minecraft.world.item.Item, Integer>>();
        for (var material : quote.option().materials().entrySet()) {
            var unit = Goods.item(material.getKey());
            if (unit.isEmpty()) {
                return refusal("not_offered", action.item());
            }
            materials.add(Map.entry(unit.get(), material.getValue()));
        }
        var enchantment = rare.map(id -> enchantment(level, id));
        if (made.isEmpty() || enchantment.isPresent() && enchantment.get().isEmpty()) {
            return refusal(made.isEmpty() ? "not_offered" : "rare_unknown", action.item());
        }
        if (enchantment.isPresent() && !enchantment.get().get().value().definition().supportedItems().contains(BuiltInRegistries.ITEM.wrapAsHolder(made.get()))) {
            return refusal("rare_unsupported", action.item());
        }
        var data = data(level);
        var book = data.book();
        long now = level.getGameTime();
        var status = book.check(villager.getUUID(), player.getUUID(), now, rules.limits());
        if (status != RequestBook.Status.OK) {
            return refusal(status.name().toLowerCase(Locale.ROOT), action.item());
        }
        var purse = new PlayerPurse(player);
        for (var material : materials) {
            if (purse.count(material.getKey()) < material.getValue()) {
                return refusal("missing_materials", action.item());
            }
        }
        if (purse.count(Items.EMERALD) < quote.fee()) {
            return refusal("cannot_afford", action.item());
        }
        long seed = SimRandom.seeded(level.getSeed()).fork(villager.getUUID().getMostSignificantBits())
                .fork(villager.getUUID().getLeastSignificantBits()).fork(book.nextId()).nextLong();
        int levels = Quality.roll(SimRandom.seeded(seed).fork(1), quote.window(), action.grade());
        int rareLevel = quote.rare().map(entry -> enchantment.get().get().value().getMaxLevel() < entry.level()
                ? enchantment.get().get().value().getMaxLevel() : entry.level()).orElse(0);
        book.place(villager.getUUID(), player.getUUID(), item, action.grade(), levels, seed, rare, rareLevel, now,
                rules.workTicks(), rules.limits());
        data.setDirty();
        materials.forEach(material -> purse.take(material.getKey(), material.getValue()));
        purse.take(Items.EMERALD, quote.fee());
        return new RequestState.Notice("citymustgrow.requests.placed", action.item(), quote.fee());
    }

    private RequestState.Notice collect(ServerPlayer player, Actor villager, long id) {
        var level = player.level();
        var data = data(level);
        long now = level.getGameTime();
        var request = data.book().find(id).filter(found -> found.villager().equals(villager.getUUID())
                && found.player().equals(player.getUUID()));
        if (request.isEmpty()) {
            return refusal("not_yours", "");
        }
        if (!request.get().ready(now)) {
            return refusal("not_ready", request.get().item().toString());
        }
        var stack = deliver(level, request.get());
        if (stack.isEmpty()) {
            return refusal("unavailable", request.get().item().toString());
        }
        data.book().collect(id, villager.getUUID(), player.getUUID(), now);
        data.setDirty();
        player.getInventory().placeItemBackInInventory(stack);
        return new RequestState.Notice("citymustgrow.requests.collected", request.get().item().toString(),
                request.get().levels());
    }

    /**
     * The item a request comes out as: enchanted like a vanilla villager's trade
     * ({@code enchant_with_levels} from the tag of enchantments villagers give), with the levels the
     * request rolled and recorded, plus the rare enchantment if one was asked for. Empty if the item
     * no longer exists (a data pack changed).
     */
    public static ItemStack deliver(ServerLevel level, Request request) {
        var item = Goods.item(request.item());
        if (item.isEmpty()) {
            return ItemStack.EMPTY;
        }
        var registry = level.registryAccess();
        var traded = registry.lookupOrThrow(Registries.ENCHANTMENT).get(EnchantmentTags.ON_TRADED_EQUIPMENT);
        var stack = EnchantmentHelper.enchantItem(RandomSource.create(request.seed()), new ItemStack(item.get()),
                request.levels(), registry, traded);
        request.rare().flatMap(id -> enchantment(level, id)).ifPresent(holder ->
                stack.enchant(holder, Math.min(Math.max(1, request.rareLevel()), holder.value().getMaxLevel())));
        return stack;
    }

    private static Optional<Holder.Reference<Enchantment>> enchantment(ServerLevel level, ResourceId id) {
        var key = Identifier.tryBuild(id.namespace(), id.path());
        return key == null ? Optional.empty()
                : level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(ResourceKey.create(Registries.ENCHANTMENT, key));
    }

    /** A unit's market worth in thousandths of an emerald (0 when the market does not price it). */
    private long milli(ResourceId material) {
        return prices.market().prices().find(material).map(TradeGood::basePrice).map(price -> Math.round(price * 1000)).orElse(0L);
    }

    private RequestState state(ServerPlayer player, Actor villager, RequestState.Notice notice) {
        var rules = table.rules();
        var level = player.level();
        long now = level.getGameTime();
        int villagerLevel = level(villager);
        var purse = new PlayerPurse(player);
        var options = new ArrayList<RequestState.Option>();
        for (var option : rules.options(profession(villager))) {
            offered(rules, villager, villagerLevel, option, purse).ifPresent(options::add);
        }
        var rare = new ArrayList<RequestState.Rare>();
        for (var entry : rules.rare()) {
            if (enchantment(level, entry.enchantment()).isPresent()) {
                rare.add(new RequestState.Rare(entry.enchantment().toString(), entry.minLevel(), villagerLevel < entry.minLevel(),
                        entry.level(), entry.surcharge()));
            }
        }
        var book = data(level).book();
        var deliveries = new ArrayList<RequestState.Delivery>();
        for (var request : book.of(villager.getUUID(), player.getUUID())) {
            deliveries.add(new RequestState.Delivery(request.id(), request.item().toString(), request.levels(),
                    request.rare().map(ResourceId::toString).orElse(""), Math.max(0, request.readyAt() - now)));
        }
        var limits = rules.limits();
        var counts = new RequestState.Limits(book.queue(villager.getUUID()).size(), limits.queuePerVillager(),
                book.villagerWeek(villager.getUUID(), now), limits.weeklyPerVillager(),
                book.playerWeek(player.getUUID(), now), limits.weeklyPerPlayer());
        return new RequestState(true, profession(villager).toString(), villagerLevel,
                new MarketOffer.Anchor(villager.getX(), villager.getY(), villager.getZ(), REACH), purse.count(Items.EMERALD),
                options, rare, deliveries, counts, notice);
    }

    /** An option as the screen shows it, with the fee of every grade; empty if the server lacks one of its items. */
    private Optional<RequestState.Option> offered(RequestRules rules, Actor villager, int villagerLevel,
                                                  RequestOption option, PlayerPurse purse) {
        if (Goods.item(option.item()).isEmpty()) {
            return Optional.empty();
        }
        var materials = new ArrayList<RequestState.Material>();
        for (var material : option.materials().entrySet()) {
            var unit = Goods.item(material.getKey());
            if (unit.isEmpty()) {
                return Optional.empty();
            }
            materials.add(new RequestState.Material(material.getKey().toString(), material.getValue(), purse.count(unit.get())));
        }
        var grades = new ArrayList<RequestState.Grade>();
        for (int grade = 0; grade < Quality.GRADES; grade++) {
            var quote = RequestDesk.quote(rules, profession(villager), Math.max(villagerLevel, option.minLevel()),
                    option.item(), grade, Optional.empty(), this::milli).quote().orElseThrow();
            grades.add(new RequestState.Grade(quote.slice().min(), quote.slice().max(), quote.fee()));
        }
        return Optional.of(new RequestState.Option(option.item().toString(), option.minLevel(), villagerLevel < option.minLevel(),
                materials, grades));
    }

    private static RequestState.Notice refusal(String reason, String item) {
        return new RequestState.Notice("citymustgrow.requests.refused." + reason, item, 0);
    }

    /** The ids the player has waiting with a villager, for tests. */
    public static List<Request> waiting(ServerLevel level, UUID villager, UUID player) {
        return data(level).book().of(villager, player);
    }
}
