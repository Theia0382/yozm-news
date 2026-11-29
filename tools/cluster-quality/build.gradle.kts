// 군집 품질 도구 — 사건 묶기 · 스토리라인 잇기를 정답 라벨과 견준다. 사용법은 docs/operations 의 운영 안내.
// 독립 빌드이고 백엔드 wrapper 로 돈다: backend/gradlew -p tools/cluster-quality <태스크>
plugins {
	application
}

group = "net.yozmnews"
version = "0.0.1-SNAPSHOT"
description = "요즘뉴스 군집 품질 도구"

java {
	toolchain {
		// tools/Dockerfile 의 JDK 이미지 태그와 같아야 한다 — docs/development/infrastructure.md "이미지"
		languageVersion = JavaLanguageVersion.of(25)
	}
}

repositories {
	mavenCentral()
}

dependencies {
	// JSON 읽기(트리 · 실수는 BigDecimal) — 백엔드의 Spring Boot 가 관리하는 판과 같은 판으로 직접 고정한다
	implementation("tools.jackson.core:jackson-databind:3.1.7")
	testImplementation(platform("org.junit:junit-bom:6.0.3"))
	testImplementation("org.junit.jupiter:junit-jupiter")
	// 단언 — 백엔드의 Spring Boot 가 관리하는 판과 같은 판으로 직접 고정한다
	testImplementation("org.assertj:assertj-core:3.27.7")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

application {
	mainClass = "net.yozmnews.clusterquality.Main"
	applicationName = "cluster-quality"
}

// 시험이 읽는 저장소 파일 — 결선은 docs/development/infrastructure.md "테스트가 저장소 파일을 읽는 결선"
val openApiSpecFile = layout.projectDirectory.file("../../api/openapi.json")
val eventGuideFile = layout.projectDirectory.file("../../docs/operations/event-clustering-quality.md")
val storylineGuideFile = layout.projectDirectory.file("../../docs/operations/storyline-quality.md")

tasks.withType<Test> {
	useJUnitPlatform()
	inputs.file(openApiSpecFile).withPropertyName("openApiSpecFile").withPathSensitivity(PathSensitivity.NONE)
	systemProperty("yozmnews.openapi-spec-file", openApiSpecFile.asFile.path)
	inputs.file(eventGuideFile).withPropertyName("eventGuideFile").withPathSensitivity(PathSensitivity.NONE)
	systemProperty("yozmnews.event-guide-file", eventGuideFile.asFile.path)
	inputs.file(storylineGuideFile).withPropertyName("storylineGuideFile").withPathSensitivity(PathSensitivity.NONE)
	systemProperty("yozmnews.storyline-guide-file", storylineGuideFile.asFile.path)
	// 출력 문자 집합이 로캘에 기대지 않게 한다 — 도구의 main 도 UTF-8 로 연다
	jvmArgs("-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")
}

tasks.withType<JavaCompile>().configureEach {
	options.encoding = "UTF-8"
}

// Javadoc 형식 검사 — 누락은 보지 않는다. 백엔드와 같은 꼴(ADR-0039)
val doclint = "Xdoclint:all,-missing"

tasks.withType<JavaCompile>().configureEach {
	options.compilerArgs.add("-$doclint")
}

val javadocTest = tasks.register<Javadoc>("javadocTest") {
	description = "테스트 소스의 Javadoc 형식을 검사한다."
	group = "verification"
	source = sourceSets["test"].allJava
	classpath = sourceSets["test"].compileClasspath + sourceSets["test"].output
	setDestinationDir(layout.buildDirectory.dir("docs/javadoc-test").get().asFile)
}

tasks.withType<Javadoc>().configureEach {
	(options as StandardJavadocDocletOptions).apply {
		encoding = "UTF-8"
		addBooleanOption(doclint, true)
		addBooleanOption("Werror", true)
		addBooleanOption("private", true)
	}
}

tasks.named("check") {
	dependsOn(tasks.named("javadoc"), javadocTest)
}

// 실행 스크립트가 표준 출력을 UTF-8 로 연다(로캘 없는 컨테이너에서도 한국어가 깨지지 않게)
tasks.named<CreateStartScripts>("startScripts") {
	defaultJvmOpts = listOf("-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")
}
