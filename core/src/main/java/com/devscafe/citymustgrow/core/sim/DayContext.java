package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.core.kernel.SimRandom;

/** Inputs shared by every system while simulating one in-game day of one village. */
public record DayContext(long day, SimRandom random) {
}
