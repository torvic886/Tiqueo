package com.tiqueo;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.springframework.stereotype.Repository;
import org.springframework.web.bind.annotation.RestController;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

import jakarta.persistence.Entity;

/**
 * Reglas de arquitectura del monolito modular (04_ARQUITECTURA §3.1 y §3.2, D-33).
 *
 * <ul>
 *   <li>Base {@code com.tiqueo}; un paquete por módulo ({@code com.tiqueo.<modulo>}).</li>
 *   <li>API pública del módulo en su raíz; dentro: {@code api}, {@code dominio}, {@code infra} y, en módulos
 *       transversales, {@code config} y {@code error}.</li>
 *   <li>Sin ciclos entre módulos; ningún módulo usa los controladores ni los repositorios de otro;
 *       {@code compartido} no depende de ningún otro módulo.</li>
 * </ul>
 */
class ArquitecturaTest {

    private static final String BASE = "com.tiqueo";

    private static final JavaClasses CLASES = new ClassFileImporter()
        .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
        .importPackages(BASE);

    @Test
    void cadaClaseEstaEnUnaCapaPermitida() {
        classes().should().resideInAnyPackage(
                BASE, BASE + ".*",
                BASE + ".*.api..", BASE + ".*.dominio..", BASE + ".*.infra..",
                BASE + ".*.config..", BASE + ".*.error..")
            .because("cada módulo separa API pública, api, dominio e infra (04_ARQUITECTURA §3.2)")
            .check(CLASES);
    }

    @Test
    void sinCiclosEntreModulos() {
        slices().matching(BASE + ".(*)..").should().beFreeOfCycles().check(CLASES);
    }

    @Test
    void lasEntidadesVivenEnDominio() {
        classes().that().areAnnotatedWith(Entity.class).should().resideInAPackage("..dominio..").check(CLASES);
    }

    @Test
    void losControladoresVivenEnApi() {
        classes().that().areAnnotatedWith(RestController.class).should().resideInAPackage("..api..").check(CLASES);
    }

    @Test
    void losRepositoriosVivenEnInfra() {
        classes().that().areAnnotatedWith(Repository.class)
            .or().areAssignableTo(org.springframework.data.repository.Repository.class)
            .should().resideInAPackage("..infra..")
            .check(CLASES);
    }

    @Test
    void compartidoNoDependeDeOtrosModulos() {
        noClasses().that().resideInAPackage(BASE + ".compartido..")
            .should().dependOnClassesThat().resideInAnyPackage(modulosExcepto("compartido"))
            .check(CLASES);
    }

    /** Ningún módulo entra en {@code api} ni {@code infra} de otro: solo usa su API pública. */
    @TestFactory
    Iterable<DynamicTest> ningunModuloUsaLaApiNiLaInfraDeOtro() {
        return modulos().stream().map(modulo -> DynamicTest.dynamicTest(modulo, () ->
            noClasses().that().resideOutsideOfPackage(BASE + "." + modulo + "..")
                .should().dependOnClassesThat().resideInAnyPackage(
                    BASE + "." + modulo + ".api..", BASE + "." + modulo + ".infra..")
                .allowEmptyShould(true)
                .check(CLASES)))
            .toList();
    }

    private static Set<String> modulos() {
        Set<String> modulos = new TreeSet<>();
        CLASES.forEach(clase -> {
            String paquete = clase.getPackageName();
            if (paquete.startsWith(BASE + ".")) {
                modulos.add(paquete.substring(BASE.length() + 1).split("\\.")[0]);
            }
        });
        return modulos;
    }

    private static String[] modulosExcepto(String excluido) {
        return modulos().stream().filter(m -> !m.equals(excluido)).map(m -> BASE + "." + m + "..")
            .toArray(String[]::new);
    }
}
