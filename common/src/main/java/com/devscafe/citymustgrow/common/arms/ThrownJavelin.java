package com.devscafe.citymustgrow.common.arms;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A javelin in flight (decision armas-e-maos §2): it hits once for its damage, drops by the target
 * like a trident and waits to be picked up. Drawn as its item, the way thrown snowballs are.
 */
public final class ThrownJavelin extends AbstractArrow implements ItemSupplier {

    public static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "javelin"));
    private static final float DEFAULT_DAMAGE = 6f;
    private static final int TRACKING = 4;
    private static final int UPDATES = 20;
    private static final float SIZE = 0.5f;

    private static EntityType<ThrownJavelin> type;

    private float damage = DEFAULT_DAMAGE;
    private boolean dealtDamage;

    public ThrownJavelin(EntityType<? extends ThrownJavelin> entityType, Level level) {
        super(entityType, level);
    }

    /** A javelin {@code owner} throws, dealing {@code damage} where it hits. */
    public ThrownJavelin(Level level, LivingEntity owner, ItemStack javelin, float damage) {
        super(type(), owner, level, javelin, null);
        this.damage = damage;
    }

    /** The entity type, for the loader to register under {@link #KEY}. */
    public static EntityType<ThrownJavelin> create() {
        return EntityType.Builder.<ThrownJavelin>of(ThrownJavelin::new, MobCategory.MISC).noLootTable().sized(SIZE, SIZE)
                .clientTrackingRange(TRACKING).updateInterval(UPDATES).build(KEY);
    }

    public static void bind(EntityType<ThrownJavelin> registered) {
        type = registered;
    }

    public static EntityType<ThrownJavelin> type() {
        return Objects.requireNonNull(type, "citymustgrow:javelin is not registered yet");
    }

    public float damage() {
        return damage;
    }

    @Override
    public ItemStack getItem() {
        return getPickupItemStackOrigin();
    }

    @Override
    public ItemStack getWeaponItem() {
        return getPickupItemStackOrigin();
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return new ItemStack(WeaponItems.get("javelin"));
    }

    @Override
    protected @Nullable EntityHitResult findHitEntity(Vec3 from, Vec3 to) {
        return dealtDamage ? null : super.findHitEntity(from, to);
    }

    @Override
    protected Collection<EntityHitResult> findHitEntities(Vec3 from, Vec3 to) {
        var hit = findHitEntity(from, to);
        return hit == null ? List.of() : List.of(hit);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        var target = result.getEntity();
        var owner = getOwner();
        var source = damageSources().trident(this, owner == null ? this : owner);
        dealtDamage = true;
        if (level() instanceof ServerLevel server && target.hurtServer(server, source, damage) && target instanceof LivingEntity living) {
            doKnockback(living, source);
            doPostHurtEffects(living);
        }
        deflect(ProjectileDeflection.REVERSE, target, this.owner, false);
        setDeltaMovement(getDeltaMovement().multiply(0.02, 0.2, 0.02));
        playSound(SoundEvents.TRIDENT_HIT, 1f, 1.2f);
    }

    @Override
    protected SoundEvent getDefaultHitGroundSoundEvent() {
        return SoundEvents.TRIDENT_HIT_GROUND;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        dealtDamage = input.getBooleanOr("DealtDamage", false);
        damage = input.getFloatOr("JavelinDamage", DEFAULT_DAMAGE);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("DealtDamage", dealtDamage);
        output.putFloat("JavelinDamage", damage);
    }
}
