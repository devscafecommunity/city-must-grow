/**
 * Governance (decision direito-de-reinar): who governs a village ({@link
 * com.devscafe.citymustgrow.core.governance.Ruler}, asked through the {@link
 * com.devscafe.citymustgrow.core.governance.Governors} port), the realms the players found with the
 * Right to Rule ({@link com.devscafe.citymustgrow.core.governance.Realms}), and how a royal village
 * takes its king's rule day by day ({@link com.devscafe.citymustgrow.core.governance.Reigning}):
 * contentment read from tables of factors, and the ills that follow a bad reign (complaints,
 * famine, riots, revolt). Pure and deterministic: every roll is a {@code SimRandom} keyed by the
 * world, the village and the day.
 */
package com.devscafe.citymustgrow.core.governance;
