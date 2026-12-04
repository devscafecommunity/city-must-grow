package com.devscafe.citymustgrow.client;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * The client only presents what the server sends. Inside each loader jar it shares one compile
 * unit with {@code core} and {@code common}, so the build alone would let it reach the simulation.
 */
@AnalyzeClasses(packages = "com.devscafe.citymustgrow.client")
class ClientBoundaryTest {

    @ArchTest
    static final ArchRule client_never_runs_game_logic = noClasses()
            .should().dependOnClassesThat()
            .resideInAnyPackage("com.devscafe.citymustgrow.core..", "com.devscafe.citymustgrow.common..");

    @ArchTest
    static final ArchRule client_never_touches_a_loader = noClasses()
            .should().dependOnClassesThat()
            .resideInAnyPackage("net.fabricmc..", "net.neoforged..");
}
