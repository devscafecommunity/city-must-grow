package com.devscafe.citymustgrow.common.weapon;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.core.weapon.Slot;
import com.devscafe.citymustgrow.core.weapon.WeaponRecipe;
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
 * The data component {@code citymustgrow:weapon}: the recipe a weapon's stack carries (decision
 * forja-e-armas, section 2), saved with the stack and sent to clients.
 */
public final class WeaponComponent {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "weapon");
    public static final ResourceKey<DataComponentType<?>> KEY = ResourceKey.create(Registries.DATA_COMPONENT_TYPE, ID);

    public static final Codec<WeaponRecipe> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("family").forGetter(WeaponRecipe::family),
            Codec.STRING.optionalFieldOf("head", "").forGetter(recipe -> recipe.partOrNone(Slot.HEAD)),
            Codec.STRING.optionalFieldOf("guard", "").forGetter(recipe -> recipe.partOrNone(Slot.GUARD)),
            Codec.STRING.optionalFieldOf("grip", "").forGetter(recipe -> recipe.partOrNone(Slot.GRIP)),
            Codec.STRING.optionalFieldOf("pommel", "").forGetter(recipe -> recipe.partOrNone(Slot.POMMEL)),
            Codec.STRING.fieldOf("material").forGetter(WeaponRecipe::material),
            Codec.STRING.fieldOf("quality").forGetter(WeaponRecipe::quality),
            Codec.STRING.optionalFieldOf("maker", "").forGetter(WeaponRecipe::maker),
            Codec.LONG.optionalFieldOf("variation", 0L).forGetter(WeaponRecipe::variation)
    ).apply(instance, WeaponRecipe::of));

    public static final StreamCodec<RegistryFriendlyByteBuf, WeaponRecipe> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, WeaponRecipe::family,
            ByteBufCodecs.STRING_UTF8, recipe -> recipe.partOrNone(Slot.HEAD),
            ByteBufCodecs.STRING_UTF8, recipe -> recipe.partOrNone(Slot.GUARD),
            ByteBufCodecs.STRING_UTF8, recipe -> recipe.partOrNone(Slot.GRIP),
            ByteBufCodecs.STRING_UTF8, recipe -> recipe.partOrNone(Slot.POMMEL),
            ByteBufCodecs.STRING_UTF8, WeaponRecipe::material,
            ByteBufCodecs.STRING_UTF8, WeaponRecipe::quality,
            ByteBufCodecs.STRING_UTF8, WeaponRecipe::maker,
            ByteBufCodecs.VAR_LONG, WeaponRecipe::variation,
            WeaponRecipe::of);

    private static DataComponentType<WeaponRecipe> type;

    private WeaponComponent() {
    }

    /** A new component type, for the loader to register under {@link #KEY}. */
    public static DataComponentType<WeaponRecipe> create() {
        return DataComponentType.<WeaponRecipe>builder().persistent(CODEC).networkSynchronized(STREAM_CODEC).build();
    }

    public static void bind(DataComponentType<WeaponRecipe> registered) {
        type = registered;
    }

    public static DataComponentType<WeaponRecipe> get() {
        if (type == null) {
            throw new IllegalStateException("the weapon component is not registered yet");
        }
        return type;
    }
}
