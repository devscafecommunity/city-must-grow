package com.devscafe.citymustgrow.common.actor;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.protocol.ActorView;
import com.devscafe.citymustgrow.protocol.TradeMenu;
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
import net.minecraft.world.SimpleMenuProvider;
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
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.npc.villager.VillagerDataHolder;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.villager.VillagerTrades;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.InteractionResult;
import net.minecraft.sounds.SoundEvent;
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
 * The mod's own actor ({@code citymustgrow:actor}): one generic humanoid on the player's body whose
 * role comes from its {@link Persona}: one of the village's people ({@link Townsfolk}, standing for
 * every villager), or an office (guard, builder, settler, escort, envoy).
 *
 * <p>Deliberately not a {@code Villager} nor an {@code Enemy}: iron golems leave it alone and other
 * mods' villager logic does not reach it. It runs vanilla goals instead of a {@code Brain}. One of
 * the people keeps a villager's trade ({@link VillagerLife}) and trades as a villager does
 * ({@link Merchant}), holds a bed, a workstation and the bell ({@link Lodgings}) and lives by the day
 * ({@link RoutineGoal}); an actor in an office keeps the trade it had to give back when it leaves.
 * It opens the doors on its way and shuts them behind it, as a villager does: the bunks of the
 * garrison, a bed at home and a hostile inside a house are all behind one.
 * Combatants fight hostiles with the plain mob melee (held weapon's damage, knockback, swing
 * animation); creepers are never engaged, like iron golems do.
 */
public final class Actor extends PathfinderMob implements ActorView, RangedAttackMob, Merchant, VillagerDataHolder {

    private static final EntityDataAccessor<String> OUTFIT =
            SynchedEntityData.defineId(Actor.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> CLOTHES_COLOR =
            SynchedEntityData.defineId(Actor.class, EntityDataSerializers.INT);
    /** Man, woman, or unknown ({@link ActorView.Sex}): the census says so by the name it gave (playtest 2026-12-19). */
    private static final EntityDataAccessor<Byte> SEX =
            SynchedEntityData.defineId(Actor.class, EntityDataSerializers.BYTE);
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
    /** The player this actor follows (a mercenary, a companion), if any; never saved: the retinue is the truth. */
    private Optional<java.util.UUID> leader = Optional.empty();
    private boolean combatant;
    private Optional<ParticleOptions> ambientParticle = Optional.empty();
    /** A passing figure (a caravaneer on the road): never saved with the world, the network owns it. */
    private boolean ephemeral;
    /** Game time until which the actor follows orders instead of strolling (transient). */
    private long ordersUntil = Long.MIN_VALUE;
    private long groundUntil = Long.MIN_VALUE;
    /**
     * Its trade as a villager: the one it works at, for one of the people; the one it had before it
     * took up its office, to go back to it.
     */
    private Optional<VillagerLife> formerLife = Optional.empty();
    /** A child of the people: half the size, no trade, no office. */
    private boolean child;
    /** The bed, workstation and bell one of the people holds (made lazily: goals are made before fields). */
    private Lodgings lodgings;
    /** Who is trading with it, if anyone (never saved). */
    private Player tradingPlayer;
    /** The day it last restocked its offers at its workstation. */
    private long restockedDay = Long.MIN_VALUE;
    /** Its horse, for a troop that rides (made lazily, as the lodgings). */
    private com.devscafe.citymustgrow.common.cavalry.Cavalry cavalry;
    /** What its standing orders ask of it (decision formacoes): never saved. */
    private final com.devscafe.citymustgrow.common.formation.Drill drill = new com.devscafe.citymustgrow.common.formation.Drill();

    public Actor(EntityType<? extends Actor> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        keepOutOfWater(this);
        getNavigation().setCanOpenDoors(true);
    }

    /** The people's way-finding: through doors and fence gates ({@link ActorNavigation}). */
    @Override
    protected net.minecraft.world.entity.ai.navigation.PathNavigation createNavigation(Level level) {
        return new ActorNavigation(this, level);
    }

    /**
     * Paths never go through water and keep off its edge (second playtest: guards and golems
     * walked into rivers and were stuck there). A mob already in water still swims out.
     */
    public static void keepOutOfWater(PathfinderMob mob) {
        mob.setPathfindingMalus(PathType.WATER, -1.0F);
        mob.setPathfindingMalus(PathType.WATER_BORDER, WATER_BORDER_MALUS);
    }

    /**
     * However tall a persona draws one (a knight at 1.12, a captain at 1.15), its body is never
     * taller than this: it still goes through a door two blocks high. The villager's 1.95 at any
     * scale above 1.025 was taller than two, and path finding then counts three blocks of headroom:
     * every soldier stood outside every door (found by the mounted knights' door GameTest).
     */
    static final float DOORWAY = 1.99f;
    /**
     * Nor wider than a player: an open door's leaf takes 3/16 of its block, and a knight 0.67 wide
     * stood pressed against it, the door open, his path through it.
     */
    static final float SHOULDERS = 0.6f;

    /** An actor's own pace; a persona may set another ({@link Persona#movementSpeed}). */
    public static final double MOVEMENT_SPEED = 0.3;

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, PersonaFiles.DEFAULT_MAX_HEALTH)
                .add(Attributes.ATTACK_DAMAGE, PersonaFiles.DEFAULT_ATTACK_DAMAGE)
                .add(Attributes.MOVEMENT_SPEED, MOVEMENT_SPEED)
                .add(Attributes.FOLLOW_RANGE, 24);
    }

    /** Takes on the persona: name, clothes, equipment (never dropped), scale and strength. */
    public void applyPersona(Persona persona) {
        this.combatant = persona.combatant();
        this.ambientParticle = persona.ambientParticle();
        boolean leavesThePeople = townsfolk() && !persona.id().equals(Townsfolk.ID);
        this.persona = Optional.of(persona.id());
        if (leavesThePeople && level() instanceof ServerLevel server) {
            // Takes up an office: the bed, the workstation and the bell are free for others.
            lodgings().release(server);
            setTradingPlayer(null);
        }
        if (isSleeping()) {
            stopSleeping();
        }
        entityData.set(CLOTHES_COLOR, persona.clothesColor());
        entityData.set(OUTFIT, townsfolk() ? Townsfolk.outfit(getVillagerData().profession())
                : ActorView.outfitOf(persona.id().path()));
        setCustomName(Component.translatable(persona.nameKey()));
        // The people's names show as a villager's do, when looked at; an office shows from afar.
        setCustomNameVisible(!townsfolk());
        for (var slot : EquipmentSlot.values()) {
            setItemSlot(slot, kit(persona, slot));
            setDropChance(slot, 0);
        }
        setBase(Attributes.SCALE, persona.scale() * (child ? Townsfolk.CHILD_SCALE : 1));
        setBase(Attributes.MAX_HEALTH, persona.maxHealth());
        setBase(Attributes.ATTACK_DAMAGE, persona.attackDamage());
        setBase(Attributes.MOVEMENT_SPEED, persona.movementSpeed().orElse(MOVEMENT_SPEED));
        setHealth(getMaxHealth());
    }

    /**
     * What {@code persona}'s kit puts in this body's {@code slot}: its item, or this body's own weapon
     * of ours (or bow of ours) where the persona arms the slot; a helmet that takes dye wears the insignia.
     */
    public ItemStack kit(Persona persona, EquipmentSlot slot) {
        var arm = persona.arms().get(slot);
        var bow = persona.bows().get(slot);
        var item = persona.equipment().get(slot);
        var stack = arm != null ? armed(arm, persona) : bow != null ? bowed(bow) : item == null ? ItemStack.EMPTY : new ItemStack(item);
        if (slot == EquipmentSlot.HEAD && persona.insignia().isPresent() && stack.is(net.minecraft.tags.ItemTags.DYEABLE)) {
            stack.set(net.minecraft.core.component.DataComponents.DYED_COLOR,
                    new net.minecraft.world.item.component.DyedItemColor(persona.insignia().get() & 0xFFFFFF));
        }
        return stack;
    }

    /**
     * This body's own weapon of the kind its persona asks for: the parts come from its seed (its id and
     * its persona), so it is the same weapon every time the persona is put on. A vanilla iron sword
     * where the data pack has no such weapon, so nobody stands unarmed.
     */
    private ItemStack armed(com.devscafe.citymustgrow.core.weapon.Arming arm, Persona persona) {
        long seed = getUUID().getLeastSignificantBits() ^ getUUID().getMostSignificantBits() ^ persona.id().toString().hashCode();
        return arm.recipe(com.devscafe.citymustgrow.common.weapon.Armouries.current(), seed)
                .flatMap(com.devscafe.citymustgrow.common.weapon.WeaponItem::stack)
                .orElseGet(() -> new ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
    }

    /**
     * The fletcher's bow a persona asks for, strung and worked its own way (decision arco-e-flecheiro
     * §7-8): wood, string and quality decide it outright, no seed needed. The plain wood's own bow
     * where the string or quality is not one the fletcher knows, the vanilla bow where the wood itself
     * is not registered (a stale save, a data pack gone), so nobody stands unarmed.
     */
    private ItemStack bowed(com.devscafe.citymustgrow.core.bow.BowArming bow) {
        return com.devscafe.citymustgrow.common.arms.BowItems.stack(bow)
                .or(() -> com.devscafe.citymustgrow.common.arms.BowItems.find(bow.wood()).map(ItemStack::new))
                .orElseGet(() -> new ItemStack(net.minecraft.world.item.Items.BOW));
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

    /** It follows the player {@code player} (decision tavernas-e-mercenarios §7): on their side. */
    public void leadBy(java.util.UUID player) {
        leader = Optional.of(player);
    }

    /** No longer follows a player (handed over to a village's garrison, decision guarnicao-doacao-de-tropas). */
    public void clearLeader() {
        leader = Optional.empty();
    }

    /** The player it follows, if any. */
    public Optional<java.util.UUID> leader() {
        return leader;
    }

    /**
     * Whose side it is on: a player's follower, a village's soldier, one of the people, or no one's
     * (playtest 2026-12-20: comrades' stray arrows set mercenaries on each other).
     */
    public com.devscafe.citymustgrow.core.defense.Allegiance allegiance() {
        if (leader.isPresent()) {
            return com.devscafe.citymustgrow.core.defense.Allegiance.follower(leader.get());
        }
        if (village.isPresent()) {
            return com.devscafe.citymustgrow.core.defense.Allegiance.garrison(village.get());
        }
        return townsfolk() ? com.devscafe.citymustgrow.core.defense.Allegiance.PEOPLE
                : com.devscafe.citymustgrow.core.defense.Allegiance.NONE;
    }

    /**
     * Its comrades are allies: vanilla targeting never picks an ally, so a comrade's stray arrow does
     * not set it on them (nor them on it, the check runs both ways: an iron golem hit by a guard's
     * arrow keeps the peace too). The blow itself is held back by the loaders' damage hook
     * ({@code CityMustGrow#allowDamage}, {@link FriendlyFire#spared}).
     */
    @Override
    protected boolean considersEntityAsAlly(net.minecraft.world.entity.Entity entity) {
        return FriendlyFire.allies(this, entity) || super.considersEntityAsAlly(entity);
    }

    /** The villager this actor was (its trade, what it learned, what it sells), kept to give back when it leaves its office. */
    public void rememberLife(VillagerLife life) {
        formerLife = Optional.of(life);
    }

    public Optional<VillagerLife> formerLife() {
        return formerLife;
    }

    /** Whether it is one of the people ({@link Townsfolk}), not an office. */
    public boolean townsfolk() {
        return persona.filter(Townsfolk.ID::equals).isPresent();
    }

    public boolean child() {
        return child;
    }

    /** Grows up, or is made a child: half the size, and a child holds no workstation. */
    public void setChild(boolean child) {
        if (this.child == child) {
            return;
        }
        this.child = child;
        var scale = getAttribute(Attributes.SCALE);
        if (scale != null) {
            scale.setBaseValue(child ? scale.getBaseValue() * Townsfolk.CHILD_SCALE : scale.getBaseValue() / Townsfolk.CHILD_SCALE);
        }
    }

    /** The trade it has (or had, in an office); a plain one with no trade if it never had any. */
    public VillagerLife trade() {
        if (formerLife.isEmpty()) {
            formerLife = Optional.of(Townsfolk.noTrade());
        }
        return formerLife.get();
    }

    @Override
    public VillagerData getVillagerData() {
        return trade().data();
    }

    @Override
    public void setVillagerData(VillagerData data) {
        var trade = trade();
        formerLife = Optional.of(new VillagerLife(data, trade.xp(), trade.offers()));
        if (townsfolk()) {
            entityData.set(OUTFIT, Townsfolk.outfit(data.profession()));
        }
    }

    /** It and its horse, if its troop rides (decision arvores-de-tropas §11). */
    public com.devscafe.citymustgrow.common.cavalry.Cavalry cavalry() {
        if (cavalry == null) {
            cavalry = new com.devscafe.citymustgrow.common.cavalry.Cavalry();
        }
        return cavalry;
    }

    /** What the orders of the formation it stands in ask of it (decision formacoes §5). */
    public com.devscafe.citymustgrow.common.formation.Drill drill() {
        return drill;
    }

    /**
     * Its own feet's navigation, whoever steers: riding, {@link #getNavigation} is its horse's
     * (vanilla: the rider steers), and the saddle asks how it would go on foot.
     */
    public net.minecraft.world.entity.ai.navigation.PathNavigation footNavigation() {
        return navigation;
    }

    /** A blow from a galloping horse hits harder (a charge). */
    @Override
    public boolean doHurtTarget(ServerLevel level, net.minecraft.world.entity.Entity target) {
        return cavalry().strike(this, () -> super.doHurtTarget(level, target));
    }

    Lodgings lodgings() {
        if (lodgings == null) {
            lodgings = new Lodgings();
        }
        return lodgings;
    }

    /**
     * What it is doing, as a villager's activity is named ({@code rest}, {@code work}, {@code meet},
     * {@code idle}, {@code hide}): the card, the census panel and the talk read it.
     */
    public String activity() {
        if (isSleeping()) {
            return "rest";
        }
        if (underOrders()) {
            return townsfolk() ? "hide" : "work";
        }
        long time = level().getDayTime();
        var part = jobSite().isPresent() ? com.devscafe.citymustgrow.core.village.DayPlan.at(time)
                : com.devscafe.citymustgrow.core.village.DayPlan.forSomeoneOfNoTrade(time);
        return switch (part) {
            case WORK -> "work";
            case MEET -> "meet";
            case SLEEP -> "rest";
            default -> "idle";
        };
    }

    /** Holds {@code site} as its workstation (claimed by whoever placed it, as a villager's job site memory). */
    public void holdWorkstation(BlockPos site) {
        var lodgings = lodgings();
        lodgings.adopt(lodgings.home(), Optional.of(site), lodgings.meeting());
    }

    /** Takes over the bed, workstation and bell a villager held. */
    void adoptLodgings(Optional<BlockPos> home, Optional<BlockPos> job, Optional<BlockPos> meeting) {
        lodgings().adopt(home, job, meeting);
    }

    /** The bed it sleeps in, if it holds one. */
    public Optional<BlockPos> home() {
        return lodgings().home();
    }

    /** The workstation it works at, if it holds one. */
    public Optional<BlockPos> jobSite() {
        return lodgings().job();
    }

    /** Takes up the trade a workstation it found gives, a novice with the trade's first offers. */
    void takeUpTrade(Holder<VillagerProfession> profession) {
        setVillagerData(getVillagerData().withProfession(profession).withLevel(VillagerData.MIN_VILLAGER_LEVEL));
        if (trade().offers().isEmpty() && level() instanceof ServerLevel server) {
            addOffers(server, VillagerData.MIN_VILLAGER_LEVEL);
        }
    }

    /**
     * Its workstation is gone: one who never traded forgets the trade (vanilla); one who did keeps it
     * and looks for another workstation of it.
     */
    void lostWorkstation() {
        var trade = trade();
        if (trade.xp() == 0 && trade.data().level() <= VillagerData.MIN_VILLAGER_LEVEL) {
            formerLife = Optional.of(new VillagerLife(trade.data().withProfession(Townsfolk.profession(VillagerProfession.NONE)),
                    0, new MerchantOffers()));
            entityData.set(OUTFIT, ActorView.DEFAULT_OUTFIT);
        }
    }

    /** At its workstation in working hours: restocks its offers once a day. */
    void atWork(ServerLevel level) {
        long day = level.getDayTime() / com.devscafe.citymustgrow.core.village.DayPlan.DAY;
        if (day != restockedDay) {
            restockedDay = day;
            restock();
        }
    }

    /** Every offer may be had again, the prices following demand (vanilla's restock). */
    public void restock() {
        for (var offer : trade().offers()) {
            offer.updateDemand();
            offer.resetUses();
        }
    }

    void playWorkSound() {
        var sound = getVillagerData().profession().value().workSound();
        if (sound != null) {
            playSound(sound, 1.0F, 1.0F);
        }
    }

    /** The trade's offers of {@code tradeLevel} (two of them, as vanilla picks them). */
    private void addOffers(ServerLevel server, int tradeLevel) {
        var key = getVillagerData().profession().unwrapKey().orElse(null);
        if (key == null) {
            return;
        }
        // A trade the data packs give offers of its own (the mod's own trades) takes them, two a level.
        var trade = ResourceId.of(key.identifier().getNamespace(), key.identifier().getPath());
        if (com.devscafe.citymustgrow.common.profession.OwnTrades.has(trade)) {
            var own = new java.util.ArrayList<>(com.devscafe.citymustgrow.common.profession.OwnTrades.of(trade, tradeLevel)
                    .orElse(java.util.List.of()));
            int added = 0;
            while (added < 2 && !own.isEmpty()) {
                var offer = own.remove(getRandom().nextInt(own.size())).make();
                if (offer.isPresent()) {
                    trade().offers().add(offer.get());
                    added++;
                }
            }
            return;
        }
        var byLevel = VillagerTrades.TRADES.get(key);
        var listings = byLevel == null ? null : byLevel.get(tradeLevel);
        if (listings == null) {
            return;
        }
        var pool = new java.util.ArrayList<>(java.util.List.of(listings));
        var offers = trade().offers();
        // The mod's own wares join the trade's (the kingdom's map, sold by cartographers).
        com.devscafe.citymustgrow.common.map.KingdomMapTrade.offerFor(key, tradeLevel).ifPresent(offers::add);
        // And the weaponsmith's weapons and parts of the mod's own (decision forja-e-armas §5).
        offers.addAll(com.devscafe.citymustgrow.common.smith.SmithWares.offersFor(key, tradeLevel,
                getUUID().getLeastSignificantBits(), getName().getString()));
        int added = 0;
        while (added < 2 && !pool.isEmpty()) {
            var offer = pool.remove(getRandom().nextInt(pool.size())).getOffer(server, this, getRandom());
            if (offer != null) {
                offers.add(offer);
                added++;
            }
        }
    }

    @Override
    public void setTradingPlayer(Player player) {
        tradingPlayer = player;
    }

    @Override
    public Player getTradingPlayer() {
        return tradingPlayer;
    }

    /**
     * Its offers; one of the people with a trade and none yet gets the trade's offers of its level, as
     * a villager does the first time it is asked.
     */
    @Override
    public MerchantOffers getOffers() {
        var offers = trade().offers();
        if (offers.isEmpty() && townsfolk() && level() instanceof ServerLevel server) {
            var profession = getVillagerData().profession();
            if (!profession.is(VillagerProfession.NONE) && !profession.is(VillagerProfession.NITWIT)) {
                addOffers(server, getVillagerData().level());
            }
        }
        return offers;
    }

    @Override
    public void overrideOffers(MerchantOffers offers) {
        var trade = trade();
        formerLife = Optional.of(new VillagerLife(trade.data(), trade.xp(), offers));
    }

    @Override
    public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
        ambientSoundTime = -getAmbientSoundInterval();
        var trade = trade();
        int xp = trade.xp() + offer.getXp();
        formerLife = Optional.of(new VillagerLife(trade.data(), xp, trade.offers()));
        if (level() instanceof ServerLevel server) {
            if (offer.shouldRewardExp()) {
                ExperienceOrb.award(server, position().add(0, 0.5, 0), 3 + getRandom().nextInt(4));
            }
            int tradeLevel = trade.data().level();
            if (VillagerData.canLevelUp(tradeLevel) && xp >= VillagerData.getMaxXpPerLevel(tradeLevel)) {
                setVillagerData(trade.data().withLevel(tradeLevel + 1));
                addOffers(server, tradeLevel + 1);
            }
        }
    }

    @Override
    public void notifyTradeUpdated(ItemStack stack) {
        if (!level().isClientSide() && ambientSoundTime > -getAmbientSoundInterval() + 20) {
            ambientSoundTime = -getAmbientSoundInterval();
            playSound(getTradeUpdatedSound(!stack.isEmpty()), 1.0F, 1.0F);
        }
    }

    private SoundEvent getTradeUpdatedSound(boolean yes) {
        return yes ? SoundEvents.VILLAGER_YES : SoundEvents.VILLAGER_NO;
    }

    @Override
    public int getVillagerXp() {
        return trade().xp();
    }

    @Override
    public void overrideXp(int xp) {
        var trade = trade();
        formerLife = Optional.of(new VillagerLife(trade.data(), xp, trade.offers()));
    }

    @Override
    public boolean showProgressBar() {
        return true;
    }

    @Override
    public SoundEvent getNotifyTradeSound() {
        return SoundEvents.VILLAGER_YES;
    }

    @Override
    public boolean canRestock() {
        return true;
    }

    @Override
    public boolean isClientSide() {
        return level().isClientSide();
    }

    @Override
    public boolean stillValid(Player player) {
        return tradingPlayer == player && isAlive() && distanceToSqr(player) <= 64;
    }

    /** Whether a player may trade with it now: one of the people, grown, awake, with a trade and offers. */
    public boolean trades() {
        return townsfolk() && !child && !isSleeping() && isAlive() && !getOffers().isEmpty();
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        // A use opens the card (VillagerCards, on the server) and the trades open from it, never here.
        // The client does not know who is one of the people (the persona is the server's): it takes
        // every use, so the off hand is not tried after it (playtest 2026-12-19: the off hand's use
        // opened vanilla's trades over the card).
        return level().isClientSide() ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    /**
     * Opens their trades to {@code player} in the kit's trade screen ({@link TradeMenu}): the vanilla
     * merchant menu and offers under the mod's menu type. Refused if they do not trade now or trade
     * with someone else.
     */
    public boolean openTrades(Player player) {
        if (!trades() || (tradingPlayer != null && tradingPlayer != player)) {
            return false;
        }
        setTradingPlayer(player);
        var opened = player.openMenu(new SimpleMenuProvider((id, inventory, who) -> new TradeMenu(id, inventory, this),
                getDisplayName()));
        if (opened.isEmpty()) {
            setTradingPlayer(null);
            return false;
        }
        player.sendMerchantOffers(opened.getAsInt(), getOffers(), getVillagerData().level(), getVillagerXp(), showProgressBar(),
                canRestock());
        return true;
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
    public ActorView.Sex sex() {
        return ActorView.Sex.of(entityData.get(SEX));
    }

    /** Draws them as a man or a woman: as the census's name for them says. */
    public void sex(ActorView.Sex drawn) {
        if (sex() != drawn) {
            entityData.set(SEX, (byte) drawn.ordinal());
        }
    }

    /** Their face, as the screens draw it next to their name. */
    public com.devscafe.citymustgrow.protocol.Face face() {
        return new com.devscafe.citymustgrow.protocol.Face(outfit(), getUUID(), sex());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CLOTHES_COLOR, ActorView.DEFAULT_CLOTHES_COLOR);
        builder.define(OUTFIT, ActorView.DEFAULT_OUTFIT);
        builder.define(SEX, (byte) ActorView.Sex.UNKNOWN.ordinal());
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        goalSelector.addGoal(1, new OpenGateGoal(this));
        // The people run from what hurts them and keep away from monsters, as villagers do.
        goalSelector.addGoal(1, new PanicGoal(this, 0.75) {
            @Override
            public boolean canUse() {
                return townsfolk() && super.canUse();
            }
        });
        goalSelector.addGoal(2, new AvoidEntityGoal<>(this, Mob.class, 8, 0.6, 0.75,
                mob -> mob instanceof Enemy || Foes.outlaw(mob)) {
            @Override
            public boolean canUse() {
                return townsfolk() && super.canUse();
            }
        });
        // Bed, workstation and bell, by the hour.
        goalSelector.addGoal(3, new SmithGoal(this));
        goalSelector.addGoal(4, new RoutineGoal(this));
        // Archers shoot (R3.29); everyone else fights hand to hand.
        goalSelector.addGoal(2, new ActorBowGoal(this));
        goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.0, true) {
            @Override
            public boolean canUse() {
                return !holdsRangedWeapon() && super.canUse();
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
        // Eyes front at a post in formation (decision formacoes): no looking about.
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8) {
            @Override
            public boolean canUse() {
                return !drill.eyesFront(level().getGameTime()) && super.canUse();
            }
        });
        goalSelector.addGoal(8, new RandomLookAroundGoal(this) {
            @Override
            public boolean canUse() {
                return !drill.eyesFront(level().getGameTime()) && super.canUse();
            }
        });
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
                (target, level) -> combatant && (target instanceof Enemy && !(target instanceof Creeper) || Foes.foe(this, target))
                        // Holding a post in formation (decision formacoes), only foes near it.
                        && drill.mayEngage(target.getX(), target.getZ(), level.getGameTime())));
    }

    /** The hand holding the bow: the main hand unless only the off hand has one. */
    InteractionHand bowHand() {
        return ranged(getMainHandItem()) || !ranged(getOffhandItem()) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
    }

    /** Whether it holds a bow or a crossbow: it shoots instead of fighting hand to hand (archers, crossbowmen). */
    public boolean holdsRangedWeapon() {
        return ranged(getMainHandItem()) || ranged(getOffhandItem());
    }

    /** Whether its ranged weapon is a crossbow: slower to load, harder hitting. */
    boolean holdsCrossbow() {
        return getItemInHand(bowHand()).is(Items.CROSSBOW);
    }

    private static boolean ranged(ItemStack stack) {
        return stack.getItem() instanceof net.minecraft.world.item.BowItem || stack.is(Items.CROSSBOW);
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

    /** A crossbow's bolt flies faster and flatter than an arrow from a bow. */
    static final float CROSSBOW_VELOCITY = 2.4f;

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
        boolean crossbow = holdsCrossbow();
        Projectile.spawnProjectileUsingShoot(arrow, server, ammo, dx, dy + flat * (crossbow ? 0.12 : 0.2), dz,
                crossbow ? CROSSBOW_VELOCITY : 1.6f, ARROW_SPREAD);
        playSound(crossbow ? SoundEvents.CROSSBOW_SHOOT : SoundEvents.SKELETON_SHOOT, 1.0f,
                1.0f / (getRandom().nextFloat() * 0.4f + 0.8f));
    }

    /**
     * A shield in the off hand is raised (vanilla blocking, frontal only) while the target is near
     * but not yet within striking reach, and lowered to strike (R3.30); in a shield wall (decision
     * formacoes) it stays up whenever it is not striking.
     */
    private void guardWithShield() {
        if (!combatant || !getOffhandItem().is(Items.SHIELD)) {
            return;
        }
        var target = getTarget();
        boolean striking = target != null && target.isAlive() && distanceToSqr(target) <= STRIKE_RANGE * STRIKE_RANGE;
        boolean raise = target != null && target.isAlive()
                && distanceToSqr(target) <= SHIELD_UP_RANGE * SHIELD_UP_RANGE
                && !striking
                // In a shield wall the shield stays up, but for the blow.
                || drill.inShieldWall(level().getGameTime()) && !striking;
        if (raise && !isUsingItem()) {
            startUsingItem(InteractionHand.OFF_HAND);
        } else if (!raise && isUsingItem() && getUsedItemHand() == InteractionHand.OFF_HAND) {
            stopUsingItem();
        }
    }

    /**
     * Drawn as big as its persona says; its body fits through a door: under its lintel
     * ({@link #DOORWAY}) and past its open leaf ({@link #SHOULDERS}).
     */
    @Override
    protected net.minecraft.world.entity.EntityDimensions getDefaultDimensions(net.minecraft.world.entity.Pose pose) {
        var dimensions = super.getDefaultDimensions(pose);
        float scale = Math.max(getScale(), MIN_SCALE);
        float height = Math.min(dimensions.height(), DOORWAY / scale);
        float width = Math.min(dimensions.width(), SHOULDERS / scale);
        return height == dimensions.height() && width == dimensions.width() ? dimensions
                : new net.minecraft.world.entity.EntityDimensions(width, height,
                        Math.min(dimensions.eyeHeight(), height * EYE_SHARE), dimensions.attachments(), dimensions.fixed());
    }

    private static final float MIN_SCALE = 0.0625f;
    /** The eyes stay where they are on the body (1.62 of 1.95). */
    private static final float EYE_SHARE = 1.62f / 1.95f;

    /** Asleep, it lies still: no goal runs. */
    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || isSleeping();
    }

    @Override
    public void remove(RemovalReason reason) {
        // Dead or gone for good (not a chunk unloading): the bed, workstation and bell are free.
        if (reason.shouldDestroy() && level() instanceof ServerLevel server) {
            lodgings().release(server);
            cavalry().removed(this, server, reason);
        }
        super.remove(reason);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide()) {
            guardWithShield();
        }
        if (level() instanceof ServerLevel server) {
            cavalry().tick(this, server);
        }
        if (level() instanceof ServerLevel server && townsfolk()) {
            lodgings().tick(this, server);
            boolean night = com.devscafe.citymustgrow.core.village.DayPlan.at(server.getDayTime())
                    == com.devscafe.citymustgrow.core.village.DayPlan.Part.SLEEP;
            if (isSleeping() && (!night || underOrders() || hurtTime > 0)) {
                stopSleeping();
            }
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
        output.putByte("sex", (byte) sex().ordinal());
        output.putBoolean("combatant", combatant);
        ambientParticle.ifPresent(particle -> output.store("ambient_particle", ParticleTypes.CODEC, particle));
        formerLife.ifPresent(life -> output.store("former_life", VillagerLife.CODEC, life));
        output.putBoolean("child", child);
        output.putLong("restocked_day", restockedDay);
        lodgings().save(output);
        cavalry().save(output);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        persona = input.read("persona", VillageCodecs.RESOURCE_ID);
        village = input.read("village", VillageCodecs.VILLAGE_ID);
        entityData.set(CLOTHES_COLOR, input.getIntOr("clothes_color", ActorView.DEFAULT_CLOTHES_COLOR));
        entityData.set(SEX, (byte) ActorView.Sex.of(input.getByteOr("sex", (byte) 0)).ordinal());
        entityData.set(OUTFIT, persona.map(id -> ActorView.outfitOf(id.path())).orElse(ActorView.DEFAULT_OUTFIT));
        combatant = input.getBooleanOr("combatant", false);
        ambientParticle = input.read("ambient_particle", ParticleTypes.CODEC);
        formerLife = input.read("former_life", VillagerLife.CODEC);
        child = input.getBooleanOr("child", false);
        restockedDay = input.getLongOr("restocked_day", Long.MIN_VALUE);
        lodgings().load(input);
        cavalry().load(input);
        if (townsfolk()) {
            entityData.set(OUTFIT, Townsfolk.outfit(getVillagerData().profession()));
        }
    }

    private void setBase(Holder<Attribute> attribute, double value) {
        var instance = getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }
}
