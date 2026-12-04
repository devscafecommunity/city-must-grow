package com.devscafe.citymustgrow.protocol;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** Payloads are shared verbatim by both loaders and both sides: vanilla network classes only. */
@AnalyzeClasses(packages = "com.devscafe.citymustgrow.protocol")
class ProtocolBoundaryTest {

    @ArchTest
    static final ArchRule payloads_never_touch_loaders_client_or_game_logic = noClasses()
            .should().dependOnClassesThat()
            .resideInAnyPackage(
                    "net.fabricmc..", "net.neoforged..",
                    "net.minecraft.client..", "com.mojang.blaze3d..",
                    "com.devscafe.citymustgrow.core..", "com.devscafe.citymustgrow.common..",
                    "com.devscafe.citymustgrow.client..");
}
