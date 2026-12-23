package com.devscafe.citymustgrow.common.forge;

import com.devscafe.citymustgrow.common.weapon.Armouries;
import com.devscafe.citymustgrow.common.weapon.WeaponItem;
import com.devscafe.citymustgrow.core.weapon.Forging;
import com.devscafe.citymustgrow.core.weapon.Heat;
import com.devscafe.citymustgrow.core.weapon.Part;
import com.devscafe.citymustgrow.core.weapon.Refusal;
import com.devscafe.citymustgrow.core.weapon.Slot;
import com.devscafe.citymustgrow.core.weapon.WeaponRecipe;
import com.devscafe.citymustgrow.core.weapon.WeaponStats;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The steps of the forge (decision forja-e-armas, section 4), each a server-side method that takes
 * the level and the station's position and needs no player: the player's clicks ({@link #use}) and,
 * later, a villager smith call the same ones. A step answers with a {@link Step}: whether it was
 * done, the words to show for it, and what it handed back.
 */
public final class Stations {

    /** Ore a bloomery takes at once, and charcoal it holds. */
    public static final int BLOOMERY_CHARGE = 4;
    /** Work a charge takes: a tick gives 1, a tick under the bellows {@link #BELLOWS_WORK}. */
    public static final int BLOOMERY_WORK = 1200;
    public static final int BELLOWS_WORK = 3;
    /** Ticks of draught one pump of the bellows gives, and the most that builds up. */
    public static final int PUMP_TICKS = 40;
    public static final int MAX_DRAFT = 120;
    /** The share of the burn spent under the bellows that makes steel, and wrought iron. */
    public static final double STEEL_BLAST = 0.6;
    public static final double WROUGHT_BLAST = 0.2;
    /** Ticks a piece of charcoal burns in the forge, and the most it holds. */
    public static final int FORGE_FUEL = 1600;
    public static final int FORGE_MAX_FUEL = 6400;
    /** The heat blooms leave the bloomery with. */
    public static final int BLOOM_HEAT = 900;
    /** Cold blows that shatter a workpiece on the anvil. */
    public static final int SHATTERING_FLAWS = 6;

    /** What a step came to. {@code message} is a translation key (empty: nothing to say). */
    public record Step(boolean done, String message, List<Object> arguments, ItemStack given) {

        static Step no(String message, Object... arguments) {
            return new Step(false, "citymustgrow.forge." + message, List.of(arguments), ItemStack.EMPTY);
        }

        static Step yes(String message, Object... arguments) {
            return new Step(true, "citymustgrow.forge." + message, List.of(arguments), ItemStack.EMPTY);
        }

        Step giving(ItemStack stack) {
            return new Step(done, message, arguments, stack);
        }

        public Component text() {
            return Component.translatable(message, arguments.toArray());
        }
    }

    /**
     * Who hears what players do at the stations (the apprenticeships): a port, so the forge knows
     * nothing of who listens. Villagers' steps are not reported.
     */
    public interface Watch {

        /** {@code player} used {@code station} and {@code step} came of it; {@code piece} is the metal it was about, or empty. */
        default void done(ServerPlayer player, Station station, Step step, ItemStack piece) {
        }

        /** Hot metal burnt {@code player}'s bare hand. */
        default void burnt(ServerPlayer player) {
        }

        /** {@code player} took {@code weapon} off the bench. */
        default void assembled(ServerPlayer player, ItemStack weapon) {
        }
    }

    private static volatile Watch watch = new Watch() { };

    private Stations() {
    }

    public static void watch(Watch listener) {
        watch = listener == null ? new Watch() { } : listener;
    }

    public static Watch watch() {
        return watch;
    }

    private static StationBlockEntity entity(ServerLevel level, BlockPos pos, Station station) {
        return level.getBlockState(pos).getBlock() instanceof StationBlock block && block.station() == station
                && level.getBlockEntity(pos) instanceof StationBlockEntity entity ? entity : null;
    }

    private static boolean is(ServerLevel level, BlockPos pos, Station station) {
        return level.getBlockState(pos).getBlock() instanceof StationBlock block && block.station() == station;
    }

    private static void state(ServerLevel level, BlockPos pos, boolean lit, boolean holding) {
        BlockState now = level.getBlockState(pos);
        if (now.getBlock() instanceof StationBlock) {
            var next = now.setValue(StationBlock.LIT, lit).setValue(StationBlock.HOLDING, holding);
            if (next != now) {
                level.setBlock(pos, next, 3);
            }
        }
    }

    private static boolean lit(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.getBlock() instanceof StationBlock && state.getValue(StationBlock.LIT);
    }

    private static boolean holding(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.getBlock() instanceof StationBlock && state.getValue(StationBlock.HOLDING);
    }

    private static void sound(ServerLevel level, BlockPos pos, SoundEvent sound, float pitch) {
        level.playSound(null, pos, sound, SoundSource.BLOCKS, 0.8f, pitch);
    }

    private static void puff(ServerLevel level, BlockPos pos, ParticleOptions particle, int count, double height) {
        level.sendParticles(particle, pos.getX() + 0.5, pos.getY() + height, pos.getZ() + 0.5, count, 0.2, 0.1, 0.2, 0.02);
    }

    public static boolean fuel(ItemStack stack) {
        return stack.is(Items.CHARCOAL) || stack.is(Items.COAL);
    }

    public static boolean ore(ItemStack stack) {
        return stack.is(Items.RAW_IRON) || stack.is(Items.IRON_ORE) || stack.is(Items.DEEPSLATE_IRON_ORE);
    }

    /**
     * The workpiece a stack is or becomes on a station: a workpiece as it is, a bloom or a metal
     * item of the rules (an iron ingot) as a fresh workpiece of its material keeping its heat.
     */
    public static Optional<ItemStack> asWorkpiece(ItemStack stack) {
        if (stack.isEmpty()) {
            return Optional.empty();
        }
        if (MetalItem.is(stack, ForgeContent.WORKPIECE) && MetalItem.piece(stack) != null) {
            return Optional.of(stack.copyWithCount(1));
        }
        if (MetalItem.is(stack, ForgeContent.BLOOM) && MetalItem.piece(stack) != null) {
            var piece = MetalItem.piece(stack);
            var made = MetalItem.workpiece(piece.material(), piece.metal());
            var mark = stack.get(ForgeContent.heat());
            if (mark != null) {
                made.set(ForgeContent.heat(), mark);
                MetalItem.dress(made);
            }
            return Optional.of(made);
        }
        return ForgeRules.current().material(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())
                .map(material -> MetalItem.workpiece(material, 1));
    }

    private static boolean metalPart(ItemStack stack) {
        var piece = MetalItem.piece(stack);
        return MetalItem.is(stack, ForgeContent.PART) && piece != null && !piece.material().isEmpty();
    }

    // ---- the bloomery -------------------------------------------------------------------------

    /** Loads ore or charcoal from {@code stack} (takes one). */
    public static Step load(ServerLevel level, BlockPos pos, ItemStack stack) {
        var bloomery = entity(level, pos, Station.BLOOMERY);
        if (bloomery == null) {
            return Step.no("not_here");
        }
        if (lit(level, pos) || bloomery.output > 0) {
            return Step.no("bloomery.busy");
        }
        if (ore(stack) && bloomery.charge < BLOOMERY_CHARGE) {
            stack.shrink(1);
            bloomery.charge++;
        } else if (fuel(stack) && bloomery.fuel < BLOOMERY_CHARGE) {
            stack.shrink(1);
            bloomery.fuel++;
        } else {
            return Step.no("bloomery.full");
        }
        bloomery.setChanged();
        sound(level, pos, SoundEvents.GRAVEL_PLACE, 0.8f);
        return Step.yes("bloomery.loaded", bloomery.charge, bloomery.fuel);
    }

    /** Lights a bloomery (it needs as much charcoal as ore) or a forge (it needs fuel). */
    public static Step light(ServerLevel level, BlockPos pos) {
        var bloomery = entity(level, pos, Station.BLOOMERY);
        var forge = entity(level, pos, Station.FORGE);
        if (bloomery != null) {
            if (lit(level, pos) || bloomery.output > 0) {
                return Step.no("bloomery.busy");
            }
            if (bloomery.charge == 0 || bloomery.fuel < bloomery.charge) {
                return Step.no("bloomery.needs", bloomery.charge, bloomery.fuel);
            }
            bloomery.progress = 0;
            bloomery.burnt = 0;
            bloomery.blast = 0;
            bloomery.draft = 0;
            bloomery.setChanged();
            state(level, pos, true, false);
            sound(level, pos, SoundEvents.FLINTANDSTEEL_USE, 1f);
            return Step.yes("bloomery.lit");
        }
        if (forge != null) {
            if (lit(level, pos)) {
                return Step.no("forge.burning");
            }
            if (forge.fuel <= 0) {
                return Step.no("forge.no_fuel");
            }
            state(level, pos, true, holding(level, pos));
            sound(level, pos, SoundEvents.FLINTANDSTEEL_USE, 1f);
            return Step.yes("forge.lit");
        }
        return Step.no("not_here");
    }

    /** One pump of the bloomery's bellows: a draught that works the charge faster and hotter. */
    public static Step pump(ServerLevel level, BlockPos pos) {
        var bloomery = entity(level, pos, Station.BLOOMERY);
        if (bloomery == null) {
            return Step.no("not_here");
        }
        if (!lit(level, pos)) {
            return Step.no("bloomery.cold", bloomery.charge, bloomery.fuel);
        }
        bloomery.draft = Math.min(MAX_DRAFT, bloomery.draft + PUMP_TICKS);
        bloomery.setChanged();
        sound(level, pos, SoundEvents.FIRECHARGE_USE, 0.6f);
        puff(level, pos, ParticleTypes.FLAME, 6, 1.05);
        puff(level, pos, ParticleTypes.LAVA, 2, 1.05);
        return Step.yes("bloomery.pumped", 100 * bloomery.progress / BLOOMERY_WORK);
    }

    /** Takes the blooms a bloomery has made: hot, of the metal the burn gave. */
    public static List<ItemStack> collect(ServerLevel level, BlockPos pos) {
        var bloomery = entity(level, pos, Station.BLOOMERY);
        var blooms = new ArrayList<ItemStack>();
        if (bloomery == null || bloomery.output <= 0) {
            return blooms;
        }
        for (int each = 0; each < bloomery.output; each++) {
            var bloom = MetalItem.bloom(bloomery.outputMaterial);
            MetalItem.heat(bloom, BLOOM_HEAT, level.getGameTime());
            blooms.add(bloom);
        }
        bloomery.output = 0;
        bloomery.setChanged();
        state(level, pos, false, false);
        return blooms;
    }

    /** The metal a burn gives, by the share of it spent under the bellows. */
    public static String bloomMaterial(int burnt, int blast) {
        double share = burnt <= 0 ? 0 : blast / (double) burnt;
        return share >= STEEL_BLAST ? "steel" : share >= WROUGHT_BLAST ? "wrought_iron" : "poor_iron";
    }

    // ---- the forge ----------------------------------------------------------------------------

    /** Feeds a forge one piece of charcoal or coal from {@code stack}. */
    public static Step stoke(ServerLevel level, BlockPos pos, ItemStack stack) {
        var forge = entity(level, pos, Station.FORGE);
        if (forge == null) {
            return Step.no("not_here");
        }
        if (!fuel(stack) || forge.fuel + FORGE_FUEL > FORGE_MAX_FUEL) {
            return Step.no("forge.full");
        }
        stack.shrink(1);
        forge.fuel += FORGE_FUEL;
        forge.setChanged();
        sound(level, pos, SoundEvents.GRAVEL_PLACE, 0.7f);
        return Step.yes(lit(level, pos) ? "forge.stoked" : "forge.stoked_unlit");
    }

    /**
     * Lays a piece on a forge (a bloom, an ingot, a workpiece, or a metal part to heat again) or on
     * an anvil (a workpiece; a second hot one of the same metal is welded to the first). Takes one
     * from {@code stack}.
     */
    public static Step place(ServerLevel level, BlockPos pos, ItemStack stack) {
        var forge = entity(level, pos, Station.FORGE);
        var anvil = entity(level, pos, Station.ANVIL);
        long now = level.getGameTime();
        if (forge != null) {
            if (!forge.held.isEmpty()) {
                return Step.no("forge.occupied");
            }
            var piece = metalPart(stack) ? Optional.of(stack.copyWithCount(1)) : asWorkpiece(stack);
            if (piece.isEmpty()) {
                return Step.no("forge.not_metal");
            }
            stack.shrink(1);
            forge.held = piece.get();
            forge.setChanged();
            state(level, pos, lit(level, pos), true);
            sound(level, pos, SoundEvents.ANVIL_PLACE, 1.6f);
            return Step.yes(lit(level, pos) ? "forge.placed" : "forge.placed_unlit");
        }
        if (anvil != null) {
            var piece = asWorkpiece(stack);
            if (piece.isEmpty()) {
                return Step.no("anvil.not_workpiece");
            }
            if (anvil.held.isEmpty()) {
                stack.shrink(1);
                anvil.held = piece.get();
                anvil.setChanged();
                state(level, pos, false, true);
                sound(level, pos, SoundEvents.ANVIL_PLACE, 1.4f);
                return Step.yes(MetalItem.band(anvil.held, now).workable() ? "anvil.placed" : "anvil.placed_cold");
            }
            var lying = MetalItem.piece(anvil.held);
            var more = MetalItem.piece(piece.get());
            if (lying == null || !MetalItem.is(anvil.held, ForgeContent.WORKPIECE) || lying.hotBlows() > 0
                    || !lying.material().equals(more.material())) {
                return Step.no("anvil.occupied");
            }
            if (!MetalItem.band(anvil.held, now).workable() || !MetalItem.band(piece.get(), now).workable()) {
                return Step.no("anvil.weld_cold");
            }
            stack.shrink(1);
            anvil.held.set(ForgeContent.piece(), lying.welded(more.metal()).aiming(""));
            anvil.setChanged();
            sound(level, pos, SoundEvents.ANVIL_USE, 0.9f);
            puff(level, pos, ParticleTypes.LAVA, 4, 0.9);
            return Step.yes("anvil.welded", lying.metal() + more.metal());
        }
        return Step.no("not_here");
    }

    /** Takes the piece off a forge or an anvil; the step gives it. */
    public static Step take(ServerLevel level, BlockPos pos) {
        var station = entity(level, pos, Station.FORGE);
        if (station == null) {
            station = entity(level, pos, Station.ANVIL);
        }
        if (station == null) {
            return Step.no("not_here");
        }
        if (station.held.isEmpty()) {
            return Step.no("nothing_to_take");
        }
        var taken = station.held;
        station.held = ItemStack.EMPTY;
        station.setChanged();
        MetalItem.heat(taken, MetalItem.temperature(taken, level.getGameTime()), level.getGameTime());
        state(level, pos, lit(level, pos), false);
        return Step.yes("taken." + MetalItem.band(taken, level.getGameTime()).key()).giving(taken);
    }

    /** The beat of a station that holds something: a bloomery works its charge, a burning forge heats its piece. */
    public static void tick(ServerLevel level, BlockPos pos, BlockState state, StationBlockEntity entity) {
        if (!(state.getBlock() instanceof StationBlock block) || !state.getValue(StationBlock.LIT)) {
            return;
        }
        long now = level.getGameTime();
        if (block.station() == Station.BLOOMERY) {
            entity.burnt++;
            if (entity.draft > 0) {
                entity.draft--;
                entity.blast++;
                entity.progress += BELLOWS_WORK;
            } else {
                entity.progress++;
            }
            if (now % 10 == 0) {
                puff(level, pos, entity.draft > 0 ? ParticleTypes.FLAME : ParticleTypes.SMOKE, 2, 1.05);
            }
            if (entity.progress >= BLOOMERY_WORK) {
                entity.output = entity.charge + entity.charge / 2;
                entity.outputMaterial = bloomMaterial(entity.burnt, entity.blast);
                entity.fuel = Math.max(0, entity.fuel - entity.charge);
                entity.charge = 0;
                entity.progress = 0;
                entity.draft = 0;
                state(level, pos, false, true);
                sound(level, pos, SoundEvents.FIRE_EXTINGUISH, 0.7f);
            }
            entity.setChanged();
        } else if (block.station() == Station.FORGE) {
            entity.fuel--;
            if (!entity.held.isEmpty()) {
                var mark = entity.held.get(ForgeContent.heat());
                long coldAt = Heat.heated(mark == null ? now : mark.coldAt(), now);
                var band = Heat.band(coldAt, now).key();
                boolean turned = mark == null || !band.equals(mark.band());
                entity.held.set(ForgeContent.heat(), new HeatMark(coldAt, band));
                if (turned) {
                    MetalItem.dress(entity.held);
                    puff(level, pos, ParticleTypes.LAVA, 3, 0.95);
                }
            }
            if (now % 12 == 0) {
                puff(level, pos, ParticleTypes.SMALL_FLAME, 2, 0.9);
            }
            if (entity.fuel <= 0) {
                entity.fuel = 0;
                state(level, pos, false, !entity.held.isEmpty());
                sound(level, pos, SoundEvents.FIRE_EXTINGUISH, 1.2f);
            }
            entity.setChanged();
        }
    }

    // ---- the smith's anvil --------------------------------------------------------------------

    /** The parts the piece on the anvil can become, by its metal. */
    public static List<Part> templates(ServerLevel level, BlockPos pos) {
        var anvil = entity(level, pos, Station.ANVIL);
        var piece = anvil == null ? null : MetalItem.piece(anvil.held);
        if (piece == null || !MetalItem.is(anvil.held, ForgeContent.WORKPIECE)) {
            return List.of();
        }
        return ForgeRules.current().templates(Armouries.current(), piece.metal());
    }

    /** Turns the anvil's template to the next part the metal is enough for (or the one before, {@code back}). */
    public static Step template(ServerLevel level, BlockPos pos, boolean back) {
        var anvil = entity(level, pos, Station.ANVIL);
        if (anvil == null) {
            return Step.no("not_here");
        }
        var choices = templates(level, pos);
        if (choices.isEmpty()) {
            return Step.no("anvil.empty");
        }
        var piece = MetalItem.piece(anvil.held);
        if (piece.hotBlows() > 0) {
            return Step.no("anvil.begun", Component.translatable("citymustgrow.weapon.part." + piece.part()));
        }
        int at = -1;
        for (int index = 0; index < choices.size(); index++) {
            if (choices.get(index).id().equals(piece.part())) {
                at = index;
            }
        }
        var next = choices.get(Math.floorMod(at < 0 ? 0 : at + (back ? -1 : 1), choices.size()));
        return template(level, pos, next.id());
    }

    /** Sets the anvil's template to {@code part}, if the metal lying on it is enough. */
    public static Step template(ServerLevel level, BlockPos pos, String part) {
        var anvil = entity(level, pos, Station.ANVIL);
        if (anvil == null) {
            return Step.no("not_here");
        }
        var chosen = templates(level, pos).stream().filter(each -> each.id().equals(part)).findFirst();
        if (chosen.isEmpty()) {
            return Step.no("anvil.not_enough");
        }
        var piece = MetalItem.piece(anvil.held);
        if (piece.hotBlows() > 0) {
            return Step.no("anvil.begun", Component.translatable("citymustgrow.weapon.part." + piece.part()));
        }
        var need = ForgeRules.current().need(chosen.get()).orElseThrow();
        anvil.held.set(ForgeContent.piece(), piece.aiming(part));
        anvil.setChanged();
        return Step.yes("anvil.template", Component.translatable("citymustgrow.weapon.part." + part), need.blows(), need.metal());
    }

    /**
     * One blow of the hammer on the piece on the anvil. Hot, it shapes the piece one blow further;
     * cold, it leaves a flaw (and enough of them shatter the piece). The last blow turns the
     * workpiece into the rough part, still hot. {@code striker} may be nobody; {@code tool} must be
     * the smith's hammer and is worn by the blow.
     */
    public static Step strike(ServerLevel level, BlockPos pos, LivingEntity striker, ItemStack tool) {
        var anvil = entity(level, pos, Station.ANVIL);
        if (anvil == null) {
            return Step.no("not_here");
        }
        if (!MetalItem.is(tool, ForgeContent.HAMMER)) {
            return Step.no("anvil.no_hammer");
        }
        var piece = MetalItem.piece(anvil.held);
        if (piece == null || !MetalItem.is(anvil.held, ForgeContent.WORKPIECE)) {
            return Step.no(anvil.held.isEmpty() ? "anvil.empty" : "anvil.done");
        }
        var armoury = Armouries.current();
        var rules = ForgeRules.current();
        var part = armoury.part(piece.part());
        var need = part.flatMap(rules::need);
        if (need.isEmpty()) {
            return Step.no("anvil.no_template");
        }
        long now = level.getGameTime();
        boolean hot = MetalItem.band(anvil.held, now).workable();
        var work = piece.work().blow(hot);
        if (striker != null) {
            tool.hurtAndBreak(1, striker, net.minecraft.world.InteractionHand.MAIN_HAND);
        }
        sound(level, pos, SoundEvents.ANVIL_LAND, hot ? 1.5f : 0.7f);
        puff(level, pos, hot ? ParticleTypes.LAVA : ParticleTypes.CRIT, hot ? 5 : 3, 0.95);
        if (!hot && work.coldBlows() >= SHATTERING_FLAWS) {
            anvil.held = ItemStack.EMPTY;
            anvil.setChanged();
            state(level, pos, false, false);
            sound(level, pos, SoundEvents.ITEM_BREAK.value(), 0.8f);
            return Step.no("anvil.shattered");
        }
        if (work.hotBlows() < need.get().blows()) {
            anvil.held.set(ForgeContent.piece(), piece.with(work, piece.quality()));
            anvil.setChanged();
            return hot ? Step.yes("anvil.blow", work.hotBlows(), need.get().blows())
                    : Step.no("anvil.cold_blow", work.coldBlows());
        }
        var material = armoury.material(piece.material());
        String quality = material.map(metal -> rules.quality(work, metal, Forging.edged(part.get()))).orElse("common");
        var made = MetalItem.stack(ForgeContent.item(ForgeContent.PART), piece.with(work, quality));
        MetalItem.heat(made, MetalItem.temperature(anvil.held, now), now);
        anvil.held = made;
        anvil.setChanged();
        sound(level, pos, SoundEvents.ANVIL_USE, 1.2f);
        return Step.yes("anvil.forged", Component.translatable("citymustgrow.weapon.part." + piece.part()));
    }

    // ---- the quench tub and the grindstone -----------------------------------------------------

    /** Fills a quench tub with water. */
    public static Step fill(ServerLevel level, BlockPos pos) {
        if (!is(level, pos, Station.QUENCH_TUB)) {
            return Step.no("not_here");
        }
        if (holding(level, pos)) {
            return Step.no("tub.full");
        }
        state(level, pos, false, true);
        sound(level, pos, SoundEvents.BUCKET_EMPTY, 1f);
        return Step.yes("tub.filled");
    }

    /**
     * Plunges a forged part in the tub: {@code part} is changed in place. Its heat at this moment
     * decides the hardening (red: right; white: too hot; no longer red: too soft); a cold part is
     * left as it is, to be heated again.
     */
    public static Step quench(ServerLevel level, BlockPos pos, ItemStack part) {
        if (!is(level, pos, Station.QUENCH_TUB)) {
            return Step.no("not_here");
        }
        if (!holding(level, pos)) {
            return Step.no("tub.dry");
        }
        var piece = MetalItem.piece(part);
        if (!metalPart(part)) {
            return Step.no(MetalItem.is(part, ForgeContent.WORKPIECE) || MetalItem.is(part, ForgeContent.BLOOM) ? "tub.unshaped" : "tub.not_part");
        }
        var work = piece.work();
        if (work.quench() != Forging.Quench.NONE) {
            return Step.no("tub.already");
        }
        long now = level.getGameTime();
        var how = Forging.Quench.at(MetalItem.band(part, now));
        if (how == Forging.Quench.NONE) {
            return Step.no("tub.cold");
        }
        part.set(ForgeContent.piece(), piece.with(work.quenched(how), requality(piece, work.quenched(how))));
        MetalItem.heat(part, 0, now);
        sound(level, pos, SoundEvents.FIRE_EXTINGUISH, 1f);
        puff(level, pos, ParticleTypes.CLOUD, 12, 0.8);
        var after = MetalItem.piece(part);
        return new Step(how == Forging.Quench.RIGHT, "citymustgrow.forge.tub." + (after.quality().equals("cracked") ? "cracked" : how.key()),
                List.of(), ItemStack.EMPTY);
    }

    /**
     * One pass of a bladed part on the grindstone: {@code part} is changed in place. A few passes
     * give a keen edge; more grind it thin, which costs quality. {@code who} may be nobody.
     */
    public static Step grind(ServerLevel level, BlockPos pos, ItemStack part, LivingEntity who) {
        if (!is(level, pos, Station.GRINDSTONE)) {
            return Step.no("not_here");
        }
        var piece = MetalItem.piece(part);
        var known = piece == null ? Optional.<Part>empty() : Armouries.current().part(piece.part());
        if (!metalPart(part) || known.filter(Forging::edged).isEmpty()) {
            return Step.no("grind.not_edged");
        }
        if (MetalItem.band(part, level.getGameTime()) != Heat.Band.COLD) {
            return Step.no("grind.hot");
        }
        var work = piece.work().ground();
        part.set(ForgeContent.piece(), piece.with(work, requality(piece, work)));
        sound(level, pos, SoundEvents.GRINDSTONE_USE, 1f + 0.03f * work.grinding());
        puff(level, pos, ParticleTypes.CRIT, 3, 0.9);
        var edge = ForgeRules.current().edge(work.grinding());
        return new Step(edge != Forging.Edge.THIN, "citymustgrow.forge.grind." + edge.key(), List.of(work.grinding()), ItemStack.EMPTY);
    }

    private static String requality(Piece piece, Forging.Work work) {
        var armoury = Armouries.current();
        var part = armoury.part(piece.part());
        var material = armoury.material(piece.material());
        if (part.isEmpty() || material.isEmpty()) {
            return piece.quality();
        }
        return ForgeRules.current().quality(work, material.get(), Forging.edged(part.get()));
    }

    // ---- the armourer's bench ------------------------------------------------------------------

    /** What the bench makes of the parts laid on it. */
    public record Assembly(Optional<ItemStack> weapon, Optional<WeaponRecipe> recipe, Optional<WeaponStats> stats,
                           List<Refusal> refusals, List<String> families, String family) {
    }

    /** The slot a part stack goes in on the bench, if it is a part the armoury knows. */
    public static Optional<Slot> slot(ItemStack stack) {
        var piece = MetalItem.piece(stack);
        if (piece == null || !MetalItem.is(stack, ForgeContent.PART)) {
            return Optional.empty();
        }
        return Armouries.current().part(piece.part()).map(Part::slot);
    }

    /**
     * Assembles the parts (one stack per slot, in {@link Slot} order, empty where there is none)
     * into a weapon of the family they fit; {@code choice} turns among the families the head fits,
     * those that make a weapon first. The weapon's metal is its head's; its quality comes from its
     * parts' ({@link Forging#assembled}). When it is refused, {@code refusals} says why.
     */
    public static Assembly assemble(List<ItemStack> parts, int choice, String maker, long variation) {
        return assemble(parts, choice, maker, variation, com.devscafe.citymustgrow.core.apprentice.Rank.NONE);
    }

    /**
     * The same at the bench of a smith of {@code rank}: the fittings that are not forged (grip,
     * shaft) come out as well as that rank fits them ({@code SmithsCraft#fittings}), never worse
     * than they were made. Someone who is no smith gets them as they are.
     */
    public static Assembly assemble(List<ItemStack> parts, int choice, String maker, long variation,
                                    com.devscafe.citymustgrow.core.apprentice.Rank rank) {
        var armoury = Armouries.current();
        var ids = new EnumMap<Slot, String>(Slot.class);
        var qualities = new EnumMap<Slot, String>(Slot.class);
        String material = "";
        for (var slot : Slot.values()) {
            var stack = slot.ordinal() < parts.size() ? parts.get(slot.ordinal()) : ItemStack.EMPTY;
            var piece = MetalItem.piece(stack);
            if (piece != null && slot(stack).filter(slot::equals).isPresent()) {
                ids.put(slot, piece.part());
                boolean forged = armoury.part(piece.part()).filter(ForgeRules.current()::forgeable).isPresent();
                qualities.put(slot, forged ? piece.quality()
                        : com.devscafe.citymustgrow.core.apprentice.SmithsCraft.fitted(piece.quality(), rank));
                if (slot == Slot.HEAD) {
                    material = piece.material();
                }
            }
        }
        if (ids.isEmpty()) {
            return new Assembly(Optional.empty(), Optional.empty(), Optional.empty(), List.of(), List.of(), "");
        }
        var head = armoury.part(ids.getOrDefault(Slot.HEAD, ""));
        if (head.isEmpty()) {
            return new Assembly(Optional.empty(), Optional.empty(), Optional.empty(),
                    List.of(new Refusal(Refusal.Reason.MISSING_PART, "head")), List.of(), "");
        }
        String quality = Forging.assembled(qualities);
        var good = new ArrayList<String>();
        var other = new ArrayList<String>();
        for (var family : armoury.families()) {
            if (head.get().fits(family.id())) {
                var recipe = new WeaponRecipe(family.id(), ids, material, quality, maker, variation);
                (armoury.refusals(recipe).isEmpty() ? good : other).add(family.id());
            }
        }
        good.addAll(other);
        if (good.isEmpty()) {
            return new Assembly(Optional.empty(), Optional.empty(), Optional.empty(),
                    List.of(new Refusal(Refusal.Reason.UNKNOWN_FAMILY, ids.get(Slot.HEAD))), List.of(), "");
        }
        String family = good.get(Math.floorMod(choice, good.size()));
        var recipe = new WeaponRecipe(family, ids, material, quality, maker, variation);
        var refusals = armoury.refusals(recipe);
        if (!refusals.isEmpty()) {
            return new Assembly(Optional.empty(), Optional.of(recipe), Optional.empty(), refusals, good, family);
        }
        return new Assembly(WeaponItem.stack(armoury, recipe), Optional.of(recipe), armoury.stats(recipe), List.of(), good, family);
    }

    // ---- the player's clicks -------------------------------------------------------------------

    /**
     * What a use of {@code station} with {@code stack} in the main hand does: the click mapping of
     * the decision record's phase 2 notes. Returns the step taken, or null when the station opened
     * a screen instead.
     */
    public static Step use(Station station, ServerLevel level, BlockPos pos, ServerPlayer player, ItemStack stack) {
        var step = used(station, level, pos, player, stack);
        if (step != null) {
            var anvil = station == Station.ANVIL ? entity(level, pos, Station.ANVIL) : null;
            watch.done(player, station, step, !step.given().isEmpty() ? step.given() : anvil != null ? anvil.held : stack);
        }
        return step;
    }

    private static Step used(Station station, ServerLevel level, BlockPos pos, ServerPlayer player, ItemStack stack) {
        boolean bare = stack.isEmpty();
        boolean tongs = MetalItem.is(stack, ForgeContent.TONGS);
        return switch (station) {
            case BLOOMERY -> {
                if (stack.is(Items.FLINT_AND_STEEL)) {
                    yield wear(light(level, pos), stack, player);
                }
                if (ore(stack) || fuel(stack)) {
                    yield load(level, pos, stack);
                }
                if (holding(level, pos) && (bare || tongs)) {
                    var blooms = collect(level, pos);
                    blooms.forEach(bloom -> hand(level, player, bloom));
                    yield Step.yes("bloomery.collected", blooms.size(),
                            Component.translatable("citymustgrow.weapon.material." + MetalItem.piece(blooms.get(0)).material()))
                            .giving(blooms.get(0).copy());
                }
                yield bare ? pump(level, pos) : Step.no("bloomery.help");
            }
            case FORGE -> {
                if (stack.is(Items.FLINT_AND_STEEL)) {
                    yield wear(light(level, pos), stack, player);
                }
                if (fuel(stack)) {
                    yield stoke(level, pos, stack);
                }
                if (bare || tongs) {
                    var step = take(level, pos);
                    if (step.done()) {
                        hand(level, player, step.given());
                    }
                    yield step;
                }
                yield place(level, pos, stack);
            }
            case ANVIL -> {
                if (MetalItem.is(stack, ForgeContent.HAMMER)) {
                    yield strike(level, pos, player, stack);
                }
                if (tongs || (bare && player.isShiftKeyDown())) {
                    yield template(level, pos, false);
                }
                if (bare) {
                    var step = take(level, pos);
                    if (step.done()) {
                        hand(level, player, step.given());
                    }
                    yield step;
                }
                yield place(level, pos, stack);
            }
            case QUENCH_TUB -> {
                if (stack.is(Items.WATER_BUCKET)) {
                    var step = fill(level, pos);
                    if (step.done() && !player.getAbilities().instabuild) {
                        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
                    }
                    yield step;
                }
                yield quench(level, pos, stack);
            }
            case GRINDSTONE -> grind(level, pos, stack, player);
            case BENCH -> {
                BenchMenus.open(player, level, pos);
                yield null;
            }
        };
    }

    private static Step wear(Step step, ItemStack tool, ServerPlayer player) {
        if (step.done()) {
            tool.hurtAndBreak(1, player, net.minecraft.world.InteractionHand.MAIN_HAND);
        }
        return step;
    }

    /** Hands a piece to a player: with tongs on them the tongs wear, without them hot metal burns the hand. */
    public static void hand(ServerLevel level, ServerPlayer player, ItemStack piece) {
        if (MetalItem.band(piece, level.getGameTime()).workable() && !player.getAbilities().invulnerable) {
            var tongs = MetalItem.tongs(player);
            if (tongs.isEmpty()) {
                player.hurtServer(level, level.damageSources().hotFloor(), 2f);
                player.displayClientMessage(Component.translatable("citymustgrow.forge.burnt"), false);
                watch.burnt(player);
            } else {
                tongs.hurtAndBreak(1, level, player, broken -> { });
            }
        }
        if (player.getMainHandItem().isEmpty()) {
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, piece);
        } else {
            player.getInventory().placeItemBackInInventory(piece);
        }
    }
}
