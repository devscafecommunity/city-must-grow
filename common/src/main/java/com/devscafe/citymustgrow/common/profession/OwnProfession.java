package com.devscafe.citymustgrow.common.profession;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.api.ResourceId;
import com.google.common.collect.ImmutableSet;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The mod's own trades (decision {@code oficios-proprios}): real villager professions, each with a
 * workstation of the mod's own that is its job site (a point of interest no vanilla block has), so
 * {@code VillagerData}, the people's {@code Lodgings}, the census and the workshops' craftsmen work
 * with them as with vanilla's. What they sell is data ({@link OwnTrades}), what they make in the
 * village's economy too ({@code citymustgrow/chain}); the workshops that hold their workstations are
 * the {@code inn} and the {@code lodge} ({@link com.devscafe.citymustgrow.core.structure.Workshop}).
 *
 * <p>Each loader builds the blocks, items, points of interest and professions inside its own
 * registration window, under the keys here, and {@link #bind binds} the blocks.
 */
public enum OwnProfession implements StringRepresentable {
    /** Bakes the village's wheat into bread, at the inn. */
    BAKER("baker", "bakers_oven", () -> Blocks.BRICKS, box(0, 0, 0, 16, 15, 16),
            () -> SoundEvents.VILLAGER_WORK_BUTCHER),
    /** Keeps the inn: its cask, its kitchen and the talk of the road. */
    INNKEEPER("innkeeper", "ale_cask", () -> Blocks.BARREL, box(0, 0, 1, 16, 14, 15),
            () -> SoundEvents.VILLAGER_WORK_FISHERMAN),
    /** Sings at the inn: songs, news from afar, the village's tales. */
    BARD("bard", "music_stand", () -> Blocks.NOTE_BLOCK, box(3, 0, 3, 13, 16, 13),
            () -> SoundEvents.NOTE_BLOCK_FLUTE.value()),
    /** Hunts in the woods round the village: meat, hides and leather, for arrows. */
    HUNTER("hunter", "hunters_rack", () -> Blocks.FLETCHING_TABLE, box(0, 0, 6, 16, 16, 10),
            () -> SoundEvents.VILLAGER_WORK_FLETCHER),
    /** Keeps the skeps: honey and wax. */
    BEEKEEPER("beekeeper", "bee_skep", () -> Blocks.HAY_BLOCK, box(1, 0, 1, 15, 15, 15),
            () -> SoundEvents.VILLAGER_WORK_FARMER),
    /** Burns wood into charcoal, the forges' and the kitchens' fuel. */
    CHARCOAL_BURNER("charcoal_burner", "charcoal_kiln", () -> Blocks.MUD_BRICKS, Shapes.block(),
            () -> SoundEvents.VILLAGER_WORK_ARMORER),
    /** Deals in horses at the stables, and their saddles and armour (decision comercios). */
    HORSE_DEALER("horse_dealer", "saddle_rack", () -> Blocks.OAK_PLANKS, box(0, 0, 2, 16, 16, 14),
            () -> SoundEvents.HORSE_SADDLE.value());

    /** A box in sixteenths of a block, as {@code Block.box} (kept off the block class, so the enum loads without the game). */
    private static VoxelShape box(double x1, double y1, double z1, double x2, double y2, double z2) {
        return Shapes.box(x1 / 16, y1 / 16, z1 / 16, x2 / 16, y2 / 16, z2 / 16);
    }

    public static final StringRepresentable.EnumCodec<OwnProfession> CODEC = StringRepresentable.fromEnum(OwnProfession::values);

    private static final EnumMap<OwnProfession, Block> BOUND = new EnumMap<>(OwnProfession.class);

    private final String path;
    private final String station;
    private final Supplier<Block> like;
    private final VoxelShape shape;
    private final Supplier<SoundEvent> sound;

    OwnProfession(String path, String station, Supplier<Block> like, VoxelShape shape, Supplier<SoundEvent> sound) {
        this.path = path;
        this.station = station;
        this.like = like;
        this.shape = shape;
        this.sound = sound;
    }

    @Override
    public String getSerializedName() {
        return path;
    }

    /** Its name: the profession's id path, the outfit its people wear, its words' key. */
    public String path() {
        return path;
    }

    /** The profession's id, as the mod's systems name trades ({@code citymustgrow:baker}). */
    public ResourceId id() {
        return ResourceId.of(CityMustGrowApi.MOD_ID, path);
    }

    /** Its workstation block's id path ({@code bakers_oven}). */
    public String station() {
        return station;
    }

    public Identifier stationId() {
        return Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, station);
    }

    public ResourceKey<Block> blockKey() {
        return ResourceKey.create(Registries.BLOCK, stationId());
    }

    public ResourceKey<Item> itemKey() {
        return ResourceKey.create(Registries.ITEM, stationId());
    }

    /** Its job site, named after the workstation (as the trading desk's). */
    public ResourceKey<PoiType> poiKey() {
        return ResourceKey.create(Registries.POINT_OF_INTEREST_TYPE, stationId());
    }

    public ResourceKey<VillagerProfession> professionKey() {
        return ResourceKey.create(Registries.VILLAGER_PROFESSION, Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, path));
    }

    /** The outfit someone of the trade wears ({@code ActorView.OUTFITS}). */
    public String outfit() {
        return path;
    }

    VoxelShape shape() {
        return shape;
    }

    public Block createBlock() {
        return new WorkstationBlock(BlockBehaviour.Properties.ofFullCopy(like.get()).noOcclusion().setId(blockKey()), this);
    }

    public Item createItem(Block block) {
        return new BlockItem(block, new Item.Properties().setId(itemKey()).useBlockDescriptionPrefix());
    }

    /** The job site: every state of the workstation, one worker to it, as a vanilla job site. */
    public PoiType createPoi(Block block) {
        return new PoiType(ImmutableSet.copyOf(block.getStateDefinition().getPossibleStates()), 1, 1);
    }

    /** The profession: works at its workstation and nowhere else; it wants nothing in particular. */
    public VillagerProfession createProfession() {
        var site = poiKey();
        return new VillagerProfession(Component.translatable("entity.citymustgrow.villager." + path),
                holder -> holder.is(site), holder -> holder.is(site), ImmutableSet.of(), ImmutableSet.of(), sound.get());
    }

    public void bind(Block registered) {
        synchronized (BOUND) {
            BOUND.put(this, registered);
        }
    }

    /** Its workstation block, once registered. */
    public Block block() {
        synchronized (BOUND) {
            return Objects.requireNonNull(BOUND.get(this), () -> "citymustgrow:" + station + " is not registered yet");
        }
    }

    public boolean bound() {
        synchronized (BOUND) {
            return BOUND.containsKey(this);
        }
    }

    /** The own profession of this id ({@code citymustgrow:baker}), if it is one. */
    public static Optional<OwnProfession> of(ResourceId id) {
        return id.namespace().equals(CityMustGrowApi.MOD_ID)
                ? Arrays.stream(values()).filter(own -> own.path.equals(id.path())).findFirst()
                : Optional.empty();
    }

    /** The own profession {@code profession} is, if it is one. */
    public static Optional<OwnProfession> of(Holder<VillagerProfession> profession) {
        return profession.unwrapKey().flatMap(key -> of(ResourceId.of(key.identifier().getNamespace(), key.identifier().getPath())));
    }
}
