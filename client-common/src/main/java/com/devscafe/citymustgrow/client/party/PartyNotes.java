package com.devscafe.citymustgrow.client.party;

import com.devscafe.citymustgrow.protocol.PartyAct;
import com.devscafe.citymustgrow.protocol.PartyView;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The party the client last had from the server (decision mestre-da-caravana), for the companion's
 * gear menu (which opens from the vanilla menu packet and knows only an index into it), and the way
 * back to the server, so closing the gear menu returns to the party screen.
 */
public final class PartyNotes {

    private static volatile PartyView latest = new PartyView(true, 0, 0, 0, 0, false, List.of(), List.of(), "");
    private static volatile Consumer<CustomPacketPayload> server = payload -> { };

    private PartyNotes() {
    }

    /** The server sent the party: kept, with how to answer it. */
    public static void received(PartyView view, Consumer<CustomPacketPayload> answer) {
        latest = view;
        server = answer;
    }

    public static PartyView latest() {
        return latest;
    }

    /** The member at {@code index} of the party last sent, if there is one. */
    public static Optional<PartyView.Member> member(int index) {
        var members = latest.members();
        return index >= 0 && index < members.size() ? Optional.of(members.get(index)) : Optional.empty();
    }

    /** Asks the server for the party again (back to its screen). */
    public static void reopen() {
        server.accept(PartyAct.open());
    }
}
