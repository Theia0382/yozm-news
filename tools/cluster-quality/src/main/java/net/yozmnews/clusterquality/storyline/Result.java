package net.yozmnews.clusterquality.storyline;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.yozmnews.clusterquality.common.Instants;
import net.yozmnews.clusterquality.common.Json;
import net.yozmnews.clusterquality.common.LabelError;
import net.yozmnews.clusterquality.common.PythonRepr;

/**
 * 스토리라인 결과 파일(JSON) — 후보 잇기 방법이 내는 결과. 형식은 운영 안내가 설명한다. 시스템의 판정(잇기 · 관계 · 큰 판정)은
 * 결과 파일로 받기만 한다 — 이 도구는 그 규칙을 계산하지 않는다.
 *
 * @param meta 결과를 만든 쪽이 적은 값(그대로 기록에 옮긴다)
 * @param storylines 스토리라인 ID → 그 스토리라인이 직접 가진 기사 ID — 포함의 상위에 하위의 기사를 다시 담지 않는다
 * @param relations 관계들
 * @param big 큰 표시
 */
public record Result(Map<String, Object> meta, Map<String, Set<Long>> storylines, Set<Relation> relations,
	Set<Labels.BigMark> big) {

	/** 결과 파일 형식 버전. */
	public static final int FORMAT = 1;

	/** {@code meta} 의 필수 키 — 사건 묶기 기준 · 모델 버전은 결과를 만든 쪽이 적는다(측정 때 읽으면 그때의 값이 된다). */
	public static final List<String> REQUIRED_META = List.of("lineage", "dump", "method", "createdAt", "eventCriteria",
		"embeddingModel", "judgementModels", "linking");

	/** 결과가 표본의 고정 덤프와 어떤 사이인가. */
	public enum RunKind {
		/** 표본의 고정 덤프 위에서 낸 결과 — 사건이 라벨과 같다. */
		SAME_DUMP,
		/** 같은 계보 덤프에서 되살린 다른 실행의 결과 — 기사 ID 로만 견준다. */
		OTHER_RUN
	}

	/**
	 * 계보 덤프가 다르면 멈춘다 — 기사 ID 가 다른 기사일 수 있다.
	 *
	 * @param sample 표본
	 * @return 고정 덤프가 같으면 {@link RunKind#SAME_DUMP}, 없거나 다르면 {@link RunKind#OTHER_RUN}
	 * @throws LabelError 계보 덤프가 다르다
	 */
	public RunKind runKind(StorylineSample sample) throws LabelError {
		if (!sample.lineage().sha256().equals(meta.get("lineage"))) {
			throw new LabelError("결과 파일의 계보 덤프 " + meta.get("lineage") + " 가 표본의 계보 덤프 "
				+ sample.lineage().sha256() + " 와 다르다 — 다른 계보의 결과는 기사 ID 가 다른 기사일 수 있다");
		}
		return sample.dump().sha256().equals(meta.get("dump")) ? RunKind.SAME_DUMP : RunKind.OTHER_RUN;
	}

	/**
	 * 결과 파일을 읽어 검증한다 — 형식 버전 · meta 필수 키 · 스토리라인 ID · 기사 ID · 관계 · 큰 표시. 어긋남을 모두 모은다.
	 *
	 * @param path 결과 파일
	 * @return 결과
	 * @throws LabelError 읽을 수 없거나 어긋났다
	 */
	public static Result read(Path path) throws LabelError {
		Object parsed;
		try {
			parsed = Json.read(path);
		}
		catch (IOException | Json.MalformedException error) {
			throw new LabelError(path + ": 읽을 수 없다 — " + error.getMessage());
		}
		String name = path.getFileName().toString();
		Map<String, Object> raw = Json.object(parsed);
		if (raw == null) {
			throw new LabelError(name + ": JSON 객체가 아니다");
		}
		if (!Long.valueOf(FORMAT).equals(raw.get("format"))) {
			throw new LabelError(name + ": 형식 " + PythonRepr.of(raw.get("format")) + " 이다 — 이 도구는 " + FORMAT + " 이다");
		}
		List<String> problems = new ArrayList<>();
		Map<String, Object> meta = meta(raw.get("meta"), name, problems);
		Map<String, Set<Long>> storylines = storylines(raw.get("storylines"), name, problems);
		Set<Relation> relations = relations(raw.get("relations"), storylines, name, problems);
		Set<Labels.BigMark> big = big(raw.get("big"), storylines, name, problems);
		if (!problems.isEmpty()) {
			throw new LabelError(problems);
		}
		return new Result(meta, storylines, relations, big);
	}

	private static Map<String, Object> meta(Object value, String name, List<String> problems) {
		Map<String, Object> meta = Json.object(value);
		if (meta == null) {
			problems.add(name + ": meta 가 객체가 아니다");
			return Map.of();
		}
		List<String> missing = REQUIRED_META.stream().filter(key -> !meta.containsKey(key)).toList();
		if (!missing.isEmpty()) {
			problems.add(name + ": meta 에 " + String.join(", ", missing) + " 가 없다");
			return meta;
		}
		Map<String, Boolean> checks = new LinkedHashMap<>();
		checks.put("lineage", meta.get("lineage") instanceof String text && !text.isEmpty());
		checks.put("dump", meta.get("dump") == null || meta.get("dump") instanceof String text && !text.isEmpty());
		checks.put("method", meta.get("method") instanceof String text && !text.isEmpty());
		checks.put("eventCriteria", Json.object(meta.get("eventCriteria")) != null);
		checks.put("embeddingModel", meta.get("embeddingModel") instanceof String);
		List<Object> models = Json.array(meta.get("judgementModels"));
		checks.put("judgementModels", models != null && models.stream().allMatch(model -> model instanceof String));
		checks.put("linking", Json.object(meta.get("linking")) != null);
		checks.forEach((key, ok) -> {
			if (!ok) {
				problems.add(name + ": meta." + key + " 의 꼴이 맞지 않다 — " + PythonRepr.of(meta.get(key)));
			}
		});
		try {
			Instants.parse(PythonRepr.text(meta.get("createdAt")));
		}
		catch (DateTimeParseException error) {
			problems.add(name + ": meta.createdAt 을 읽을 수 없다 — " + PythonRepr.of(meta.get("createdAt")));
		}
		return meta;
	}

	private static Map<String, Set<Long>> storylines(Object value, String name, List<String> problems) {
		List<Object> rows = Json.array(value);
		if (rows == null) {
			problems.add(name + ": storylines 가 배열이 아니다");
			return Map.of();
		}
		Map<String, Set<Long>> storylines = new LinkedHashMap<>();
		for (int index = 0; index < rows.size(); index++) {
			String where = name + ": storylines[" + index + "]";
			Map<String, Object> row = Json.object(rows.get(index));
			Object identifier = row == null ? null : row.get("id");
			List<Object> articles = row == null ? null : Json.array(row.get("articles"));
			if (!(identifier instanceof String id) || id.isEmpty()) {
				problems.add(where + ": id 가 빈 문자열이거나 문자열이 아니다");
				continue;
			}
			if (storylines.containsKey(id)) {
				problems.add(where + ": id " + id + " 가 둘이다");
				continue;
			}
			if (articles == null || !articles.stream().allMatch(article -> article instanceof Long)) {
				problems.add(where + ": articles 가 기사 ID(정수) 배열이 아니다");
				continue;
			}
			if (articles.isEmpty()) {
				problems.add(where + ": 흐름 " + id + " 에 기사가 없다");
				continue;
			}
			Set<Long> unique = new HashSet<>();
			articles.forEach(article -> unique.add((Long) article));
			if (unique.size() != articles.size()) {
				problems.add(where + ": 흐름 " + id + " 에 같은 기사가 둘이다");
				continue;
			}
			storylines.put(id, Set.copyOf(unique));
		}
		return storylines;
	}

	private static Set<Relation> relations(Object value, Map<String, Set<Long>> storylines, String name,
		List<String> problems) {
		List<Object> rows = Json.array(value);
		if (rows == null) {
			problems.add(name + ": relations 가 배열이 아니다");
			return Set.of();
		}
		Set<Relation> relations = new HashSet<>();
		for (int index = 0; index < rows.size(); index++) {
			String where = name + ": relations[" + index + "]";
			Map<String, Object> row = Json.object(rows.get(index));
			if (row == null) {
				problems.add(where + ": 객체가 아니다");
				continue;
			}
			Relation.Kind kind = Relation.kindOf(row.get("kind"));
			if (kind == null) {
				problems.add(where + ": kind 는 CONTAINS 이나 FOLLOWS 다 — " + PythonRepr.of(row.get("kind")));
				continue;
			}
			List<String> unknown = new ArrayList<>();
			for (Object end : new Object[] {row.get("source"), row.get("target")}) {
				if (!(end instanceof String text) || !storylines.containsKey(text)) {
					unknown.add(PythonRepr.text(end));
				}
			}
			if (!unknown.isEmpty()) {
				problems.add(where + ": 흐름 " + String.join(", ", unknown) + " 가 storylines 에 없다");
				continue;
			}
			String source = (String) row.get("source");
			String target = (String) row.get("target");
			if (source.equals(target)) {
				problems.add(where + ": 흐름 " + source + " 가 자기 자신과 이어졌다");
				continue;
			}
			if (!relations.add(new Relation(source, target, kind))) {
				problems.add(where + ": 같은 관계가 둘이다");
			}
		}
		List<String> cycle = Relation.cycle(relations);
		if (!cycle.isEmpty()) {
			problems.add(name + ": relations 의 CONTAINS 가 돌아 제자리로 온다 — " + String.join(" ⊃ ", cycle));
		}
		return relations;
	}

	private static Set<Labels.BigMark> big(Object value, Map<String, Set<Long>> storylines, String name,
		List<String> problems) {
		List<Object> rows = Json.array(value);
		if (rows == null) {
			problems.add(name + ": big 이 배열이 아니다");
			return Set.of();
		}
		Set<Labels.BigMark> marks = new HashSet<>();
		for (int index = 0; index < rows.size(); index++) {
			String where = name + ": big[" + index + "]";
			Map<String, Object> row = Json.object(rows.get(index));
			Object storyline = row == null ? null : row.get("storyline");
			if (!(storyline instanceof String id) || !storylines.containsKey(id)) {
				problems.add(where + ": 흐름 " + PythonRepr.of(storyline) + " 가 storylines 에 없다");
				continue;
			}
			LocalDate day;
			try {
				day = LocalDate.parse(PythonRepr.text(row.get("day")));
			}
			catch (DateTimeParseException error) {
				problems.add(where + ": 날짜를 읽을 수 없다 — " + PythonRepr.of(row.get("day")));
				continue;
			}
			if (!marks.add(new Labels.BigMark(id, day))) {
				problems.add(where + ": (" + id + ", " + day + ") 가 둘이다");
			}
		}
		return marks;
	}
}
