package com.devscafe.citymustgrow.common.party;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Gears;
import com.devscafe.citymustgrow.common.actor.Persona;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.common.sheet.Sheets;
import com.devscafe.citymustgrow.common.tavern.Companions;
import com.devscafe.citymustgrow.common.tavern.Purse;
import com.devscafe.citymustgrow.common.tavern.Taverns;
import com.devscafe.citymustgrow.core.party.Captivity;
import com.devscafe.citymustgrow.core.party.Growth;
import com.devscafe.citymustgrow.core.party.Party;
import com.devscafe.citymustgrow.core.party.Prisoner;
import com.devscafe.citymustgrow.core.party.Promotion;
import com.devscafe.citymustgrow.core.progression.Sheet;
import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.tavern.Companion;
import com.devscafe.citymustgrow.core.tavern.Retinue;
import com.devscafe.citymustgrow.core.tavern.Terms;
import com.devscafe.citymustgrow.protocol.ActorView;
import com.devscafe.citymustgrow.protocol.Face;
import com.devscafe.citymustgrow.protocol.Gear;
import com.devscafe.citymustgrow.protocol.PartyView;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/** The party as the caravan master's screen shows it ({@link PartyView}), built from the retinue, the party and the bodies. */
final class PartyViews {

    private PartyViews() {
    }

    /** Everything the screen needs about the world as it is to draw a line of the party. */
    private record Seen(ServerPlayer player, Party party, PartySavedData data, Personas personas, Companions companions, Taverns taverns,
                        Terms terms, Sheet sheet, long today) {
    }

    static PartyView of(ServerPlayer player, Caravan caravan, Personas personas, Companions companions, Taverns taverns,
                       String donateVillage) {
        var level = player.level();
        var uuid = player.getUUID();
        var data = caravan.dataOf(player);
        var retinue = Taverns.data(level).retinue(uuid);
        var party = data.party(uuid);
        var sheet = Sheets.on(level) ? Sheets.of(level, uuid) : Sheet.NEW;
        var seen = new Seen(player, party, data, personas, companions, taverns, Taverns.terms(player), sheet, Taverns.today(level));
        int leadership = sheet.level(Skill.LEADERSHIP);
        return new PartyView(taverns.on(level), Purse.count(player), seen.terms().cap(), party.dailyWages(retinue),
                Captivity.cap(leadership), caravan.ransomHere(player),
                retinue.members().stream().map(member -> member(seen, member)).toList(),
                party.prisoners().stream().map(prisoner -> captive(seen, prisoner)).toList(), donateVillage);
    }

    private static PartyView.Member member(Seen seen, Retinue.Member member) {
        var uuid = seen.player().getUUID();
        var stance = seen.party().stance(member.id());
        Optional<Actor> body = stance.bodied() ? seen.taverns().bodies().body(uuid, member.id()) : Optional.empty();
        Optional<Persona> persona = seen.personas().get(member.troop());
        var progress = seen.party().progress(member.id());
        int health = body.map(found -> Math.round(found.getHealth())).orElse(-1);
        int most = body.map(found -> Math.round(found.getMaxHealth())).orElse(-1);
        int entity = body.map(Actor::getId).orElse(-1);
        int wage = stance.wage(member.wage());
        var view = PartyView.Stance.valueOf(stance.name());
        if (member.kind() == Retinue.Kind.COMPANION) {
            var companion = seen.companions().get(member.id());
            var face = body.map(Actor::face).orElse(new Face(member.troop().path(), Taverns.companionBody(member.id()),
                    companion.map(known -> known.woman() ? ActorView.Sex.WOMAN : ActorView.Sex.MAN).orElse(ActorView.Sex.UNKNOWN)));
            var gear = body.map(found -> Gears.of(found, persona))
                    .orElse(CompanionGear.shown(seen.data().gear(uuid, member.id()), persona, Gears.of(persona)));
            long next = progress.level() < Growth.MAX_LEVEL ? Growth.xpFor(progress.level() + 1) : 0;
            var skills = companion.map(known -> Arrays.stream(Skill.values())
                    .map(skill -> new PartyView.Skill(skill.key(), Growth.skill(known, progress, skill),
                            Growth.spend(progress, known, skill).isPresent())).toList()).orElse(List.of());
            return new PartyView.Member(member.id(), PartyView.Kind.COMPANION, companion.map(Companion::name).orElse(member.id()),
                    member.troop().toString(), view, entity, face, gear, health, most, wage, progress.xp(), next, progress.level(),
                    progress.points(), skills, List.of());
        }
        var face = body.map(Actor::face).orElse(new Face(ActorView.outfitOf(member.troop().path()),
                faceOf(uuid, member.id()), ActorView.Sex.UNKNOWN));
        var gear = body.map(found -> Gears.of(found, persona)).orElse(Gears.of(persona));
        var troop = seen.personas().tree().troop(member.troop());
        var upgrades = Promotion.offers(seen.personas().tree(), member.troop(), progress.xp(), seen.terms()).stream()
                .map(offer -> new PartyView.Upgrade(offer.to().id().toString(), offer.to().tier(), offer.price(), offer.wage(),
                        offer.ready()))
                .toList();
        return new PartyView.Member(member.id(), PartyView.Kind.MERCENARY, "", member.troop().toString(), view, entity, face, gear,
                health, most, wage, progress.xp(), troop.map(found -> found.top() ? 0 : found.xp()).orElse(0L),
                troop.map(found -> found.tier()).orElse(1), 0, List.of(), upgrades);
    }

    private static PartyView.Captive captive(Seen seen, Prisoner prisoner) {
        long days = prisoner.daysHeld(seen.today());
        Gear gear = Gears.of(seen.personas().get(prisoner.persona()));
        return new PartyView.Captive(prisoner.id(), prisoner.persona().toString(), prisoner.tier(), days,
                Captivity.ransom(prisoner.tier(), seen.sheet().level(Skill.TRADE)),
                Captivity.recruitChance(seen.sheet().level(Skill.LEADERSHIP), days), !prisoner.mayBeAsked(seen.today()),
                new Face(ActorView.outfitOf(prisoner.persona().path()), faceOf(seen.player().getUUID(), prisoner.id()),
                        ActorView.Sex.UNKNOWN), gear);
    }

    /** The face one of a player's party always has when no body shows it: the same for them every time. */
    private static UUID faceOf(UUID player, String id) {
        return UUID.nameUUIDFromBytes((player + "/" + id).getBytes(StandardCharsets.UTF_8));
    }
}
