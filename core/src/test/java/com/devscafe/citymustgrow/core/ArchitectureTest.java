package com.devscafe.citymustgrow.core;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** Guards the dependency rules from docs/architecture.md for the pure Java modules. */
@AnalyzeClasses(
        packages = {"com.devscafe.citymustgrow.api", "com.devscafe.citymustgrow.core"},
        importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule pure_java_modules_never_touch_minecraft_or_loaders = noClasses()
            .should().dependOnClassesThat()
            .resideInAnyPackage("net.minecraft..", "com.mojang..", "net.fabricmc..", "net.neoforged..");

    @ArchTest
    static final ArchRule api_never_depends_on_implementation = noClasses()
            .that().resideInAPackage("com.devscafe.citymustgrow.api..")
            .should().dependOnClassesThat()
            .resideInAnyPackage("com.devscafe.citymustgrow.core..", "com.devscafe.citymustgrow.common..");
}
