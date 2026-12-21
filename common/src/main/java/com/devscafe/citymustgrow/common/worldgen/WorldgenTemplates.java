package com.devscafe.citymustgrow.common.worldgen;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.building.TemplateBlueprints;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * The buildings only a template makes (the archer tower), read for the world's generation: a
 * village grown before anyone found it raises them like any other, from the blueprint a builder
 * reads later ({@link TemplateBlueprints#template}), so the village repairs what was placed. Read
 * once per template and server run (the generation asks from many threads).
 */
final class WorldgenTemplates {

    private static final Map<StructureTemplateManager, Map<ResourceId, Optional<TemplateBlueprints.Loaded>>> READ =
            Collections.synchronizedMap(new WeakHashMap<>());

    private WorldgenTemplates() {
    }

    /** The template {@code id} as a builder reads it, if {@code templates} has it. */
    static Optional<TemplateBlueprints.Loaded> find(StructureTemplateManager templates, ResourceId id) {
        return READ.computeIfAbsent(templates, manager -> new ConcurrentHashMap<>())
                .computeIfAbsent(id, template -> TemplateBlueprints.template(BuiltInRegistries.BLOCK, templates, template));
    }
}
