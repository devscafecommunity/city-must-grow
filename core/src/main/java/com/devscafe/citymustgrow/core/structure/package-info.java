/**
 * The procedural structure generator (docs/decisions/procedural-structure-generator-v2.md): a
 * building is first decided as symbols (a {@link com.devscafe.citymustgrow.core.structure.Grid} of
 * {@link com.devscafe.citymustgrow.core.structure.Role}s), checked, and only then turned into a
 * {@link com.devscafe.citymustgrow.core.building.Blueprint} the village builds like any template.
 * A {@link com.devscafe.citymustgrow.core.structure.StructureRecipe} says it all again: the same
 * recipe always gives the same building, and the recipe is the blueprint's id.
 */
package com.devscafe.citymustgrow.core.structure;
