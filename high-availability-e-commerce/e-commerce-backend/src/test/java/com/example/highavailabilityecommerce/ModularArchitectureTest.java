package com.example.highavailabilityecommerce;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(packages = "com.example.highavailabilityecommerce")
class ModularArchitectureTest {

    @ArchTest
    static final ArchRule ORDER_USES_PUBLIC_FEATURE_CONTRACTS = noClasses()
            .that().resideInAPackage("..order..")
            .should().accessClassesThat().resideInAnyPackage(
                    "..product.domain..",
                    "..product.repository..",
                    "..inventory.domain..",
                    "..inventory.repository..",
                    "..cart.domain..",
                    "..cart.repository.."
            );

    @ArchTest
    static final ArchRule PRODUCT_DOES_NOT_ACCESS_INVENTORY_PERSISTENCE = noClasses()
            .that().resideInAPackage("..product..")
            .should().accessClassesThat().resideInAnyPackage(
                    "..inventory.domain..",
                    "..inventory.repository.."
            );

    @ArchTest
    static final ArchRule CART_DOES_NOT_ACCESS_OTHER_FEATURE_PERSISTENCE = noClasses()
            .that().resideInAPackage("..cart..")
            .should().accessClassesThat().resideInAnyPackage(
                    "..product.domain..",
                    "..product.repository..",
                    "..inventory.domain..",
                    "..inventory.repository..",
                    "..order.domain..",
                    "..order.repository.."
            );
}

