package com.miledock;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

class ArchitectureTest {
    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(new ImportOption.DoNotIncludeTests()).importPackages("com.miledock");

    @Test
    void dependenciesPointInwards() {
        forbid("..common..", "..framework..", "com.miledock.module..");
        forbid("..framework..", "com.miledock.module..");
        forbid("..controller..", "..mapper..", "..service.impl..", "com.baomidou..");
        forbid("..service..", "..controller..");
        forbid("..mapper..", "..controller..", "..service..");
        forbid("..domain..", "..controller..", "..service..", "..mapper..", "..framework..",
                "org.springframework..", "com.baomidou..", "org.apache.ibatis..", "java.sql..", "jakarta.servlet..");
    }

    @Test
    void crossModuleDependenciesUseServiceInterfacesOrDtos() {
        String prefix = "com.miledock.module.";
        for (var source : CLASSES) {
            if (!source.getPackageName().startsWith(prefix)) {
                continue;
            }
            String module = source.getPackageName().substring(prefix.length()).split("\\.")[0];
            for (var dependency : source.getDirectDependenciesFromSelf()) {
                var target = dependency.getTargetClass();
                String name = target.getPackageName();
                if (name.startsWith(prefix) && !name.startsWith(prefix + module + ".")) {
                    String relative = name.substring(prefix.length());
                    boolean service = target.isInterface() && relative.matches("[^.]+\\.service");
                    boolean dto = relative.matches("[^.]+\\.api\\.dto");
                    assertThat(service || dto).as(dependency.getDescription()).isTrue();
                }
            }
        }
    }

    private void forbid(String source, String... targets) {
        noClasses().that().resideInAPackage("com.miledock" + source)
                .should().dependOnClassesThat().resideInAnyPackage(targets).check(CLASSES);
    }
}
