package com.payments.cqrs.architecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

class PackageBoundaryTest {

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.payments.cqrs");

    @Test
    void commandPackagesNeverDependOnQueryPackages() {
        noClasses()
                .that().resideInAPackage("com.payments.cqrs.command..")
                .should().dependOnClassesThat()
                .resideInAnyPackage(
                        "com.payments.cqrs.query.repository..",
                        "com.payments.cqrs.query.model..",
                        "com.payments.cqrs.query.projector..",
                        "com.payments.cqrs.query.dto..")
                .because("the command side must not import query-side persistence or models")
                .check(CLASSES);
    }

    @Test
    void queryPackagesNeverDependOnCommandPackages() {
        noClasses()
                .that().resideInAPackage("com.payments.cqrs.query..")
                .should().dependOnClassesThat()
                .resideInAnyPackage(
                        "com.payments.cqrs.command.model..",
                        "com.payments.cqrs.command.repository..",
                        "com.payments.cqrs.command.service..")
                .because("query projection must consume outbox payloads, not command model state")
                .check(CLASSES);
    }

    @Test
    void controllersNeverDependOnRepositories() {
        noClasses()
                .that().resideInAnyPackage(
                        "com.payments.cqrs.command.controller..",
                        "com.payments.cqrs.query.controller..")
                .should().dependOnClassesThat()
                .resideInAnyPackage(
                        "com.payments.cqrs.command.repository..",
                        "com.payments.cqrs.query.repository..")
                .because("controllers must call services rather than persistence adapters")
                .check(CLASSES);
    }
}
