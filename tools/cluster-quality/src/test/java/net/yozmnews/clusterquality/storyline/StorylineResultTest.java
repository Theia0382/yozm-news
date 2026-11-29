package net.yozmnews.clusterquality.storyline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.yozmnews.clusterquality.common.Json;
import net.yozmnews.clusterquality.common.LabelError;

/**
 * 스토리라인 결과 파일 형식 · 실행 종류.
 */
class StorylineResultTest {

	static Map<String, Object> meta() {
		Map<String, Object> meta = new LinkedHashMap<>();
		meta.put("lineage", "e".repeat(64));
		meta.put("dump", "f".repeat(64));
		meta.put("method", "baseline");
		meta.put("createdAt", "2026-11-20T03:00:00Z");
		meta.put("eventCriteria", Map.of("upper", 0.8));
		meta.put("embeddingModel", "onnx/e5-small");
		meta.put("judgementModels", List.of("jev-a"));
		meta.put("linking", Map.of("window", 14L));
		return meta;
	}

	static Map<String, Object> result() {
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("format", 1L);
		result.put("meta", meta());
		result.put("storylines", List.of(Map.of("id", "s1", "articles", List.of(101L, 102L)),
			Map.of("id", "s2", "articles", List.of(103L))));
		result.put("relations", List.of(Map.of("source", "s1", "target", "s2", "kind", "FOLLOWS")));
		result.put("big", List.of(Map.of("storyline", "s1", "day", "2026-11-04")));
		return result;
	}

	static Map<String, Object> with(String key, Object value) {
		Map<String, Object> changed = new HashMap<>(result());
		changed.put(key, value);
		return changed;
	}

	static Map<String, Object> withMeta(String key, Object value) {
		Map<String, Object> changed = new HashMap<>(meta());
		changed.put(key, value);
		return with("meta", changed);
	}

	@TempDir
	Path directory;

	Result read(Map<String, Object> value) throws Exception {
		Path path = directory.resolve("result.json");
		Files.writeString(path, Json.write(value));
		return Result.read(path);
	}

	String problems(Map<String, Object> value) {
		Throwable error = catchThrowable(() -> read(value));
		assertThat(error).isInstanceOf(LabelError.class);
		return error.getMessage();
	}

	@Test
	void validResult() throws Exception {
		Result result = read(result());
		assertThat(result.meta()).isEqualTo(Map.of("lineage", "e".repeat(64), "dump", "f".repeat(64), "method", "baseline",
			"createdAt", "2026-11-20T03:00:00Z", "eventCriteria", Map.of("upper", new BigDecimal("0.8")),
			"embeddingModel", "onnx/e5-small", "judgementModels", List.of("jev-a"), "linking", Map.of("window", 14L)));
		assertThat(result.storylines()).isEqualTo(Map.of("s1", Set.of(101L, 102L), "s2", Set.of(103L)));
		assertThat(result.relations()).containsExactly(new Relation("s1", "s2", Relation.Kind.FOLLOWS));
		assertThat(result.big()).containsExactly(new Labels.BigMark("s1", LocalDate.of(2026, 11, 4)));
		// 같은 계보 위 다른 실행은 고정 덤프 표지가 없다(null)
		assertThat(read(withMeta("dump", null)).meta().get("dump")).isNull();
	}

	@Test
	void problemsAreCollected() {
		Map<String, Object> meta = new HashMap<>(meta());
		meta.remove("linking");
		Map<String, Object> value = with("meta", meta);
		value.put("storylines", List.of(Map.of("id", "s1", "articles", List.of(101L)), Map.of("id", "s1", "articles", List.of(102L)),
			Map.of("id", "s3", "articles", List.of()), Map.of("id", "s4", "articles", List.of(true)),
			Map.of("id", "", "articles", List.of(1L)), Map.of("id", "s5", "articles", List.of(7L, 7L))));
		value.put("relations", List.of(Map.of("source", "s1", "target", "s9", "kind", "FOLLOWS"),
			Map.of("source", "s1", "target", "s1", "kind", "CONTAINS"), Map.of("source", "s1", "target", "s9", "kind", "NEXT")));
		value.put("big", List.of(Map.of("storyline", "s9", "day", "2026-11-04"), Map.of("storyline", "s1", "day", "11-04")));
		String message = problems(value);
		for (String expected : List.of("meta 에 linking 가 없다", "storylines[1]: id s1 가 둘이다", "흐름 s3 에 기사가 없다",
			"storylines[3]: articles 가 기사 ID(정수) 배열이 아니다", "storylines[4]: id 가 빈 문자열", "흐름 s5 에 같은 기사가 둘이다",
			"relations[0]: 흐름 s9 가 storylines 에 없다", "relations[1]: 흐름 s1 가 자기 자신과 이어졌다",
			"relations[2]: kind 는 CONTAINS 이나 FOLLOWS 다", "big[0]: 흐름 's9' 가 storylines 에 없다", "big[1]: 날짜를 읽을 수 없다")) {
			assertThat(message).contains(expected);
		}
	}

	@Test
	void endsOfAnotherTypeAreProblems() {
		Map<String, Object> value = with("relations", List.of(Map.of("source", List.of("s1"), "target", "s2", "kind", "FOLLOWS"),
			Map.of("source", "s1", "target", "s2", "kind", List.of("FOLLOWS"))));
		value.put("big", List.of(Map.of("storyline", List.of("s1"), "day", "2026-11-04")));
		String message = problems(value);
		for (String expected : List.of("relations[0]: 흐름 ['s1'] 가 storylines 에 없다",
			"relations[1]: kind 는 CONTAINS 이나 FOLLOWS 다", "big[0]: 흐름 ['s1'] 가 storylines 에 없다")) {
			assertThat(message).contains(expected);
		}
	}

	@Test
	void metaShapes() {
		Map<String, Object> meta = new HashMap<>(meta());
		meta.put("eventCriteria", List.of());
		meta.put("judgementModels", "jev-a");
		meta.put("createdAt", "2026-11-20 03:00");
		meta.put("lineage", "");
		String message = problems(with("meta", meta));
		for (String key : List.of("meta.eventCriteria", "meta.judgementModels", "meta.lineage", "meta.createdAt")) {
			assertThat(message).contains(key);
		}
	}

	@Test
	void containmentThatLoopsIsAProblem() throws Exception {
		List<Object> storylines = List.of(Map.of("id", "s1", "articles", List.of(101L)), Map.of("id", "s2", "articles", List.of(102L)),
			Map.of("id", "s3", "articles", List.of(103L)));
		List<Object> loop = List.of(Map.of("source", "s1", "target", "s2", "kind", "CONTAINS"),
			Map.of("source", "s2", "target", "s3", "kind", "CONTAINS"), Map.of("source", "s3", "target", "s1", "kind", "CONTAINS"));
		Map<String, Object> looping = with("storylines", storylines);
		looping.put("relations", loop);
		assertThat(problems(looping)).contains("relations 의 CONTAINS 가 돌아 제자리로 온다 — s1 ⊃ s2 ⊃ s3 ⊃ s1");
		// 이어짐은 돌아도 받는다 — 닫지 않는 관계다. 하위의 상위가 둘이어도 받는다
		Map<String, Object> follows = with("storylines", storylines);
		follows.put("relations", List.of(Map.of("source", "s1", "target", "s2", "kind", "FOLLOWS"),
			Map.of("source", "s2", "target", "s3", "kind", "FOLLOWS"), Map.of("source", "s3", "target", "s1", "kind", "FOLLOWS")));
		assertThat(read(follows).relations()).hasSize(3);
		Map<String, Object> twoParents = with("storylines", storylines);
		twoParents.put("relations", List.of(Map.of("source", "s1", "target", "s3", "kind", "CONTAINS"),
			Map.of("source", "s2", "target", "s3", "kind", "CONTAINS")));
		assertThat(read(twoParents).relations()).hasSize(2);
	}

	@Test
	void formatVersion() {
		assertThat(problems(with("format", 2L))).contains("형식 2 이다 — 이 도구는 1 이다");
	}

	@Test
	void runKind() throws Exception {
		StorylineSample sample = StorylineLabelsTest.SAMPLE;
		assertThat(read(result()).runKind(sample)).isEqualTo(Result.RunKind.SAME_DUMP);
		assertThat(read(withMeta("dump", null)).runKind(sample)).isEqualTo(Result.RunKind.OTHER_RUN);
		assertThat(read(withMeta("dump", "d".repeat(64))).runKind(sample)).isEqualTo(Result.RunKind.OTHER_RUN);
		Result far = read(withMeta("lineage", "c".repeat(64)));
		assertThat(catchThrowable(() -> far.runKind(sample))).isInstanceOf(LabelError.class)
			.hasMessageContaining("다른 계보의 결과는 기사 ID 가 다른 기사일 수 있다");
	}
}
