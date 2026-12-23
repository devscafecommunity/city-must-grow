/**
 * Apprenticeships (decision aprendizes): authored paths by which a player becomes a master's
 * apprentice in a craft, rises through the ranks by doing the craft, and obtains the profession.
 * Pure rules: a {@link com.devscafe.citymustgrow.core.apprentice.Craft} is data, a
 * {@link com.devscafe.citymustgrow.core.apprentice.Ledger} is one player's standing, and
 * {@link com.devscafe.citymustgrow.core.apprentice.Apprenticeships} moves it. What happens in the
 * world reaches the rules as {@link com.devscafe.citymustgrow.core.apprentice.CraftEvent}s, so a new
 * craft adds its own events without touching them.
 */
package com.devscafe.citymustgrow.core.apprentice;
