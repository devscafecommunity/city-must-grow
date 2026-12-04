/**
 * Payloads exchanged between server and client and their codecs: vanilla
 * {@link net.minecraft.network.protocol.common.custom.CustomPacketPayload} records with a
 * {@link net.minecraft.network.codec.StreamCodec}, on channels versioned by
 * {@link com.devscafe.citymustgrow.protocol.ProtocolVersion}.
 *
 * <p>Also what the client may read of the mod's own entities beyond vanilla sync
 * ({@link com.devscafe.citymustgrow.protocol.ActorView}): the server entity implements it, the
 * client renderer is generic over it.
 *
 * <p>Pure payload shapes only: no loader networking API (each loader registers these on its own
 * channel registry), no game logic and no rendering.
 */
package com.devscafe.citymustgrow.protocol;
