/**
 * Missions (decision missoes): born of a problem a village already has (two rivals, talk going
 * round), each the sum of an origin, a form, a twist and a choice with consequences. Pure and
 * deterministic: a {@link com.devscafe.citymustgrow.core.quest.QuestSource} reads the village and
 * proposes, the {@link com.devscafe.citymustgrow.core.quest.QuestBoard} picks what a village offers
 * these days, the {@link com.devscafe.citymustgrow.core.quest.QuestLog} keeps who took what and how it
 * went. The server applies the {@link com.devscafe.citymustgrow.core.quest.Effect}s.
 */
package com.devscafe.citymustgrow.core.quest;
