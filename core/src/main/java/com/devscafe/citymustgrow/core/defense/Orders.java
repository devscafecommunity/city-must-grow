package com.devscafe.citymustgrow.core.defense;

import java.util.List;

/** What every guard and every endangered villager of a village should do now, by id. */
public record Orders(List<GuardOrder> guards, List<CivilianOrder> civilians) {
}
