package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.stream.Stream;

/** A kind of gathering work: where it can be done around a village. One per job. */
public interface WorkSource {

    /** Worksites within {@code radius} blocks of {@code around}, nearest first (lazy). */
    Stream<Worksite> worksitesNear(Position around, int radius);
}
