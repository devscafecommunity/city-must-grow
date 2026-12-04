package com.devscafe.citymustgrow.protocol;

import net.minecraft.network.FriendlyByteBuf;

/**
 * A versioned payload sent between server and client. Implementations stay data-only (no
 * Minecraft logic, no rendering): the loader modules wire these to their own networking
 * channel, {@code client-common} reacts to the ones it receives.
 */
public interface Message {

    void write(FriendlyByteBuf buffer);
}
