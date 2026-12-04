package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.UUID;

/** A hostile the village knows about: where it was last reported and when. */
public record Threat(UUID id, Position position, long lastReported) {
}
