package com.example.mall;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.library.Architectures;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@AnalyzeClasses(packages = "com.example.mall", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureGuardrailTest {

    private static final String PG_CLIENT = "com.example.mall.domain.payment.client.PgClient";

    // 1. 도메인 격리
    @ArchTest
    static final ArchRule payment_isolated_from_order_and_product = noClasses()
            .that().resideInAPackage("..domain.payment..")
            .should().dependOnClassesThat().resideInAnyPackage("..domain.order..", "..domain.product..");

    @ArchTest
    static final ArchRule order_and_product_do_not_depend_on_each_other = noClasses()
            .that().resideInAPackage("..domain.order..")
            .should().dependOnClassesThat().resideInAnyPackage("..domain.product..", "..domain.payment..");

    @ArchTest
    static final ArchRule product_does_not_depend_on_order_or_payment = noClasses()
            .that().resideInAPackage("..domain.product..")
            .should().dependOnClassesThat().resideInAnyPackage("..domain.order..", "..domain.payment..");

    // 2. 계층 단방향 흐름
    @ArchTest
    static final ArchRule layers_are_one_directional = Architectures.layeredArchitecture()
            .consideringOnlyDependenciesInLayers().withOptionalLayers(true)
            .layer("Controller").definedBy("..controller..")
            .layer("Service").definedBy("..service..")
            .layer("Repository").definedBy("..repository..")
            .layer("Entity").definedBy("..entity..")
            .whereLayer("Controller").mayNotBeAccessedByAnyLayer()
            .whereLayer("Service").mayOnlyBeAccessedByLayers("Controller")
            .whereLayer("Repository").mayOnlyBeAccessedByLayers("Service")
            .whereLayer("Entity").mayOnlyBeAccessedByLayers("Service", "Repository");

    @ArchTest
    static final ArchRule controllers_do_not_use_entities_directly = noClasses()
            .that().resideInAPackage("..controller..")
            .should().dependOnClassesThat().resideInAPackage("..entity..");

    // 3. 트랜잭션 오염 방지 (PG 호출은 @Transactional 밖)
    @ArchTest
    static final ArchRule transactional_classes_do_not_use_pg_client = noClasses()
            .that().areAnnotatedWith(Transactional.class)
            .should().dependOnClassesThat().haveFullyQualifiedName(PG_CLIENT);

    @ArchTest
    static final ArchRule transactional_methods_do_not_call_pg_client = methods()
            .that().areAnnotatedWith(Transactional.class)
            .should(notCallPgClient());

    // 4. 락 AOP 및 중첩 트랜잭션 금지
    @ArchTest
    static final ArchRule no_custom_lock_annotation = noClasses()
            .should().haveSimpleName("DistributedLock");

    @ArchTest
    static final ArchRule no_nested_new_transactions = methods()
            .that().areAnnotatedWith(Transactional.class)
            .should(notDeclareNewTransaction());

    @ArchTest
    static final ArchRule no_nested_new_transactions_on_classes = classes()
            .that().areAnnotatedWith(Transactional.class)
            .should(classNotDeclareNewTransaction());

    // 5. DTO/Port 불변 record 강제
    @ArchTest
    static final ArchRule dtos_and_ports_are_records = classes()
            .that().resideInAnyPackage("..dto..", "com.example.mall.port..")
            .and().areNotInterfaces()
            .and().areNotEnums()
            .and().areNotAssignableTo(Throwable.class)
            .should().beRecords();

    private static ArchCondition<JavaMethod> notCallPgClient() {
        return new ArchCondition<>("not call the PG client") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                method.getCallsFromSelf().stream()
                        .filter(call -> call.getTargetOwner().isAssignableTo(PG_CLIENT))
                        .forEach(call -> events.add(SimpleConditionEvent.violated(method,
                                method.getFullName() + " calls PG inside @Transactional")));
            }
        };
    }

    private static ArchCondition<JavaMethod> notDeclareNewTransaction() {
        return new ArchCondition<>("not declare a new-transaction propagation") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                Transactional tx = method.getAnnotationOfType(Transactional.class);
                if (tx.propagation() == newTransaction()) {
                    events.add(SimpleConditionEvent.violated(method, method.getFullName() + " opens a new transaction"));
                }
            }
        };
    }

    private static ArchCondition<JavaClass> classNotDeclareNewTransaction() {
        return new ArchCondition<>("not declare a new-transaction propagation") {
            @Override
            public void check(JavaClass clazz, ConditionEvents events) {
                Transactional tx = clazz.getAnnotationOfType(Transactional.class);
                if (tx.propagation() == newTransaction()) {
                    events.add(SimpleConditionEvent.violated(clazz, clazz.getName() + " opens a new transaction"));
                }
            }
        };
    }

    private static Propagation newTransaction() {
        return Propagation.valueOf("REQUIRES" + "_NEW");
    }
}
