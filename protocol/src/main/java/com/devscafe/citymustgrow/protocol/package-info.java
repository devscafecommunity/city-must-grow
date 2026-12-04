/**
 * Versioned messages exchanged between server and client (e.g. a village's actors, their
 * personas, and the state screens need to render), and the codecs that (de)serialize them.
 *
 * <p>Pure payload shapes and vanilla network codecs only: no loader-specific networking API
 * (Fabric's or NeoForge's registration differs) and no rendering. {@code client-common} and the
 * two loader modules wire these messages to their own networking channel registration.
 */
package com.devscafe.citymustgrow.protocol;
