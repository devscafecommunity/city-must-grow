package com.devscafe.citymustgrow.client.party;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.protocol.ActorView;
import com.devscafe.citymustgrow.protocol.Face;
import com.devscafe.citymustgrow.protocol.Gear;
import com.devscafe.citymustgrow.protocol.PartyAct;
import com.devscafe.citymustgrow.protocol.PartyView;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

/** The words of the caravan master's screen: the orders each stance offers, and how each one is told. */
class PartyWordsTest {

    private static final Face FACE = new Face("troop/plains/militia", new UUID(1, 2), ActorView.Sex.MAN);

    private static PartyView.Member member(PartyView.Kind kind, PartyView.Stance stance, long xp, long next) {
        return new PartyView.Member("m0", kind, kind == PartyView.Kind.COMPANION ? "Osk" : "", "citymustgrow:troop/plains/militia",
                stance, -1, FACE, Gear.NONE, stance == PartyView.Stance.STASHED ? -1 : 20, 22, 1, xp, next, 2, 0, List.of(), List.of());
    }

    private static String key(net.minecraft.network.chat.Component line) {
        return ((TranslatableContents) line.getContents()).getKey();
    }

    @Test
    void every_stance_offers_the_others_and_never_itself() {
        assertThat(PartyWords.orders(PartyView.Stance.FOLLOW)).extracting(PartyWords.Order::action)
                .containsExactly(PartyAct.Action.WAIT, PartyAct.Action.STASH);
        assertThat(PartyWords.orders(PartyView.Stance.WAIT)).extracting(PartyWords.Order::action)
                .containsExactly(PartyAct.Action.FOLLOW, PartyAct.Action.STASH);
        assertThat(PartyWords.orders(PartyView.Stance.STASHED)).extracting(PartyWords.Order::action)
                .containsExactly(PartyAct.Action.FOLLOW);
        assertThat(PartyWords.orders(PartyView.Stance.STASHED).getFirst().key()).isEqualTo("citymustgrow.party.order.recall");
        assertThat(Arrays.stream(PartyView.Stance.values()).map(PartyWords::stance).map(PartyWordsTest::key).distinct().count())
                .isEqualTo(PartyView.Stance.values().length);
    }

    @Test
    void a_mercenary_is_worded_by_troop_and_a_companion_by_name() {
        assertThat(PartyWords.name(member(PartyView.Kind.COMPANION, PartyView.Stance.FOLLOW, 0, 60)).getString()).isEqualTo("Osk");
        assertThat(key(PartyWords.name(member(PartyView.Kind.MERCENARY, PartyView.Stance.FOLLOW, 0, 60))))
                .isEqualTo("citymustgrow.tavern.mercenary");
        assertThat(key(PartyWords.troop("citymustgrow:bandit/looter"))).isEqualTo("citymustgrow.persona.bandit.looter");
    }

    @Test
    void experience_says_ready_or_top_when_it_is() {
        assertThat(key(PartyWords.experience(member(PartyView.Kind.MERCENARY, PartyView.Stance.FOLLOW, 90, 80))))
                .isEqualTo("citymustgrow.party.xp.ready");
        assertThat(key(PartyWords.experience(member(PartyView.Kind.COMPANION, PartyView.Stance.FOLLOW, 90, 180))))
                .isEqualTo("citymustgrow.party.xp");
        assertThat(key(PartyWords.experience(member(PartyView.Kind.MERCENARY, PartyView.Stance.FOLLOW, 90, 0))))
                .isEqualTo("citymustgrow.party.xp.top");
    }

    @Test
    void the_stashed_say_so_in_their_wage_and_health() {
        var stashed = member(PartyView.Kind.MERCENARY, PartyView.Stance.STASHED, 0, 80);
        assertThat(key(PartyWords.wage(stashed))).isEqualTo("citymustgrow.party.wage.stashed");
        assertThat(key(PartyWords.health(stashed))).isEqualTo("citymustgrow.party.in_caravan");
        var walking = member(PartyView.Kind.MERCENARY, PartyView.Stance.FOLLOW, 0, 80);
        assertThat(key(PartyWords.wage(walking))).isEqualTo("citymustgrow.party.wage");
        assertThat(key(PartyWords.health(walking))).isEqualTo("citymustgrow.party.health");
    }

    @Test
    void a_prisoner_asked_today_says_so_and_a_promotion_says_why_not() {
        var asked = new PartyView.Captive("p0", "citymustgrow:bandit/looter", 1, 2, 4, 20, true, FACE, Gear.NONE);
        assertThat(key(PartyWords.recruit(asked))).isEqualTo("citymustgrow.party.prisoner.asked");
        var fresh = new PartyView.Captive("p1", "citymustgrow:bandit/looter", 1, 0, 4, 10, false, FACE, Gear.NONE);
        assertThat(key(PartyWords.recruit(fresh))).isEqualTo("citymustgrow.party.prisoner.recruit");
        var notReady = new PartyView.Upgrade("citymustgrow:troop/plains/footman", 3, 6, 2, false);
        var ready = new PartyView.Upgrade("citymustgrow:troop/plains/footman", 3, 6, 2, true);
        assertThat(key(PartyWords.upgradeTip(notReady, 100))).isEqualTo("citymustgrow.party.promote.not_ready");
        assertThat(key(PartyWords.upgradeTip(ready, 5))).isEqualTo("citymustgrow.party.promote.purse");
        assertThat(key(PartyWords.upgradeTip(ready, 6))).isEqualTo("citymustgrow.party.promote.tip");
    }
}
