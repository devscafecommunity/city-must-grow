package com.devscafe.citymustgrow.common.weapon;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.core.bow.BowArming;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/**
 * The data component {@code citymustgrow:bow}: the stave, string and quality a bow's stack carries
 * (decision arco-e-flecheiro, section 8), saved with the stack and sent to clients. A stack with
 * none (a bare {@code /give}, an old save) falls back to its registered item's own baseline, the
 * wood alone, as phase 1 shipped it.
 */
public final class BowComponent {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "bow");
    public static final ResourceKey<DataComponentType<?>> KEY = ResourceKey.create(Registries.DATA_COMPONENT_TYPE, ID);

    public static final Codec<BowArming> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("wood").forGetter(BowArming::wood),
            Codec.STRING.fieldOf("string").forGetter(BowArming::string),
            Codec.STRING.fieldOf("quality").forGetter(BowArming::quality)
    ).apply(instance, BowArming::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, BowArming> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, BowArming::wood,
            ByteBufCodecs.STRING_UTF8, BowArming::string,
            ByteBufCodecs.STRING_UTF8, BowArming::quality,
            BowArming::new);

    private static DataComponentType<BowArming> type;

    private BowComponent() {
    }

    /** A new component type, for the loader to register under {@link #KEY}. */
    public static DataComponentType<BowArming> create() {
        return DataComponentType.<BowArming>builder().persistent(CODEC).networkSynchronized(STREAM_CODEC).build();
    }

    public static void bind(DataComponentType<BowArming> registered) {
        type = registered;
    }

    public static DataComponentType<BowArming> get() {
        if (type == null) {
            throw new IllegalStateException("the bow component is not registered yet");
        }
        return type;
    }
}
