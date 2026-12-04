package com.devscafe.citymustgrow.protocol;

/**
 * What the client may know about an actor ({@code citymustgrow:actor}) beyond what vanilla already
 * syncs (equipment, scale, custom name): the server-side entity implements it with synced data, the
 * client renderer reads it. Part of the wire contract: changing it bumps {@link ProtocolVersion}.
 */
public interface ActorView {

    /** Undyed brown, close to a plains villager's robe. */
    int DEFAULT_CLOTHES_COLOR = 0x8C6A4B;

    /** RGB the actor's clothes are dyed with, from its persona. */
    int clothesColor();
}
