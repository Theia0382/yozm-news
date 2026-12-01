package net.yozmnews;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.Repository;

/**
 * {@code domain} 저장소의 SQL 봉인 — {@code domain} 패키지의 Spring Data 저장소는 파생 쿼리와 {@code @Lock} 까지만 쓰고 SQL 문을 갖지
 * 않는다. SQL 문은 {@code adapter/out/persistence} 의 {@code JdbcClient} 구현에 둔다.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DomainRepositoryQueryTests {

	/** 대상이 있음을 보이는 저장소 하나 — 규칙이 빈 집합에서 통과하지 않게 한다 */
	private static final String SAMPLE_REPOSITORY = "net.yozmnews.report.domain.report.ReportRepository";

	/** main 클래스 — 이 시험 클래스의 수명 동안만 든다(docs/development/infrastructure.md "테스트 JVM") */
	private final JavaClasses classes = new ClassFileImporter()
		.withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
		.importPackages("net.yozmnews");

	@Test
	void domainRepositoriesAreImported() {
		assertThat(this.classes.stream()
			.filter(type -> type.getPackageName().contains(".domain"))
			.filter(type -> type.isInterface() && type.isAssignableTo(Repository.class))
			.map(JavaClass::getFullName)).contains(SAMPLE_REPOSITORY);
	}

	@Test
	void domainMethodsCarryNoQuery() {
		noMethods().that()
			.areDeclaredInClassesThat()
			.resideInAPackage("..domain..")
			.should()
			.beAnnotatedWith(Query.class)
			.check(this.classes);
	}

	@Test
	void domainMethodsCarryNoModifying() {
		noMethods().that()
			.areDeclaredInClassesThat()
			.resideInAPackage("..domain..")
			.should()
			.beAnnotatedWith(Modifying.class)
			.check(this.classes);
	}

}
