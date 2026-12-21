package com.devscafe.citymustgrow.client.quest;

import com.devscafe.citymustgrow.client.village.VillageNames;
import com.devscafe.citymustgrow.protocol.Spoken;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

/** A mission's words as the server sent them ({@link Spoken}), worded in the player's language: the journal's and the map's. */
public final class QuestWords {

    private QuestWords() {
    }

    public static Component of(Spoken line) {
        return line.key().isEmpty() ? Component.empty() : line.component(VillageNames::job, Language.getInstance().has(line.key()));
    }
}
