package com.devscafe.citymustgrow.common.actor;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.protocol.ActorView;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * The mod's own actor ({@code citymustgrow:actor}): one generic humanoid with a villager's head
 * whose role comes from its {@link Persona} (guard, builder, settler, escort, envoy).
 *
 * <p>Deliberately not a {@code Villager} nor an {@code Enemy}: it never counts as population, claims
 * no bed or workstation, does not breed or trade, iron golems leave it alone and villagers do not
 * panic at it, all without hooks. It runs a handful of vanilla goals instead of a {@code Brain}.
 * It opens the doors on its way and shuts them behind it, as a villager does: the bunks of the
 * garrison, a bed at home and a hostile inside a house are all behind one.
 * Combatants fight hostiles with the plain mob melee (held weapon's damage, knockback, swing
 * animation); creepers are never engaged, like iron golems do.
 */
public final class Actor extends PathfinderMob implements ActorView, RangedAttackMob {

    private static final EntityDataAccessor<String> OUTFIT =
            SynchedEntityData.defineId(Actor.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> CLOTHES_COLOR =
            SynchedEntityData.defineId(Actor.class, EntityDataSerializers.INT);
    /** How much a path avoids the blocks next to water (vanilla default: 8, the same as no penalty for most mobs: 0). */
    private static final float WATER_BORDER_MALUS = 8.0F;
    /** About one ambient particle burst every five seconds. */
    private static final int PARTICLE_CHANCE = 100;
    /** Arrow inaccuracy, as a skeleton on normal difficulty. */
    private static final float ARROW_SPREAD = 6;
    /** The shield goes up for a target this close... */
    private static final double SHIELD_UP_RANGE = 8;
    /** ...and down to strike one this close. */
    private static final double STRIKE_RANGE = 2.5;

    private Optional<ResourceId> persona = Optional.empty();
    /** The village this actor serves (a hired guard, a merchant), if any. */
    private Optional<VillageId> village = Optional.empty();
    private boolean combatant;
    private Optional<ParticleOptions> ambientParticle = Optional.empty();
    /** A passing figure (a caravaneer on the road): never saved with the world, the network owns it. */
    private boolean ephemeral;
    /** Game time until which the actor follows orders instead of strolling (transient). */
    private long ordersUntil = Long.MIN_VALUE;
    private long groundUntil = Long.MIN_VALUE;
    /** What it was as a villager before it took up its office (its trade), to go back to it. */
    private Optional<VillagerLife> formerLife = Optional.empty();

    public Actor(EntityType<? extends Actor> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        keepOutOfWater(this);
        getNavigation().setCanOpenDoors(true);
    }

    /**
     * Paths never go through water and keep off its edge (second playtest: guards and golems
     * walked into rivers and were stuck there). A mob already in water still swims out.
     */
    public static void keepOutOfWater(PathfinderMob mob) {
        mob.setPathfindingMalus(PathType.WATER, -1.0F);
        mob.setPathfindingMalus(PathType.WATER_BORDER, WATER_BORDER_MALUS);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, PersonaFiles.DEFAULT_MAX_HEALTH)
                .add(Attributes.ATTACK_DAMAGE, PersonaFiles.DEFAULT_ATTACK_DAMAGE)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 24);
    }

    /** Takes on the persona: name, clothes, equipment (never dropped), scale and strength. */
    public void applyPersona(Persona persona) {
        this.persona = Optional.of(persona.id());
        this.combatant = persona.combatant();
        this.ambientParticle = persona.ambientParticle();
        entityData.set(CLOTHES_COLOR, persona.clothesColor());
        entityData.set(OUTFIT, ActorView.outfitOf(persona.id().path()));
        setCustomName(Component.translatable(persona.nameKey()));
        setCustomNameVisible(true);
        for (var slot : EquipmentSlot.values()) {
            var item = persona.equipment().get(slot);
            var stack = item == null ? ItemStack.EMPTY : new ItemStack(item);
            if (slot == EquipmentSlot.HEAD && persona.insignia().isPresent() && stack.is(net.minecraft.tags.ItemTags.DYEABLE)) {
                stack.set(net.minecraft.core.component.DataComponents.DYED_COLOR,
                        new net.minecraft.world.item.component.DyedItemColor(persona.insignia().get() & 0xFFFFFF));
            }
            setItemSlot(slot, stack);
            setDropChance(slot, 0);
        }
        setBase(Attributes.SCALE, persona.scale());
        setBase(Attributes.MAX_HEALTH, persona.maxHealth());
        setBase(Attributes.ATTACK_DAMAGE, persona.attackDamage());
        setHealth(getMaxHealth());
    }

    /** A new actor of this persona at {@code pos}, already in the world. */
    public static Actor spawn(ServerLevel level, Persona persona, BlockPos pos) {
        var actor = new Actor(ActorType.get(), level);
        actor.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
        actor.applyPersona(persona);
        level.addFreshEntity(actor);
        return actor;
    }

    /**
     * Shown as "<persona> of <village>" (R3.26), for actors a village hired. Kept by vanilla as the
     * custom name; a later {@link #applyPersona} resets it to the persona's name alone.
     */
    public void serve(VillageId village, String villageName, Persona persona) {
        this.village = Optional.of(village);
        setCustomName(Component.translatable("citymustgrow.actor.of_village", Component.translatable(persona.nameKey()),
                villageName));
    }

    /**
     * The defense gave this actor an order (move, hold, fight): it stops strolling on its own until
     * {@code until}, so the order is not undone between two defense steps (R3.31).
     */
    public void followOrdersUntil(long until) {
        ordersUntil = Math.max(ordersUntil, until);
    }

    /** Never saved with its chunk: something else (the caravan on the road) is the source of truth. */
    public void makeEphemeral() {
        ephemeral = true;
    }

    @Override
    public boolean shouldBeSaved() {
        return !ephemeral && super.shouldBeSaved();
    }

    /**
     * The defense posted this actor (an archer on a tower or on the wall): until {@code until} it
     * shoots what comes within range from where it stands or walks, and chases nothing.
     */
    public void holdGroundUntil(long until) {
        groundUntil = Math.max(groundUntil, until);
    }

    public boolean holdingGround() {
        return level().getGameTime() <= groundUntil;
    }

    public boolean underOrders() {
        return level().getGameTime() <= ordersUntil;
    }

    /**
     * The home only bounds its strolls. Under orders the defense decides how far it goes (its own
     * leash): vanilla melee drops a target outside the home every tick, which left a guard sent
     * after a zombie beyond it standing still in front of it (sixth playtest).
     */
    @Override
    public boolean isWithinHome(BlockPos pos) {
        return underOrders() || super.isWithinHome(pos);
    }

    @Override
    public boolean isWithinHome(Vec3 pos) {
        return underOrders() || super.isWithinHome(pos);
    }

    public Optional<VillageId> village() {
        return village;
    }

    /** The villager this actor was (its trade, what it learned, what it sells), kept to give back when it leaves its office. */
    public void rememberLife(VillagerLife life) {
        formerLife = Optional.of(life);
    }

    public Optional<VillagerLife> formerLife() {
        return formerLife;
    }

    public Optional<ResourceId> persona() {
        return persona;
    }

    public boolean combatant() {
        return combatant;
    }

    @Override
    public String outfit() {
        return entityData.get(OUTFIT);
    }

    @Override
    public int clothesColor() {
        return entityData.get(CLOTHES_COLOR);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CLOTHES_COLOR, ActorView.DEFAULT_CLOTHES_COLOR);
        builder.define(OUTFIT, ActorView.DEFAULT_OUTFIT);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        // Archers shoot (R3.29); everyone else fights hand to hand.
        goalSelector.addGoal(2, new ActorBowGoal(this));
        goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.0, true) {
            @Override
            public boolean canUse() {
                return !isHolding(Items.BOW) && super.canUse();
            }
        });
        // Strolls only off duty: under orders the defense decides where it walks.
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.6) {
            @Override
            public boolean canUse() {
                return !underOrders() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return !underOrders() && super.canContinueToUse();
            }
        });
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        // Only combatants pick fights; the others keep out of them, even when hit.
        targetSelector.addGoal(1, new HurtByTargetGoal(this) {
            @Override
            public boolean canUse() {
                // Guards never turn on a player (R3.7): a player who angers the village loses
                // its trade standing instead, and vanilla golems keep their own temper.
                return combatant && !(getLastHurtByMob() instanceof Player) && super.canUse();
            }
        });
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Mob.class, 5, true, false,
                (target, level) -> combatant && target instanceof Enemy && !(target instanceof Creeper)));
    }

    /** The hand holding the bow: the main hand unless only the off hand has one. */
    InteractionHand bowHand() {
        return getMainHandItem().is(Items.BOW) || !getOffhandItem().is(Items.BOW)
                ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
    }

    /** Arrows a village's fletcher made: an archer that draws its arrows from them looses twice as often. */
    public static final ResourceId ARROW = ResourceId.parse("minecraft:arrow");

    /**
     * Draws an arrow from its village's stock, if it has any (decision oficinas-vivas §2: the
     * fletcher's arrows are the watch's). Whether it did.
     */
    public boolean drawVillageArrow() {
        if (village.isEmpty() || !(level() instanceof ServerLevel server)) {
            return false;
        }
        var villages = server.getDataStorage().computeIfAbsent(com.devscafe.citymustgrow.common.persistence.VillagesSavedData.TYPE);
        return villages.find(village.get()).filter(home -> home.stockpile().amount(ARROW) >= 1).map(home -> {
            home.stockpile().withdrawUpTo(ARROW, 1);
            villages.save(home);
            return true;
        }).orElse(false);
    }

    /** A vanilla arrow loosed with the actor's own bow (power and enchantments of the item); never picked up. */
    @Override
    public void performRangedAttack(LivingEntity target, float power) {
        if (!(level() instanceof ServerLevel server)) {
            return;
        }
        var bow = getItemInHand(bowHand());
        var ammo = new ItemStack(Items.ARROW);
        AbstractArrow arrow = ProjectileUtil.getMobArrow(this, ammo, power, bow);
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        double dx = target.getX() - getX();
        double dy = target.getY(1.0 / 3.0) - arrow.getY();
        double dz = target.getZ() - getZ();
        double flat = Math.sqrt(dx * dx + dz * dz);
        Projectile.spawnProjectileUsingShoot(arrow, server, ammo, dx, dy + flat * 0.2, dz, 1.6f, ARROW_SPREAD);
        playSound(SoundEvents.SKELETON_SHOOT, 1.0f, 1.0f / (getRandom().nextFloat() * 0.4f + 0.8f));
    }

    /**
     * A shield in the off hand is raised (vanilla blocking, frontal only) while the target is near
     * but not yet within striking reach, and lowered to strike (R3.30).
     */
    private void guardWithShield() {
        if (!combatant || !getOffhandItem().is(Items.SHIELD)) {
            return;
        }
        var target = getTarget();
        boolean raise = target != null && target.isAlive()
                && distanceToSqr(target) <= SHIELD_UP_RANGE * SHIELD_UP_RANGE
                && distanceToSqr(target) > STRIKE_RANGE * STRIKE_RANGE;
        if (raise && !isUsingItem()) {
            startUsingItem(InteractionHand.OFF_HAND);
        } else if (!raise && isUsingItem() && getUsedItemHand() == InteractionHand.OFF_HAND) {
            stopUsingItem();
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide()) {
            guardWithShield();
        }
        if (level() instanceof ServerLevel server && ambientParticle.isPresent()
                && getRandom().nextInt(PARTICLE_CHANCE) == 0) {
            server.sendParticles(ambientParticle.get(), getX(), getY() + getBbHeight() * 0.8, getZ(),
                    2, getBbWidth() / 2, 0.2, getBbWidth() / 2, 0);
        }
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        persona.ifPresent(id -> output.store("persona", VillageCodecs.RESOURCE_ID, id));
        village.ifPresent(id -> output.store("village", VillageCodecs.VILLAGE_ID, id));
        output.putInt("clothes_color", clothesColor());
        output.putBoolean("combatant", combatant);
        ambientParticle.ifPresent(particle -> output.store("ambient_particle", ParticleTypes.CODEC, particle));
        formerLife.ifPresent(life -> output.store("former_life", VillagerLife.CODEC, life));
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        persona = input.read("persona", VillageCodecs.RESOURCE_ID);
        village = input.read("village", VillageCodecs.VILLAGE_ID);
        entityData.set(CLOTHES_COLOR, input.getIntOr("clothes_color", ActorView.DEFAULT_CLOTHES_COLOR));
        entityData.set(OUTFIT, persona.map(id -> ActorView.outfitOf(id.path())).orElse(ActorView.DEFAULT_OUTFIT));
        combatant = input.getBooleanOr("combatant", false);
        ambientParticle = input.read("ambient_particle", ParticleTypes.CODEC);
        formerLife = input.read("former_life", VillagerLife.CODEC);
    }

    private void setBase(Holder<Attribute> attribute, double value) {
        var instance = getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }
}
