package com.devscafe.citymustgrow.common.storehouse;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.port.StorehouseWorld;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * Village warehouse chests in a {@link ServerLevel}. A plain stack (no custom data) is village
 * goods; stacks with custom data (named, enchanted, damaged...) are never touched, so a player's
 * own items are never rewritten or lost. Chests are only built near a player (the village center
 * is entity-ticking) and only when {@code mob_griefing} is on.
 */
public final class LevelStorehouse implements StorehouseWorld {

    /** Candidate chest spots around the center, nearest ring first, deterministic order. */
    private static final List<BlockPos> SPOT_OFFSETS = List.of(
            new BlockPos(2, 0, 0), new BlockPos(-2, 0, 0), new BlockPos(0, 0, 2), new BlockPos(0, 0, -2),
            new BlockPos(2, 0, 2), new BlockPos(-2, 0, 2), new BlockPos(2, 0, -2), new BlockPos(-2, 0, -2),
            new BlockPos(3, 0, 0), new BlockPos(-3, 0, 0), new BlockPos(0, 0, 3), new BlockPos(0, 0, -3));
    private static final int SPOT_HEIGHT_RANGE = 2;

    private final ServerLevel level;

    public LevelStorehouse(ServerLevel level) {
        this.level = level;
    }

    @Override
    public Optional<Position> findChestSpot(Position center) {
        var centerPos = toBlockPos(center);
        if (!level.isPositionEntityTicking(centerPos)) {
            return Optional.empty();
        }
        return SPOT_OFFSETS.stream()
                .flatMap(offset -> IntStream.rangeClosed(-SPOT_HEIGHT_RANGE, SPOT_HEIGHT_RANGE)
                        .mapToObj(dy -> centerPos.offset(offset).above(dy)))
                .filter(this::canHoldChest)
                .findFirst()
                .map(SettlementScanner::position);
    }

    @Override
    public boolean placeChest(Position at) {
        var pos = toBlockPos(at);
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING) || !canHoldChest(pos)) {
            return false;
        }
        return level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
    }

    @Override
    public Observation observe(Position chestPosition) {
        var pos = toBlockPos(chestPosition);
        if (!level.isLoaded(pos)) {
            return new Unloaded();
        }
        if (!(level.getBlockEntity(pos) instanceof ChestBlockEntity chest)) {
            return new Missing();
        }
        if (ChestBlockEntity.getOpenCount(level, pos) > 0) {
            return new InUse(usersOf(chest));
        }
        var goods = new HashMap<ResourceId, Long>();
        int slots = 0;
        for (int slot = 0; slot < chest.getContainerSize(); slot++) {
            var stack = chest.getItem(slot);
            if (isVillageSlot(stack)) {
                slots++;
                if (!stack.isEmpty()) {
                    goods.merge(itemId(stack.getItem()), (long) stack.getCount(), Long::sum);
                }
            }
        }
        return new Present(goods, slots);
    }

    /** Players whose open screen is this chest (alone, or as half of a double chest). */
    private Set<UUID> usersOf(ChestBlockEntity chest) {
        return level.players().stream()
                .filter(player -> player.containerMenu instanceof ChestMenu menu
                        && (menu.getContainer() == chest
                        || menu.getContainer() instanceof CompoundContainer both && both.contains(chest)))
                .map(Player::getUUID)
                .collect(Collectors.toSet());
    }

    @Override
    public void show(Position chestPosition, Map<ResourceId, Long> display) {
        if (!(level.getBlockEntity(toBlockPos(chestPosition)) instanceof ChestBlockEntity chest)) {
            return;
        }
        var villageSlots = IntStream.range(0, chest.getContainerSize())
                .filter(slot -> isVillageSlot(chest.getItem(slot)))
                .boxed()
                .toList();
        villageSlots.forEach(slot -> chest.setItem(slot, ItemStack.EMPTY));
        var freeSlots = villageSlots.iterator();
        display.forEach((id, amount) -> item(id).ifPresent(item -> {
            long left = amount;
            while (left > 0 && freeSlots.hasNext()) {
                int count = (int) Math.min(left, item.getDefaultMaxStackSize());
                chest.setItem(freeSlots.next(), new ItemStack(item, count));
                left -= count;
            }
        }));
        chest.setChanged();
    }

    @Override
    public boolean isLog(ResourceId id) {
        return item(id).map(item -> new ItemStack(item).is(ItemTags.LOGS)).orElse(false);
    }

    @Override
    public int stackSize(ResourceId id) {
        return item(id).map(Item::getDefaultMaxStackSize).orElse(0);
    }

    private boolean canHoldChest(BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()
                && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    /** Empty slots and plain stacks belong to the village; anything with custom data does not. */
    private static boolean isVillageSlot(ItemStack stack) {
        return stack.isEmpty() || stack.getComponentsPatch().isEmpty();
    }

    private static Optional<Item> item(ResourceId id) {
        var key = Identifier.tryBuild(id.namespace(), id.path());
        return Optional.ofNullable(key)
                .flatMap(BuiltInRegistries.ITEM::getOptional)
                .filter(item -> item != Items.AIR);
    }

    private static ResourceId itemId(Item item) {
        var key = BuiltInRegistries.ITEM.getKey(item);
        return ResourceId.of(key.getNamespace(), key.getPath());
    }

    private static BlockPos toBlockPos(Position position) {
        return new BlockPos(position.x(), position.y(), position.z());
    }
}
