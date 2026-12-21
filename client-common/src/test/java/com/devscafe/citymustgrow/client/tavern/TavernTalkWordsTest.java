package com.devscafe.citymustgrow.client.tavern;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.protocol.ActorView;
import com.devscafe.citymustgrow.protocol.Face;
import com.devscafe.citymustgrow.protocol.Gear;
import com.devscafe.citymustgrow.protocol.MarketOffer;
import com.devscafe.citymustgrow.protocol.TavernAct;
import com.devscafe.citymustgrow.protocol.TavernTalk;
import com.devscafe.citymustgrow.protocol.TavernView;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

/**
 * What one talks about in a tavern («taberna viva»): a band's man is plain (who, terms), a
 * companion has more to tell (who, story, the others, terms), a traveller says what the server gave;
 * the act under the talk is the server's to do, and only when it may be done.
 */
class TavernTalkWordsTest {

    private static final Face FACE = new Face("troop/plains/footman", new UUID(4, 2), ActorView.Sex.MAN);
    private static final MarketOffer.Anchor ANCHOR = new MarketOffer.Anchor(0, 64, 0, 8);

    private static TavernView view(TavernView.Verdict band, TavernView.Verdict hero) {
        return new TavernView("Pedra Alta", "v", ANCHOR, 75, 12, 3, 2, 6, 5, 4,
                List.of(new TavernView.Band(0, "citymustgrow:troop/plains/footman", 3, 4, 48, 2, FACE, Gear.NONE, band)),
                List.of(new TavernView.Hero("osk", "Osk", "citymustgrow:taiga", "citymustgrow:troop/taiga/man_at_arms", FACE, Gear.NONE, 3,
                        List.of(new TavernView.Skill("combat", 10)), List.of("gruff"), 60, 4, 3, List.of("Zarifa"), List.of(), hero)));
    }

    private static TavernTalk talk(TavernTalk.Subject subject, String id, TavernView view) {
        return new TavernTalk(subject, id, subject == TavernTalk.Subject.BARD ? "citymustgrow.visitor.bard" : "", FACE, Gear.NONE,
                List.of(new TavernTalk.Line("citymustgrow.tavern.talk.bard.news.1", List.of("Vale", "3"))), ANCHOR, view);
    }

    private static List<String> keys(List<Component> lines) {
        return lines.stream().map(line -> line.getContents() instanceof TranslatableContents translatable ? translatable.getKey()
                : line.getString()).toList();
    }

    @Test
    void a_band_s_man_is_plain_and_a_companion_has_more_to_tell() {
        var view = view(TavernView.Verdict.OK, TavernView.Verdict.OK);
        assertThat(TavernTalkWords.topics(talk(TavernTalk.Subject.BAND, "0", view)))
                .containsExactly(TavernTalkWords.Topic.WHO, TavernTalkWords.Topic.TERMS);
        assertThat(TavernTalkWords.topics(talk(TavernTalk.Subject.COMPANION, "osk", view)))
                .containsExactly(TavernTalkWords.Topic.WHO, TavernTalkWords.Topic.STORY, TavernTalkWords.Topic.OTHERS,
                        TavernTalkWords.Topic.TERMS);
        assertThat(TavernTalkWords.topics(talk(TavernTalk.Subject.BARD, "citymustgrow:bard", view))).containsExactly(TavernTalkWords.Topic.NEWS);
    }

    @Test
    void each_topic_is_answered_with_its_lines() {
        var view = view(TavernView.Verdict.OK, TavernView.Verdict.OK);
        var band = talk(TavernTalk.Subject.BAND, "0", view);
        assertThat(keys(TavernTalkWords.answer(band, TavernTalkWords.Topic.WHO))).singleElement().asString()
                .startsWith("citymustgrow.tavern.talk.band.who.");
        assertThat(keys(TavernTalkWords.answer(band, TavernTalkWords.Topic.TERMS))).containsExactly("citymustgrow.tavern.talk.band.terms");
        var osk = talk(TavernTalk.Subject.COMPANION, "osk", view);
        assertThat(keys(TavernTalkWords.answer(osk, TavernTalkWords.Topic.STORY))).containsExactly("citymustgrow.companion.osk.story.1",
                "citymustgrow.companion.osk.story.2", "citymustgrow.companion.osk.story.3");
        assertThat(keys(TavernTalkWords.answer(osk, TavernTalkWords.Topic.WHO))).last().isEqualTo("citymustgrow.companion.osk.origin");
        assertThat(keys(TavernTalkWords.answer(osk, TavernTalkWords.Topic.OTHERS))).containsExactly(
                "citymustgrow.tavern.talk.companion.ways", "citymustgrow.tavern.talk.companion.likes");
        assertThat(keys(TavernTalkWords.answer(osk, TavernTalkWords.Topic.TERMS))).first().isEqualTo("citymustgrow.tavern.talk.companion.terms");
        assertThat(keys(TavernTalkWords.answer(talk(TavernTalk.Subject.BARD, "citymustgrow:bard", view), TavernTalkWords.Topic.NEWS)))
                .containsExactly("citymustgrow.tavern.talk.bard.news.1");
    }

    @Test
    void the_act_is_asked_only_when_it_may_be_done_and_why_not_otherwise() {
        var open = view(TavernView.Verdict.OK, TavernView.Verdict.OK);
        assertThat(TavernTalkWords.act(talk(TavernTalk.Subject.BAND, "0", open))).contains(TavernAct.hire("v", 0));
        assertThat(TavernTalkWords.act(talk(TavernTalk.Subject.COMPANION, "osk", open))).contains(TavernAct.recruit("v", "osk"));
        assertThat(TavernTalkWords.act(talk(TavernTalk.Subject.BARD, "citymustgrow:bard", open)))
                .contains(TavernAct.listen("v", "citymustgrow:bard"));
        assertThat(TavernTalkWords.act(talk(TavernTalk.Subject.MERCHANT, "citymustgrow:travelling_merchant", open)))
                .contains(TavernAct.trade("v", "citymustgrow:travelling_merchant"));
        assertThat(TavernTalkWords.refused(talk(TavernTalk.Subject.BAND, "0", open))).isEmpty();
        assertThat(TavernTalkWords.price(talk(TavernTalk.Subject.BAND, "0", open))).contains(48);
        assertThat(TavernTalkWords.price(talk(TavernTalk.Subject.COMPANION, "osk", open))).contains(60);
        assertThat(TavernTalkWords.price(talk(TavernTalk.Subject.BARD, "citymustgrow:bard", open))).isEmpty();

        var shut = view(TavernView.Verdict.PURSE, TavernView.Verdict.LEVEL);
        assertThat(TavernTalkWords.act(talk(TavernTalk.Subject.BAND, "0", shut))).isEmpty();
        assertThat(TavernTalkWords.refused(talk(TavernTalk.Subject.BAND, "0", shut))).contains(TavernView.Verdict.PURSE);
        assertThat(TavernTalkWords.act(talk(TavernTalk.Subject.COMPANION, "osk", shut))).isEmpty();
        assertThat(TavernTalkWords.refused(talk(TavernTalk.Subject.COMPANION, "osk", shut))).contains(TavernView.Verdict.LEVEL);
        assertThat(keys(TavernTalkWords.answer(talk(TavernTalk.Subject.BAND, "0", shut), TavernTalkWords.Topic.TERMS)))
                .containsExactly("citymustgrow.tavern.talk.band.terms", "citymustgrow.tavern.verdict.purse");
        assertThat(TavernTalkWords.status(talk(TavernTalk.Subject.BAND, "0", shut)).getContents())
                .isEqualTo(new TranslatableContents("citymustgrow.tavern.verdict.purse", null, TranslatableContents.NO_ARGS));
        assertThat(((TranslatableContents) TavernTalkWords.status(talk(TavernTalk.Subject.COMPANION, "osk", open)).getContents()).getKey())
                .isEqualTo("citymustgrow.tavern.talk.wage");
        assertThat(TavernTalkWords.status(talk(TavernTalk.Subject.BARD, "citymustgrow:bard", open)).getString()).isEmpty();
        // Hired since: the band is gone from the tavern, and the talk says so.
        var gone = talk(TavernTalk.Subject.BAND, "5", open);
        assertThat(TavernTalkWords.refused(gone)).contains(TavernView.Verdict.GONE);
        assertThat(keys(TavernTalkWords.answer(gone, TavernTalkWords.Topic.WHO))).containsExactly("citymustgrow.tavern.verdict.gone");
    }

    @Test
    void the_same_speaker_says_it_the_same_way() {
        assertThat(TavernTalkWords.way("k", 7)).isEqualTo(TavernTalkWords.way("k", 7));
        assertThat(List.of(0, 1, 2, -1).stream().map(speaker -> TavernTalkWords.way("k", speaker)).toList())
                .containsExactly("k.1", "k.2", "k.3", "k.3");
        assertThat(TavernTalkWords.actKey(talk(TavernTalk.Subject.BOOKSELLER, "b", view(TavernView.Verdict.OK, TavernView.Verdict.OK))))
                .isEqualTo("citymustgrow.tavern.talk.act.bookseller");
        assertThat(TavernTalkWords.Topic.OTHERS.key()).isEqualTo("citymustgrow.tavern.talk.topic.others");
    }
}
