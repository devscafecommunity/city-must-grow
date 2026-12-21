/**
 * The village's days told in prose (decision {@code lore-e-cronicas.md}): what was seen and who
 * fell each day is kept in a {@link com.devscafe.citymustgrow.core.chronicle.DayLedger}, and at
 * reading time the {@link com.devscafe.citymustgrow.core.chronicle.DayComposer} turns each day's
 * ledger and chronicle entries into a page of phrases: translation keys and their facts, worded by
 * the client in the player's language. Pure and deterministic: the same days always read the same.
 */
package com.devscafe.citymustgrow.core.chronicle;
