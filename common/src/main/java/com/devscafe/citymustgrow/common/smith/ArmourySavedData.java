package com.devscafe.citymustgrow.common.smith;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.forge.Piece;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.common.weapon.WeaponComponent;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.weapon.WeaponRecipe;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The villages' armouries (decision {@code forja-e-armas} §5, §7), {@code data/citymustgrow_armoury.dat}
 * per dimension. The stock counts goods by id and cannot tell one weapon from another, so finished
 * weapons are kept here, each as its recipe; and each smith's job in hand, so a piece half made when
 * night falls or the smith's body unloads is neither made twice nor lost. A world from before it
 * starts with empty armouries; entries that no longer parse are skipped.
 */
public final class ArmourySavedData extends SavedData {

    /** A finished weapon in a village's armoury. */
    public record Kept(VillageId village, WeaponRecipe weapon) {

        static final Codec<Kept> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                VillageCodecs.VILLAGE_ID.fieldOf("village").forGetter(Kept::village),
                WeaponComponent.CODEC.fieldOf("weapon").forGetter(Kept::weapon)
        ).apply(instance, Kept::new));
    }

    /**
     * A smith's job: the weapon it set out to make (paid for already), where it is in the process, and
     * the piece while it is in the smith's hands (on the forge or the anvil the station keeps it).
     */
    public record Job(UUID smith, VillageId village, WeaponRecipe plan, String stage, Optional<Piece> piece) {

        static final Codec<Job> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.STRING_CODEC.fieldOf("smith").forGetter(Job::smith),
                VillageCodecs.VILLAGE_ID.fieldOf("village").forGetter(Job::village),
                WeaponComponent.CODEC.fieldOf("plan").forGetter(Job::plan),
                Codec.STRING.lenientOptionalFieldOf("stage", "heat").forGetter(Job::stage),
                Piece.CODEC.lenientOptionalFieldOf("piece").forGetter(Job::piece)
        ).apply(instance, Job::new));

        public Job at(String next, Optional<Piece> inHand) {
            return new Job(smith, village, plan, next, inHand);
        }
    }

    public static final Codec<ArmourySavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            LenientCodecs.skipping(Kept.CODEC, "armoury weapon").lenientOptionalFieldOf("weapons", List.of())
                    .forGetter(data -> List.copyOf(data.weapons)),
            LenientCodecs.skipping(Job.CODEC, "smith's job").lenientOptionalFieldOf("jobs", List.of())
                    .forGetter(data -> List.copyOf(data.jobs.values()))
    ).apply(instance, ArmourySavedData::new));

    public static final SavedDataType<ArmourySavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_armoury", ArmourySavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final ArrayList<Kept> weapons = new ArrayList<>();
    private final TreeMap<UUID, Job> jobs = new TreeMap<>();

    public ArmourySavedData() {
    }

    private ArmourySavedData(List<Kept> weapons, List<Job> jobs) {
        this.weapons.addAll(weapons);
        jobs.forEach(job -> this.jobs.put(job.smith(), job));
    }

    public static ArmourySavedData of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    /** The village's finished weapons, the oldest first. */
    public List<WeaponRecipe> weapons(VillageId village) {
        return weapons.stream().filter(kept -> kept.village().equals(village)).map(Kept::weapon).toList();
    }

    public void deliver(VillageId village, WeaponRecipe weapon) {
        weapons.add(new Kept(village, weapon));
        setDirty();
    }

    /** Takes {@code weapon} out of the village's armoury; false if it is not there. */
    public boolean take(VillageId village, WeaponRecipe weapon) {
        boolean taken = weapons.remove(new Kept(village, weapon));
        if (taken) {
            setDirty();
        }
        return taken;
    }

    public Optional<Job> job(UUID smith) {
        return Optional.ofNullable(jobs.get(smith));
    }

    public void keep(Job job) {
        jobs.put(job.smith(), job);
        setDirty();
    }

    public void done(UUID smith) {
        if (jobs.remove(smith) != null) {
            setDirty();
        }
    }

    /** Forgets a village that is gone. */
    public void forget(VillageId village) {
        if (weapons.removeIf(kept -> kept.village().equals(village)) | jobs.values().removeIf(job -> job.village().equals(village))) {
            setDirty();
        }
    }
}
