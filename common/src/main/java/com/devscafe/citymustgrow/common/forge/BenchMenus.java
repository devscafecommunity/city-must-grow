package com.devscafe.citymustgrow.common.forge;

import com.devscafe.citymustgrow.core.weapon.Refusal;
import com.devscafe.citymustgrow.protocol.ArmourersBenchMenu;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** The armourer's bench's server side: what the menu asks to know what the parts on it make. */
public final class BenchMenus {

    /** The bench every menu opened on a server works with. */
    public static final ArmourersBenchMenu.Bench BENCH = new ArmourersBenchMenu.Bench() {
        @Override
        public int slotOf(ItemStack stack) {
            return Stations.slot(stack).map(Enum::ordinal).orElse(-1);
        }

        @Override
        public ArmourersBenchMenu.Outcome assemble(List<ItemStack> parts, int choice, Player player, long seed) {
            var rank = player instanceof ServerPlayer smith ? com.devscafe.citymustgrow.common.apprentice.Apprentices.smith(smith)
                    : com.devscafe.citymustgrow.core.apprentice.Rank.NONE;
            return outcome(Stations.assemble(parts, choice, player.getGameProfile().name(), seed, rank));
        }

        @Override
        public void taken(Player taker, ItemStack weapon) {
            if (taker instanceof ServerPlayer smith) {
                Stations.watch().assembled(smith, weapon);
            }
        }
    };

    private BenchMenus() {
    }

    public static void open(ServerPlayer player, ServerLevel level, BlockPos pos) {
        player.openMenu(new SimpleMenuProvider((id, inventory, opener) -> new ArmourersBenchMenu(id, inventory, BENCH),
                Component.translatable("block.citymustgrow.armourers_bench")));
    }

    /** An assembly as the menu's data: the refusals as bits in the order of {@link ArmourersBenchMenu#REASONS}. */
    public static ArmourersBenchMenu.Outcome outcome(Stations.Assembly assembly) {
        int refusals = 0;
        for (var refusal : assembly.refusals()) {
            refusals |= 1 << bit(refusal.reason());
        }
        if (assembly.stats().isEmpty() || assembly.weapon().isEmpty()) {
            return new ArmourersBenchMenu.Outcome(ItemStack.EMPTY, refusals, 0, 0, 0, 0, 0, 0, 0, assembly.families().size());
        }
        var stats = assembly.stats().get();
        return new ArmourersBenchMenu.Outcome(assembly.weapon().get(), refusals, (int) Math.round(stats.attackDamage() * 10),
                (int) Math.round(stats.attackSpeed() * 100), (int) Math.round(stats.reach() * 100), stats.massGrams() / 10,
                stats.lengthCm(), (int) Math.round(stats.balanceCm() * 10), Math.min(Short.MAX_VALUE, stats.durability()),
                assembly.families().size());
    }

    /** The bit of a reason: its place in {@link ArmourersBenchMenu#REASONS}. */
    public static int bit(Refusal.Reason reason) {
        return ArmourersBenchMenu.REASONS.indexOf(reason.name().toLowerCase(Locale.ROOT));
    }
}
