package com.devscafe.citymustgrow.common.smith;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.forge.ForgeContent;
import com.devscafe.citymustgrow.common.forge.ForgeRules;
import com.devscafe.citymustgrow.common.forge.MetalItem;
import com.devscafe.citymustgrow.common.forge.Piece;
import com.devscafe.citymustgrow.common.forge.Station;
import com.devscafe.citymustgrow.common.forge.StationBlock;
import com.devscafe.citymustgrow.common.forge.StationBlockEntity;
import com.devscafe.citymustgrow.common.forge.Stations;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.common.smith.ArmourySavedData.Job;
import com.devscafe.citymustgrow.common.weapon.Armouries;
import com.devscafe.citymustgrow.core.defense.GuardRecruitment.Price;
import com.devscafe.citymustgrow.core.defense.troop.Upgrades;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.weapon.Arming;
import com.devscafe.citymustgrow.core.weapon.Forging;
import com.devscafe.citymustgrow.core.weapon.Slot;
import com.devscafe.citymustgrow.core.weapon.SmithOrders;
import com.devscafe.citymustgrow.core.weapon.WeaponRecipe;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * The village weaponsmith at work (decision {@code forja-e-armas} §5): one weapon at a time, by the
 * very steps a player takes, each through {@link Stations}. It takes the metal and the charcoal from
 * the village's stock, heats the metal on the forge, carries it red in its tongs to the anvil,
 * hammers the head out, hardens it in the tub, gives it an edge on the wheel, fits it at the bench
 * and lays the weapon in the village's armoury ({@link ArmourySavedData}). Its level is in the work
 * itself ({@link SmithOrders}): a novice takes the metal off the fire too soon, strikes it cold a
 * time or two, hardens it past red and stops short of an edge, and the record of all that gives the
 * quality, as a player's would.
 *
 * <p>The job is saved at every stage, and the piece is on a station or in the smith's hand, never
 * both: sent to bed or to shelter, or unloaded, the smith picks the job up where it left it. A
 * station gone, or a stage that takes too long, ends the job plainly: the weapon paid for is
 * delivered as a common one, and the smith goes back to standing at its workstation, where the
 * village's abstract chain counts its work as before.
 */
public final class SmithWork {

    /** Where a job is. */
    public enum Stage { HEAT, FORGE, QUENCH, GRIND, ASSEMBLE }

    public static final ResourceId IRON = ResourceId.parse("minecraft:iron_ingot");
    public static final ResourceId CHARCOAL = ResourceId.parse("minecraft:charcoal");
    /** What the smith keeps for sale when the garrison lacks nothing: plain weapons anyone buys. */
    public static final List<Arming> FOR_SALE = List.of(new Arming("spear", "wrought_iron", "common"),
            new Arming("messer", "wrought_iron", "common"));
    /** Blocks round its workstation the smith's stations are looked for, and villages round it. */
    public static final int SHOP = 8;
    public static final int VILLAGE_RANGE = 96;
    /** Working ticks a stage may take before the job is ended plainly. */
    public static final int PATIENCE = 1_200;
    /** Ticks before a smith that found nothing to do, or nothing to pay with, looks again. */
    public static final int IDLE = 200;
    private static final double REACH = 2.6;
    private static final double SPEED = 0.55;

    /** What each dimension's garrison lacks, said by its defense; nothing where there is none. */
    private static final Map<ServerLevel, Function<Village, List<Arming>>> GARRISONS = new WeakHashMap<>();
    private static final Map<UUID, Integer> SPENT = new TreeMap<>();
    private static final Map<UUID, Long> IDLE_UNTIL = new TreeMap<>();

    private SmithWork() {
    }

    public static void garrison(ServerLevel level, Function<Village, List<Arming>> wanted) {
        GARRISONS.put(level, wanted);
    }

    /** What the garrison of {@code village} lacks, most pressing first; nothing where no defense says. */
    public static List<Arming> wanted(ServerLevel level, Village village) {
        return GARRISONS.getOrDefault(level, none -> List.of()).apply(village);
    }

    /** The stations of a smith's shop, each the nearest of its kind round the workstation. */
    public record Shop(Map<Station, BlockPos> stations) {

        public static Shop around(ServerLevel level, BlockPos site) {
            var found = new EnumMap<Station, BlockPos>(Station.class);
            for (var pos : BlockPos.betweenClosed(site.offset(-SHOP, -2, -SHOP), site.offset(SHOP, 3, SHOP))) {
                var state = level.getBlockState(pos);
                if (!(state.getBlock() instanceof StationBlock)) {
                    continue;
                }
                for (var station : Station.values()) {
                    if (state.is(station.block()) && (!found.containsKey(station)
                            || pos.distSqr(site) < found.get(station).distSqr(site))) {
                        found.put(station, pos.immutable());
                    }
                }
            }
            return new Shop(found);
        }

        /** Whether a weapon can be made here from metal to finish. */
        public boolean whole() {
            return stations.keySet().containsAll(List.of(Station.FORGE, Station.ANVIL, Station.QUENCH_TUB, Station.GRINDSTONE,
                    Station.BENCH));
        }

        BlockPos at(Station station) {
            return stations.get(station);
        }
    }

    /** The weapons the village's abstract chain made ({@code chain/forge_weapons}): a count in its stock, not yet anyone's. */
    public static final ResourceId WEAPONS = ResourceId.parse("citymustgrow:weapon");

    /**
     * Takes the weapons the village's economy made with nobody watching (the chain's count in the
     * stock) into its armoury, each as the weapon {@link SmithOrders} would have ordered then (the
     * garrison's needs first, then the stock for sale), plainly made: common, whatever was asked.
     * What nobody asks for stays a count in the stock. Returns how many were taken in.
     */
    public static int takeIn(ServerLevel level, Village village) {
        long count = village.stockpile().amount(WEAPONS);
        if (count <= 0) {
            return 0;
        }
        var data = ArmourySavedData.of(level);
        var armoury = Armouries.current();
        var wanted = GARRISONS.getOrDefault(level, none -> List.of()).apply(village);
        int taken = 0;
        while (taken < count) {
            long seed = village.id().value().getLeastSignificantBits() ^ level.getGameTime() * 31 + taken;
            var plan = SmithOrders.next(wanted, data.weapons(village.id()), FOR_SALE)
                    .flatMap(asked -> new Arming(asked.family(), asked.material(), "common").recipe(armoury, seed));
            if (plan.isEmpty() || !village.stockpile().tryWithdraw(WEAPONS, 1)) {
                break;
            }
            data.deliver(village.id(), plan.get().madeBy(village.name()));
            taken++;
        }
        if (taken > 0) {
            level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).save(village);
        }
        return taken;
    }

    /** Whether the smith has a job in hand or may look for one now. */
    public static boolean ready(ServerLevel level, Actor smith) {
        return ArmourySavedData.of(level).job(smith.getUUID()).isPresent()
                || IDLE_UNTIL.getOrDefault(smith.getUUID(), 0L) <= level.getGameTime();
    }

    /** The stage the smith's job is at, if it has one. */
    public static Optional<Stage> stage(ServerLevel level, Actor smith) {
        return ArmourySavedData.of(level).job(smith.getUUID()).map(job -> stageOf(job));
    }

    private static Stage stageOf(Job job) {
        try {
            return Stage.valueOf(job.stage().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            return Stage.HEAT;
        }
    }

    /**
     * One tick of the smith's work. False when it has nothing to do here (no whole shop, no order, a
     * stock that cannot pay): its day's routine has it back, standing at its workstation.
     */
    public static boolean tick(ServerLevel level, Actor smith) {
        var site = smith.jobSite();
        if (site.isEmpty()) {
            return false;
        }
        var data = ArmourySavedData.of(level);
        var shop = Shop.around(level, site.get());
        var job = data.job(smith.getUUID());
        if (job.isEmpty()) {
            job = shop.whole() ? start(level, smith, site.get(), data) : Optional.empty();
            if (job.isEmpty()) {
                IDLE_UNTIL.put(smith.getUUID(), level.getGameTime() + IDLE);
                return false;
            }
        }
        if (!shop.whole() || SPENT.merge(smith.getUUID(), 1, Integer::sum) > PATIENCE) {
            endPlainly(level, smith, data, job.get(), shop);
            return false;
        }
        try {
            work(level, smith, data, job.get(), shop);
        } catch (RuntimeException broken) {
            CityMustGrow.LOG.warn("a smith's job went wrong and is ended plainly", broken);
            endPlainly(level, smith, data, job.get(), shop);
            return false;
        }
        return true;
    }

    private static Optional<Job> start(ServerLevel level, Actor smith, BlockPos site, ArmourySavedData data) {
        var villages = level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE);
        Village village = null;
        double nearest = (double) VILLAGE_RANGE * VILLAGE_RANGE;
        for (var each : villages.all()) {
            var center = each.site().center();
            double far = site.distSqr(new BlockPos(center.x(), center.y(), center.z()));
            if (far <= nearest) {
                nearest = far;
                village = each;
            }
        }
        if (village == null) {
            return Optional.empty();
        }
        var armoury = Armouries.current();
        var wanted = GARRISONS.getOrDefault(level, none -> List.of()).apply(village);
        var order = SmithOrders.next(wanted, data.weapons(village.id()), FOR_SALE);
        long seed = smith.getUUID().getLeastSignificantBits() ^ level.getGameTime();
        var plan = order.flatMap(asked -> asked.recipe(armoury, seed));
        var head = plan.flatMap(recipe -> recipe.part(Slot.HEAD)).flatMap(armoury::part);
        var need = head.flatMap(ForgeRules.current()::need);
        var material = plan.flatMap(recipe -> armoury.material(recipe.material()));
        if (need.isEmpty() || material.isEmpty()) {
            return Optional.empty();
        }
        boolean fittings = plan.get().part(Slot.GUARD).isPresent() || plan.get().part(Slot.POMMEL).isPresent();
        var cost = SmithOrders.cost(need.get().metal(), fittings, material.get());
        if (!Upgrades.pay(village.stockpile(), List.of(new Price(IRON, cost.iron()), new Price(CHARCOAL, cost.charcoal())))) {
            return Optional.empty();
        }
        villages.save(village);
        var raw = Piece.raw(plan.get().material(), need.get().metal());
        var job = new Job(smith.getUUID(), village.id(), plan.get().madeBy(smith.getName().getString()), Stage.HEAT.name(),
                Optional.of(raw));
        data.keep(job);
        SPENT.remove(smith.getUUID());
        hold(smith, MetalItem.workpiece(raw.material(), raw.metal()));
        CityMustGrow.LOG.info("{}'s smith {} sets out to make a {} of {}", village.name(), smith.getName().getString(),
                plan.get().family(), plan.get().material());
        return Optional.of(job);
    }

    private static void hold(Actor smith, ItemStack stack) {
        smith.setItemSlot(EquipmentSlot.MAINHAND, stack);
        smith.setDropChance(EquipmentSlot.MAINHAND, 0);
    }

    private static ItemStack tool(net.minecraft.resources.ResourceKey<net.minecraft.world.item.Item> key) {
        return new ItemStack(ForgeContent.item(key));
    }

    /** The piece in the smith's hand: the stack it holds, or (the hand emptied meanwhile) the job's own, cold. */
    private static ItemStack inHand(Actor smith, Job job) {
        var held = smith.getMainHandItem();
        if (MetalItem.piece(held) != null) {
            return held;
        }
        if (job.piece().isEmpty()) {
            return ItemStack.EMPTY;
        }
        var piece = job.piece().get();
        var stack = MetalItem.stack(ForgeContent.item(MetalItemPart.forged(piece) ? ForgeContent.PART : ForgeContent.WORKPIECE), piece);
        hold(smith, stack);
        return stack;
    }

    /** Whether a saved piece is a forged part rather than metal still to shape. */
    private static final class MetalItemPart {
        static boolean forged(Piece piece) {
            var part = Armouries.current().part(piece.part());
            var need = part.flatMap(ForgeRules.current()::need);
            return need.isPresent() && piece.hotBlows() >= need.get().blows();
        }
    }

    private static boolean near(Actor smith, BlockPos pos) {
        if (smith.position().closerThan(Vec3.atBottomCenterOf(pos), REACH)) {
            smith.getNavigation().stop();
            smith.getLookControl().setLookAt(Vec3.atCenterOf(pos));
            return true;
        }
        if (smith.tickCount % 20 == 0 || smith.getNavigation().isDone()) {
            smith.getNavigation().moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, SPEED);
        }
        return false;
    }

    private static void move(ArmourySavedData data, Actor smith, Job job, Stage next, ItemStack inHand) {
        data.keep(job.at(next.name(), Optional.ofNullable(MetalItem.piece(inHand))));
        SPENT.remove(smith.getUUID());
    }

    private static ItemStack lying(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof StationBlockEntity station ? station.held() : ItemStack.EMPTY;
    }

    private static void work(ServerLevel level, Actor smith, ArmourySavedData data, Job job, Shop shop) {
        long now = level.getGameTime();
        int skill = smith.getVillagerData().level();
        switch (stageOf(job)) {
            case HEAT -> {
                var forge = shop.at(Station.FORGE);
                if (!near(smith, forge)) {
                    return;
                }
                if (!level.getBlockState(forge).getValue(StationBlock.LIT)) {
                    Stations.stoke(level, forge, new ItemStack(Items.CHARCOAL));
                    Stations.light(level, forge);
                }
                var hand = inHand(smith, job);
                if (!hand.isEmpty()) {
                    if (Stations.place(level, forge, hand).done()) {
                        smith.swing(InteractionHand.MAIN_HAND);
                        hold(smith, tool(ForgeContent.TONGS));
                        data.keep(job.at(Stage.HEAT.name(), Optional.empty()));
                    }
                    return;
                }
                var lying = lying(level, forge);
                if (lying.isEmpty()) {
                    throw new IllegalStateException("the piece is gone from the forge");
                }
                if (MetalItem.temperature(lying, now) >= SmithOrders.takeAt(skill)) {
                    var taken = Stations.take(level, forge).given();
                    smith.swing(InteractionHand.MAIN_HAND);
                    hold(smith, taken);
                    move(data, smith, job, MetalItem.is(taken, ForgeContent.WORKPIECE) ? Stage.FORGE : Stage.QUENCH, taken);
                }
            }
            case FORGE -> {
                var anvil = shop.at(Station.ANVIL);
                if (!near(smith, anvil)) {
                    return;
                }
                var hand = inHand(smith, job);
                if (!hand.isEmpty()) {
                    if (Stations.place(level, anvil, hand).done()) {
                        Stations.template(level, anvil, job.plan().partOrNone(Slot.HEAD));
                        hold(smith, tool(ForgeContent.HAMMER));
                        data.keep(job.at(Stage.FORGE.name(), Optional.empty()));
                    }
                    return;
                }
                var lying = lying(level, anvil);
                if (lying.isEmpty()) {
                    // Shattered under cold blows, or taken: the metal is lost, as a player's would be.
                    data.done(smith.getUUID());
                    hold(smith, ItemStack.EMPTY);
                    return;
                }
                if (MetalItem.is(lying, ForgeContent.PART)) {
                    var forged = Stations.take(level, anvil).given();
                    hold(smith, forged);
                    move(data, smith, job, Stage.QUENCH, forged);
                    return;
                }
                var struck = MetalItem.piece(lying);
                boolean strikesOn = struck != null && struck.coldBlows() < SmithOrders.coldBlows(skill);
                if (!MetalItem.band(lying, now).workable() && !strikesOn) {
                    // Out of the red (a novice has struck it cold a time or two by now): back to the fire before another blow.
                    var cold = Stations.take(level, anvil).given();
                    hold(smith, cold);
                    move(data, smith, job, Stage.HEAT, cold);
                    return;
                }
                if (now % SmithOrders.blowTicks(skill) == 0) {
                    if (!MetalItem.is(smith.getMainHandItem(), ForgeContent.HAMMER)) {
                        hold(smith, tool(ForgeContent.HAMMER));
                    }
                    smith.swing(InteractionHand.MAIN_HAND);
                    Stations.strike(level, anvil, smith, smith.getMainHandItem());
                    SPENT.remove(smith.getUUID());
                }
            }
            case QUENCH -> {
                var tub = shop.at(Station.QUENCH_TUB);
                if (!near(smith, tub)) {
                    return;
                }
                var hand = inHand(smith, job);
                var piece = MetalItem.piece(hand);
                if (piece == null) {
                    throw new IllegalStateException("no part to quench");
                }
                if (!piece.quench().equals(Forging.Quench.NONE.key())) {
                    move(data, smith, job, Stage.GRIND, hand);
                    return;
                }
                if (MetalItem.band(hand, now) != com.devscafe.citymustgrow.core.weapon.Heat.Band.RED
                        && SmithOrders.reheatsForTheQuench(skill)) {
                    // A smith who knows the tub does not harden a part past red: to the fire again first.
                    move(data, smith, job, Stage.HEAT, hand);
                    return;
                }
                if (!level.getBlockState(tub).getValue(StationBlock.HOLDING)) {
                    Stations.fill(level, tub);
                }
                smith.swing(InteractionHand.MAIN_HAND);
                if (Stations.quench(level, tub, hand).done()) {
                    move(data, smith, job, Stage.GRIND, hand);
                } else {
                    // Cold before it reached the water: heated again first.
                    move(data, smith, job, Stage.HEAT, hand);
                }
            }
            case GRIND -> {
                var wheel = shop.at(Station.GRINDSTONE);
                if (!near(smith, wheel)) {
                    return;
                }
                var hand = inHand(smith, job);
                var piece = MetalItem.piece(hand);
                if (piece == null) {
                    throw new IllegalStateException("no part to grind");
                }
                var part = Armouries.current().part(piece.part());
                if (part.isEmpty() || !Forging.edged(part.get())
                        || piece.grinding() >= SmithOrders.grindPasses(skill, ForgeRules.current())) {
                    move(data, smith, job, Stage.ASSEMBLE, hand);
                    return;
                }
                if (now % SmithOrders.GRIND_TICKS == 0) {
                    smith.swing(InteractionHand.MAIN_HAND);
                    Stations.grind(level, wheel, hand, smith);
                    data.keep(job.at(Stage.GRIND.name(), Optional.ofNullable(MetalItem.piece(hand))));
                }
            }
            case ASSEMBLE -> {
                if (!near(smith, shop.at(Station.BENCH))) {
                    return;
                }
                var hand = inHand(smith, job);
                var made = assemble(job, hand, SmithOrders.fittings(skill));
                smith.swing(InteractionHand.MAIN_HAND);
                level.playSound(null, shop.at(Station.BENCH), SoundEvents.SMITHING_TABLE_USE,
                        net.minecraft.sounds.SoundSource.NEUTRAL, 0.8f, 1.0f);
                deliver(level, smith, data, job, made.orElse(plain(job)));
            }
        }
    }

    /** The bench's own assembly of the head with the fittings the plan names: the factory the menu uses. */
    private static Optional<WeaponRecipe> assemble(Job job, ItemStack head, String fittings) {
        var armoury = Armouries.current();
        var parts = new ArrayList<ItemStack>();
        for (var slot : Slot.values()) {
            if (slot == Slot.HEAD) {
                parts.add(head);
                continue;
            }
            parts.add(job.plan().part(slot).map(id -> MetalItem.part(id,
                    armoury.part(id).filter(com.devscafe.citymustgrow.core.weapon.Part::metal).isPresent() ? job.plan().material() : "",
                    fittings)).orElse(ItemStack.EMPTY));
        }
        for (int choice = 0; choice < armoury.families().size(); choice++) {
            var assembly = Stations.assemble(parts, choice, job.plan().maker(), job.plan().variation());
            if (assembly.weapon().isPresent() && assembly.recipe().filter(recipe -> recipe.family().equals(job.plan().family())).isPresent()) {
                return assembly.recipe();
            }
        }
        return Optional.empty();
    }

    private static WeaponRecipe plain(Job job) {
        return new WeaponRecipe(job.plan().family(), job.plan().parts(), job.plan().material(), "common", job.plan().maker(),
                job.plan().variation());
    }

    private static void deliver(ServerLevel level, Actor smith, ArmourySavedData data, Job job, WeaponRecipe weapon) {
        data.deliver(job.village(), weapon);
        data.done(smith.getUUID());
        SPENT.remove(smith.getUUID());
        hold(smith, ItemStack.EMPTY);
        CityMustGrow.LOG.info("the smith {} lays a {} {} of {} in the armoury", smith.getName().getString(), weapon.quality(),
                weapon.family(), weapon.material());
    }

    /** Ends a job that cannot go on: what lies on the forge or the anvil is cleared and the weapon paid for is delivered, a common one. */
    private static void endPlainly(ServerLevel level, Actor smith, ArmourySavedData data, Job job, Shop shop) {
        if (job.piece().isEmpty()) {
            var where = shop.at(stageOf(job) == Stage.FORGE ? Station.ANVIL : Station.FORGE);
            if (where != null && !lying(level, where).isEmpty()) {
                Stations.take(level, where);
            }
        }
        deliver(level, smith, data, job, plain(job));
    }
}
