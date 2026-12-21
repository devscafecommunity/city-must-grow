/**
 * Battle orders for the troops under a player's command, Mount &amp; Blade's way (decision formacoes):
 * groups by class of troop ({@link Group}, {@link TroopClass}), the orders given to a group
 * ({@link Order}), what each class is doing as a result ({@link Stance}, {@link Formations}), and where
 * each soldier stands ({@link Shape}, {@link Deployment}). Pure and deterministic: the same orders,
 * the same men and the same ground always give the same posts.
 */
package com.devscafe.citymustgrow.core.formation;
