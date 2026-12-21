package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.tavern.TavernFolk;
import com.devscafe.citymustgrow.common.tavern.TavernPlaces;
import com.devscafe.citymustgrow.common.tavern.Taverns;
import com.devscafe.citymustgrow.core.tavern.Hiring;
import com.devscafe.citymustgrow.core.tavern.Visitor;
import com.devscafe.citymustgrow.core.tavern.Week;
import com.devscafe.citymustgrow.protocol.TavernAct;
import com.devscafe.citymustgrow.protocol.TavernTalk;
import com.devscafe.citymustgrow.protocol.TavernView;
import com.devscafe.citymustgrow.protocol.TradeMenu;
import java.util.List;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;

/**
 * The living tavern («taberna viva»): the people for hire are there in body (one man for each band in
 * today, the companions at the tables, the travellers), talked to and hired from where they stand;
 * the bodies are the tavern's picture, never saved, given again; the vanilla wandering trader the
 * world's spawner sends is retired for the taverns' own merchant.
 */
final class TavernLifeGameTests {

    private TavernLifeGameTests() {
    }

    /** The tavern's lot, ground to roof. */
    private static net.minecraft.world.phys.AABB taproom(TavernPlaces.Tavern tavern) {
        var lot = tavern.lot();
        return new net.minecraft.world.phys.AABB(lot.origin().x(), lot.origin().y(), lot.origin().z(), lot.maxX() + 1, lot.origin().y() + 12,
                lot.maxZ() + 1);
    }

    private static Actor body(TavernFolk folk, TavernFolk.Who who, GameTestHelper helper) {
        return folk.body(who).orElseThrow(() -> helper.assertionException(Component.literal("no body for " + who)));
    }

    /**
     * A town's tavern raised whole, on a day with a band's man, a companion and a traveller in: each
     * has a body where they belong (the man standing, the companion sitting on a chair at a table),
     * none saved with the world and none twice; gone (a chunk unloaded) they are given again. A talk
     * with each says who they are; the band is hired from its man, who leaves the taproom; the
     * companion gets up from their table to follow; the traveller sings or sells.
     */
    static void theTavernsPeopleAreThereInBodyAndAreHiredFromWhereTheyStand(GameTestHelper helper) {
        var mod = CityMustGrow.running().orElseThrow();
        ServerLevel level = helper.getLevel();
        var origin = TavernGameTests.corner(helper, 2);
        var shape = TavernGameTests.town(helper, "Viva", origin);
        var dimension = mod.runtime().flatMap(runtime -> runtime.dimension(level.dimension())).orElseThrow();
        helper.assertTrue(dimension.raise(shape.recipe().id(), origin).isPresent(), "the tavern goes up");
        var town = TavernGameTests.lively(helper, "Viva", origin, today -> !today.bands().isEmpty() && !today.companions().isEmpty()
                && !today.visitors().isEmpty());
        var tavern = TavernPlaces.of(level, town.village().id()).orElseThrow();
        var taverns = mod.taverns();
        var folk = taverns.folk();
        var today = taverns.today(level, tavern);
        taverns.keepFolk(level, tavern);
        var bodies = folk.in(tavern.id());
        helper.assertTrue(bodies.size() == today.bands().size() + today.companions().size() + today.visitors().size(),
                "one body for each in today: " + bodies.size() + " for " + today);
        var week = Week.of(Taverns.today(level));
        var bands = taverns.bands(level, tavern);
        for (int index : today.bands()) {
            var man = body(folk, new TavernFolk.Who(tavern.id(), TavernFolk.Kind.BAND, Integer.toString(index)), helper);
            var band = bands.stream().filter(found -> found.index() == index).findFirst().orElseThrow();
            helper.assertTrue(man.persona().filter(band.troop()::equals).isPresent() && !man.isPassenger() && !man.shouldBeSaved()
                            && man.isInvulnerable() && TavernFolk.tavernFolk(man),
                    "one man stands for band " + index + " as a " + band.troop() + ", never saved: " + man.persona());
        }
        helper.assertTrue(week >= 0, "the week is " + week);
        var companionId = today.companions().getFirst();
        var companion = body(folk, new TavernFolk.Who(tavern.id(), TavernFolk.Kind.COMPANION, companionId), helper);
        var seat = companion.getVehicle();
        helper.assertTrue(companion.isPassenger() && seat != null && seat.getTags().contains(TavernFolk.SEAT_TAG)
                        && level.getBlockState(seat.blockPosition()).getBlock() instanceof StairBlock
                        && companion.getUUID().equals(Taverns.companionBody(companionId)),
                companionId + " sits on a chair, in their own body: " + companion.getVehicle() + " at " + companion.blockPosition()
                        + "; chairs " + com.devscafe.citymustgrow.common.tavern.TavernRoom.of(level, tavern).chairs() + ", keeper at "
                        + tavern.keeper());

        // Seen to again: nobody twice.
        var before = bodies.stream().map(Entity::getUUID).toList();
        taverns.keepFolk(level, tavern);
        helper.assertTrue(folk.in(tavern.id()).stream().map(Entity::getUUID).toList().equals(before)
                        && level.getEntitiesOfClass(Actor.class, taproom(tavern), TavernFolk::tavernFolk).size()
                        == before.size(), "seen to again, nobody is there twice: " + before + " then "
                        + folk.in(tavern.id()).stream().map(Entity::getUUID).toList() + ", in the taproom "
                        + level.getEntitiesOfClass(Actor.class, taproom(tavern), TavernFolk::tavernFolk).stream()
                                .map(actor -> actor.getUUID() + "@" + actor.blockPosition()).toList());
        // The chunk unloads (bodies are not saved): they are given again.
        bodies.forEach(body -> body.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK));
        taverns.keepFolk(level, tavern);
        helper.assertTrue(folk.in(tavern.id()).size() == before.size(), "gone with the chunk, they are given again: " + folk.in(tavern.id()));

        var player = TavernGameTests.player(helper, "taproom-goer", TavernGameTests.keeperSpot(helper, town), 192);
        int band = today.bands().getFirst();
        var man = body(folk, new TavernFolk.Who(tavern.id(), TavernFolk.Kind.BAND, Integer.toString(band)), helper);
        helper.assertTrue(mod.onEntityUse(player, InteractionHand.MAIN_HAND, man) == InteractionResult.SUCCESS,
                "using the band's man opens a talk");
        var talk = taverns.talk(player, folk.who(man).orElseThrow()).orElseThrow();
        helper.assertTrue(talk.subject() == TavernTalk.Subject.BAND && talk.band().isPresent()
                        && talk.face().who().equals(man.getUUID()), "the talk is with that band's man, by his face: " + talk.band());
        // Leadership to lead the band; a stranger of no means is turned away first.
        com.devscafe.citymustgrow.common.sheet.Sheets.data(level).put(player.getUUID(), new com.devscafe.citymustgrow.core.progression.Sheet(
                new java.util.EnumMap<>(java.util.Map.of(com.devscafe.citymustgrow.core.progression.Skill.LEADERSHIP,
                        com.devscafe.citymustgrow.core.progression.XpCurve.threshold(8) * 100,
                        com.devscafe.citymustgrow.core.progression.Skill.COMBAT,
                        com.devscafe.citymustgrow.core.progression.XpCurve.threshold(12) * 100)), List.of(), java.util.Map.of()));
        var verdict = taverns.act(player, TavernAct.hire(tavern.id().value().toString(), band));
        helper.assertTrue(verdict == Hiring.Verdict.OK, "the band is hired from its man: " + verdict);
        helper.assertTrue(folk.body(new TavernFolk.Who(tavern.id(), TavernFolk.Kind.BAND, Integer.toString(band))).isEmpty()
                        && !man.isAlive(), "and its man leaves the taproom");
        helper.assertTrue(taverns.talk(player, new TavernFolk.Who(tavern.id(), TavernFolk.Kind.BAND, Integer.toString(band)))
                .flatMap(TavernTalk::band).map(TavernView.Band::verdict).filter(TavernView.Verdict.GONE::equals).isPresent(),
                "the talk now says they are gone");

        var asked = taverns.act(player, TavernAct.recruit(tavern.id().value().toString(), companionId));
        if (asked == Hiring.Verdict.OK) {
            var follower = taverns.bodies().body(player.getUUID(), companionId);
            helper.assertTrue(follower.isPresent() && follower.get().getUUID().equals(Taverns.companionBody(companionId))
                            && !follower.get().isPassenger()
                            && folk.body(new TavernFolk.Who(tavern.id(), TavernFolk.Kind.COMPANION, companionId)).isEmpty(),
                    companionId + " gets up from the table and follows, the same body: " + follower);
            var after = taverns.talk(player, new TavernFolk.Who(tavern.id(), TavernFolk.Kind.COMPANION, companionId));
            helper.assertTrue(after.flatMap(TavernTalk::hero).map(TavernView.Hero::verdict).filter(TavernView.Verdict.WITH_YOU::equals)
                            .isPresent() && after.get().tavern().retinue() == taverns.bodies().of(player.getUUID()).size(),
                    "the talk goes on: they follow the player now: " + after.flatMap(TavernTalk::hero));
        } else {
            helper.assertTrue(asked == Hiring.Verdict.DISLIKES || asked == Hiring.Verdict.FULL,
                    "a companion who will not come says why: " + asked);
        }

        var guest = today.visitors().getFirst();
        var traveller = body(folk, new TavernFolk.Who(tavern.id(), TavernFolk.Kind.VISITOR, guest.id().toString()), helper);
        var hello = taverns.talk(player, folk.who(traveller).orElseThrow()).orElseThrow();
        helper.assertTrue(hello.subject().name().equals(guest.kind().name()) && !hello.said().isEmpty(),
                "the traveller greets: " + hello.said());
        if (guest.kind() == Visitor.Kind.BARD) {
            helper.assertTrue(taverns.act(player, TavernAct.listen(tavern.id().value().toString(), guest.id().toString())) == Hiring.Verdict.OK
                    && player.hasEffect(MobEffects.LUCK), "the bard's song cheers the player");
        } else {
            helper.assertTrue(taverns.act(player, TavernAct.trade(tavern.id().value().toString(), guest.id().toString())) == Hiring.Verdict.OK
                    && player.containerMenu instanceof TradeMenu trade && !trade.getOffers().isEmpty(),
                    "the traveller's wares open: " + player.containerMenu);
            player.closeContainer();
        }

        TavernGameTests.leave(helper, player);
        TavernGameTests.forget(helper, town);
        helper.assertTrue(level.getEntitiesOfClass(Actor.class, taproom(tavern), TavernFolk::tavernFolk).isEmpty(),
                "the tavern forgotten, its people go");
        var lot = shape.lot();
        for (var pos : net.minecraft.core.BlockPos.betweenClosed(origin, origin.offset(lot.width() - 1, 11, lot.depth() - 1))) {
            level.setBlock(pos, pos.getY() == origin.getY() ? Blocks.SMOOTH_STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeed();
    }

    /**
     * The vanilla wandering trader the world's spawner sent (the one the level's data names) and its
     * llama go when the taverns are seen to; one hatched from an egg stays.
     */
    static void theSpawnersWanderingTraderMakesWayForTheTavernsMerchant(GameTestHelper helper) {
        var mod = CityMustGrow.running().orElseThrow();
        ServerLevel level = helper.getLevel();
        var at = helper.absolutePos(new net.minecraft.core.BlockPos(6, 1, 6));
        var sent = EntityType.WANDERING_TRADER.create(level, EntitySpawnReason.EVENT);
        var hatched = EntityType.WANDERING_TRADER.create(level, EntitySpawnReason.SPAWN_ITEM_USE);
        var llama = EntityType.TRADER_LLAMA.create(level, EntitySpawnReason.EVENT);
        helper.assertTrue(sent != null && hatched != null && llama != null, "the traders are made");
        sent.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        hatched.snapTo(at.getX() + 3.5, at.getY(), at.getZ() + 0.5);
        llama.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 3.5);
        level.addFreshEntity(sent);
        level.addFreshEntity(hatched);
        level.addFreshEntity(llama);
        llama.setLeashedTo(sent, true);
        var data = level.getServer().getWorldData().overworldData();
        var before = data.getWanderingTraderId();
        data.setWanderingTraderId(sent.getUUID());
        mod.taverns().keep(level);
        boolean retired = !sent.isAlive() && !llama.isAlive() && hatched.isAlive();
        if (before != null) {
            data.setWanderingTraderId(before);
        }
        hatched.discard();
        sent.discard();
        llama.discard();
        helper.assertTrue(retired, "the spawner's trader and its llama go, the hatched one stays: sent " + sent.isRemoved()
                + ", llama " + llama.isRemoved());
        helper.succeed();
    }
}
