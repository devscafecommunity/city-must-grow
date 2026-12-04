package com.devscafe.citymustgrow.common;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * {@code common} runs on dedicated servers, where client classes do not exist. It compiles against
 * the joined vanilla jar and shares one compile unit with {@code client-common} inside each loader,
 * so only this rule stops a client import from compiling fine and crashing a server at runtime.
 */
@AnalyzeClasses(packages = "com.devscafe.citymustgrow.common")
class ClientBoundaryTest {

    @ArchTest
    static final ArchRule common_never_touches_client_classes = noClasses()
            .should().dependOnClassesThat()
            .resideInAnyPackage("net.minecraft.client..", "com.mojang.blaze3d..", "com.devscafe.citymustgrow.client..");

    @ArchTest
    static final ArchRule common_never_touches_a_loader = noClasses()
            .should().dependOnClassesThat()
            .resideInAnyPackage("net.fabricmc..", "net.neoforged..");
}
