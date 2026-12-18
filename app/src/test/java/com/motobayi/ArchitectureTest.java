package com.motobayi;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * Mimari kuralları "dokümanda yazan" değil, derlemeyi kıran kurallar haline getirir.
 * Biri domain sınıfına JPA anotasyonu eklerse ya da iki modül döngüsel bağımlılık kurarsa CI kırmızı olur.
 *
 * <p>Hexagonal katmanlar (her modülün içinde):
 * <pre>
 *   adapter (web, persistence, messaging)  →  application (use case, port)  →  domain (saf iş kuralı)
 * </pre>
 * Oklar bağımlılık yönüdür; ters yön yasaktır.
 *
 * <p>{@code allowEmptyShould(true)}: modüller aşama aşama ekleniyor; henüz hiç sınıfı olmayan
 * bir katman için kural boş geçer ama kural yerinde durur.
 */
@AnalyzeClasses(packages = "com.motobayi", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule domainIsFrameworkFree = noClasses()
            .that().resideInAPackage("com.motobayi..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "org.springframework..", "jakarta.persistence..", "org.hibernate..",
                    "com.fasterxml.jackson..")
            .because("domain modeli framework'ten bağımsız, saf Java ile test edilebilir olmalı")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule domainDoesNotDependOnOuterLayers = noClasses()
            .that().resideInAPackage("com.motobayi..domain..")
            .should().dependOnClassesThat().resideInAnyPackage("..application..", "..adapter..")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule applicationDoesNotDependOnAdapters = noClasses()
            .that().resideInAPackage("com.motobayi..application..")
            .should().dependOnClassesThat().resideInAPackage("..adapter..")
            .because("use case'ler port arayüzlerine bağımlıdır, somut adapter'a değil")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule sharedKernelDependsOnNoBusinessModule = noClasses()
            .that().resideInAPackage("com.motobayi.shared..")
            .should().dependOnClassesThat().resideOutsideOfPackages("com.motobayi.shared..", "java..")
            .because("shared kernel herkesin bağımlı olduğu temeldir; kendisi kimseye bağımlı olamaz");

    @ArchTest
    static final ArchRule modulesAreFreeOfCycles = slices()
            .matching("com.motobayi.(*)..")
            .should().beFreeOfCycles();
}
