/**
 * Bandits (decision bandidos-e-desvantagem): when a traveller meets a band ({@link
 * com.devscafe.citymustgrow.core.bandit.EncounterOdds}, never constant, sparing the new and those on
 * a village's land), what the band is made of ({@link com.devscafe.citymustgrow.core.bandit.BanditBand}),
 * where the hideouts are ({@link com.devscafe.citymustgrow.core.bandit.HutSites}) and how one is
 * built ({@link com.devscafe.citymustgrow.core.bandit.HutPlan}), and which villages round a hideout
 * are raided ({@link com.devscafe.citymustgrow.core.bandit.HutRaids}). What a band does on meeting
 * its target is the power comparison's ({@code core.power}). Pure and deterministic: every roll is a
 * {@code SimRandom} keyed by the world, the player or village, and the day.
 */
package com.devscafe.citymustgrow.core.bandit;
