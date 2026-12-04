package com.devscafe.citymustgrow.common.connection;

import com.devscafe.citymustgrow.protocol.Handshake;
import java.util.function.Consumer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.network.ConfigurationTask;

/**
 * Configuration-phase task that tells a joining client which protocol this server speaks.
 *
 * <p>Plain vanilla {@link ConfigurationTask}, so both loaders queue the same instance: sending is
 * fire-and-forget (the client does not answer), and {@link #tick()} ends the task on the next
 * configuration tick, letting the vanilla queue move on.
 */
public final class HandshakeTask implements ConfigurationTask {

    public static final Type TYPE = new Type(Handshake.TYPE.id().toString());

    @Override
    public void start(Consumer<Packet<?>> sender) {
        sender.accept(new ClientboundCustomPayloadPacket(Handshake.current()));
    }

    @Override
    public boolean tick() {
        return true;
    }

    @Override
    public Type type() {
        return TYPE;
    }
}
