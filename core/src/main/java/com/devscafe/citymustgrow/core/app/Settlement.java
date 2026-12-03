package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;

/**
 * What an adapter observed in the world: a meeting point (bell), the homes (beds) around it
 * and the villagers living there.
 */
public record Settlement(Position meetingPoint, int homes, int residents, Landscape landscape) {
}
