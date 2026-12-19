package com.motobayi;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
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
                    "com.fasterxml.jackson..", "tools.jackson..")   // Jackson 3'ün paketi tools.jackson; ek açıklamaları eski pakette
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

    /** Platform altyapısı (mesajlaşma) iş modüllerini tanımaz: modüller onu kullanır, tersi olmaz. */
    @ArchTest
    static final ArchRule platformDependsOnNoBusinessModule = noClasses()
            .that().resideInAPackage("com.motobayi.platform..")
            .should().dependOnClassesThat().resideInAnyPackage("com.motobayi.identity..", "com.motobayi.catalog..",
                    "com.motobayi.inventory..", "com.motobayi.service..", "com.motobayi.warranty..",
                    "com.motobayi.accounting..", "com.motobayi.reporting..")
            .because("altyapı iş kurallarından bağımsız kalmalı; aksi halde her iş modülü değişikliği altyapıyı da etkiler");

    /**
     * Modül sınırı: bir iş modülü, başka bir modülün yalnızca {@code api} paketini kullanabilir.
     * Örn. ileride service modülü identity'nin {@code CurrentUserProvider}'ını kullanabilir,
     * ama {@code identity.domain.Role} ya da {@code identity.adapter...} sınıflarına dokunamaz.
     */
    @ArchTest
    static final ArchRule modulesTalkOnlyThroughPublicApi = classes()
            .that().resideInAPackage("com.motobayi..")
            .should(new ArchCondition<>("başka modüllere yalnızca api paketi üzerinden erişmeli") {
                @Override
                public void check(JavaClass origin, ConditionEvents events) {
                    String from = moduleOf(origin);
                    if (from == null) return;
                    for (Dependency d : origin.getDirectDependenciesFromSelf()) {
                        JavaClass target = d.getTargetClass();
                        String to = moduleOf(target);
                        if (to != null && !to.equals(from)
                                && !target.getPackageName().startsWith("com.motobayi." + to + ".api")) {
                            events.add(SimpleConditionEvent.violated(d, d.getDescription()));
                        }
                    }
                }
            });

    /** com.motobayi.&lt;modül&gt;... → modül adı; shared, bootstrap, platform ve kök paket modül sayılmaz. */
    private static String moduleOf(JavaClass c) {
        String pkg = c.getPackageName();
        if (!pkg.startsWith("com.motobayi.")) return null;
        String module = pkg.substring("com.motobayi.".length()).split("\\.")[0];
        return switch (module) {
            case "shared", "bootstrap", "platform" -> null;
            default -> module;
        };
    }

    @ArchTest
    static final ArchRule modulesAreFreeOfCycles = slices()
            .matching("com.motobayi.(*)..")
            .should().beFreeOfCycles();
}
