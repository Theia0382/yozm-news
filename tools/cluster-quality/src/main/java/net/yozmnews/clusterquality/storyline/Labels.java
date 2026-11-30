package net.yozmnews.clusterquality.storyline;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.yozmnews.clusterquality.common.CodePoints;
import net.yozmnews.clusterquality.common.DataFiles;
import net.yozmnews.clusterquality.common.Json;
import net.yozmnews.clusterquality.common.LabelError;
import net.yozmnews.clusterquality.common.PythonRepr;

/**
 * 라벨러가 적은 정답 {@code labels.json} — 흐름 표지 · 관계 · 큰 표시 · 사건마다의 소속.
 *
 * <p>꼴은 {@code {"storylines": [{"id", "name"}], "relations": [{"source", "target", "kind"}], "big": [{"storyline", "day"}],
 * "events": [{"eventId", "storylines", "note"}]}} 이고 원소마다 한 줄이다. 사건의 {@code storylines} 는 표지 배열 ·
 * {@code ["-"]}(없음) · {@code null}(아직 붙이지 않음)이다.
 *
 * @param written 줄이 있는 사건 → 적은 표지(없음이면 빈 집합)
 * @param notes 줄이 있는 사건 → 메모
 * @param names 표지 → 이름
 * @param relations 관계들
 * @param big 큰 표시(표지, 날짜)
 */
public record Labels(Map<Long, Set<String>> written, Map<Long, String> notes, Map<String, String> names,
	Set<Relation> relations, Set<BigMark> big) {

	/** 라벨 파일 이름. */
	public static final String FILE = "labels.json";

	/** 사건의 {@code storylines} 와 표지 자리에 쓰는 없음 표기. */
	public static final String NONE_MARK = "-";

	/** {@code note} 가 이 표시로 시작하면 섞인 사건이다. */
	public static final String AMBIGUOUS_MARK = "?";

	/** {@code note} 가 이 표시로 시작하면 대조 검토({@code review --against})로 고친 줄이다. */
	public static final String AGAINST_MARK = "!";

	/**
	 * 큰 표시 하나 — 그날 큰 화제인 흐름.
	 *
	 * @param storyline 표지
	 * @param day 표본 시간대의 날짜
	 */
	public record BigMark(String storyline, LocalDate day) {
	}

	/**
	 * 적은 표지와, CONTAINS 를 거슬러 오른 상위 전부(위로 닫힘). 줄이 없는 사건은 빈 집합.
	 *
	 * @param eventId 사건
	 * @return 닫힌 표지
	 */
	public Set<String> closed(long eventId) {
		return Relation.closeUpward(written.getOrDefault(eventId, Set.of()), Relation.parents(relations));
	}

	/**
	 * 라벨 틀 — 줄이 없는 씨앗 사건의 줄({@code storylines} 가 {@code null})을 {@code events} 뒤에 더한다. 파일이 없으면 빈
	 * 틀로 만든다. 있는 줄과 다른 부분은 건드리지 않는다.
	 *
	 * @param directory 표본 디렉터리
	 * @param seeds 씨앗
	 * @return 더한 줄 수
	 * @throws LabelError 있는 라벨 파일을 읽을 수 없다
	 */
	public static int writeTemplates(Path directory, Seeds seeds) throws LabelError {
		Path path = directory.resolve(FILE);
		Map<String, Object> file = new LinkedHashMap<>();
		boolean exists = Files.exists(path);
		if (exists) {
			Map<String, Object> raw;
			try {
				raw = Json.object(Json.read(path));
			}
			catch (IOException | Json.MalformedException error) {
				throw new LabelError(FILE + ": 읽을 수 없다 — " + error.getMessage());
			}
			if (raw == null) {
				throw new LabelError(FILE + ": JSON 객체가 아니다");
			}
			file.putAll(raw);
		}
		for (String part : List.of("storylines", "relations", "big", "events")) {
			Object value = file.getOrDefault(part, List.of());
			if (Json.array(value) == null) {
				throw new LabelError(FILE + ": " + part + " 가 배열이 아니다");
			}
			file.put(part, value);
		}
		List<Object> events = new ArrayList<>(Json.array(file.get("events")));
		Set<Object> present = new HashSet<>();
		for (Object row : events) {
			Map<String, Object> object = Json.object(row);
			if (object != null) {
				present.add(object.get("eventId"));
			}
		}
		int added = 0;
		for (long event : seeds.events()) {
			if (!present.contains(event)) {
				Map<String, Object> row = new LinkedHashMap<>();
				row.put("eventId", event);
				row.put("storylines", null);
				row.put("note", "");
				events.add(row);
				added++;
			}
		}
		file.put("events", events);
		if (added > 0 || !exists) {
			DataFiles.replace(path, Json.writeRows(file));
		}
		return added;
	}

	/**
	 * 라벨 파일을 읽어 검증한다. 어긋남을 모두 모은다.
	 *
	 * @param directory 표본 디렉터리
	 * @param sheet 시트
	 * @param seeds 씨앗
	 * @param sample 표본
	 * @return 라벨
	 * @throws LabelError 꼴 · 표지 · 관계 · 큰 표시 · 씨앗 줄 · 포함 순환 · 구성 사건 하한
	 */
	public static Labels read(Path directory, Sheet sheet, Seeds seeds, StorylineSample sample) throws LabelError {
		Path path = directory.resolve(FILE);
		if (!Files.isRegularFile(path)) {
			throw new LabelError(path + " 가 없다 — seeds 로 먼저 만든다");
		}
		Map<String, Object> raw;
		try {
			raw = Json.object(Json.read(path));
		}
		catch (IOException | Json.MalformedException error) {
			throw new LabelError(FILE + ": 읽을 수 없다 — " + error.getMessage());
		}
		if (raw == null) {
			throw new LabelError(FILE + ": JSON 객체가 아니다");
		}
		List<String> problems = new ArrayList<>();
		Map<String, String> names = readStorylines(part(raw, "storylines", problems), problems);
		Map<Long, Set<String>> written = new LinkedHashMap<>();
		Map<Long, String> notes = new LinkedHashMap<>();
		readEvents(part(raw, "events", problems), sheet, names, written, notes, problems);
		for (long event : seeds.events()) {
			if (!written.containsKey(event)) {
				problems.add(FILE + ": 씨앗 사건 " + event + " 의 줄이 없다");
			}
		}
		Set<Relation> relations = readRelations(part(raw, "relations", problems), names, problems);
		Set<BigMark> big = readBig(part(raw, "big", problems), names, sample, problems);
		if (!problems.isEmpty()) {
			throw new LabelError(problems);
		}
		List<String> cycle = Relation.cycle(relations);
		if (!cycle.isEmpty()) {
			throw new LabelError(FILE + ": relations 의 CONTAINS 가 돌아 제자리로 온다 — " + String.join(" ⊃ ", cycle));
		}
		Labels labels = new Labels(written, notes, names, Set.copyOf(relations), Set.copyOf(big));
		Map<String, Integer> members = new HashMap<>();
		for (long event : written.keySet()) {
			for (String storyline : labels.closed(event)) {
				members.merge(storyline, 1, Integer::sum);
			}
		}
		List<String> small = new ArrayList<>();
		names.keySet().stream().sorted(CodePoints.ORDER).forEach(storyline -> {
			int count = members.getOrDefault(storyline, 0);
			if (count < 2) {
				small.add(FILE + ": 흐름 " + storyline + " 의 구성 사건이 " + count + "개다 — 둘 이상이어야 한다");
			}
		});
		if (!small.isEmpty()) {
			throw new LabelError(small);
		}
		return labels;
	}

	private static List<Object> part(Map<String, Object> raw, String name, List<String> problems) {
		List<Object> rows = Json.array(raw.getOrDefault(name, List.of()));
		if (rows == null) {
			problems.add(FILE + ": " + name + " 가 배열이 아니다");
			return List.of();
		}
		return rows;
	}

	private static String text(Map<String, Object> row, String key) {
		return row.get(key) instanceof String text ? text.strip() : null;
	}

	private static Map<String, String> readStorylines(List<Object> rows, List<String> problems) {
		Map<String, String> names = new LinkedHashMap<>();
		for (int index = 0; index < rows.size(); index++) {
			String where = FILE + ": storylines[" + index + "]";
			Map<String, Object> row = Json.object(rows.get(index));
			String storyline = row == null ? null : text(row, "id");
			if (storyline == null || storyline.isEmpty() || storyline.equals(NONE_MARK)) {
				problems.add(where + ": 표지 " + PythonRepr.of(row == null ? null : row.get("id"))
					+ " 는 쓸 수 없다 — 비었거나 문자열이 아니거나 " + PythonRepr.of(NONE_MARK) + " 다");
				continue;
			}
			if (names.containsKey(storyline)) {
				problems.add(where + ": 표지 " + storyline + " 가 둘이다");
				continue;
			}
			String name = text(row, "name");
			names.put(storyline, name == null ? "" : name);
		}
		return names;
	}

	private static void readEvents(List<Object> rows, Sheet sheet, Map<String, String> names,
		Map<Long, Set<String>> written, Map<Long, String> notes, List<String> problems) {
		Map<Long, List<Sheet.SheetArticle>> events = sheet.events();
		Map<Long, Integer> positions = new HashMap<>();
		for (int index = 0; index < rows.size(); index++) {
			String where = FILE + ": events[" + index + "]";
			Map<String, Object> row = Json.object(rows.get(index));
			Long eventId = row == null ? null : Json.integer(row.get("eventId"));
			if (eventId == null) {
				problems.add(where + ": 사건 ID 가 정수가 아니다 — " + PythonRepr.of(row == null ? null : row.get("eventId")));
				continue;
			}
			if (!events.containsKey(eventId)) {
				problems.add(where + ": 사건 " + eventId + " 가 시트에 없다");
				continue;
			}
			if (positions.containsKey(eventId)) {
				problems.add(where + ": 사건 " + eventId + " 가 events[" + positions.get(eventId) + "] 에도 있다");
				continue;
			}
			positions.put(eventId, index);
			Object value = row.get("storylines");
			if (value == null) {
				problems.add(where + ": 사건 " + eventId + " 의 storylines 가 비었다 — 아직 붙이지 않았다");
				continue;
			}
			List<Object> items = Json.array(value);
			List<String> parts = new ArrayList<>();
			boolean wellFormed = items != null && !items.isEmpty();
			if (wellFormed) {
				for (Object item : items) {
					if (!(item instanceof String text) || text.strip().isEmpty()) {
						wellFormed = false;
						break;
					}
					parts.add(text.strip());
				}
			}
			if (!wellFormed) {
				problems.add(where + ": 사건 " + eventId + " 의 storylines 가 비었거나 문자열 배열이 아니다 — " + PythonRepr.of(value));
				continue;
			}
			if (parts.contains(NONE_MARK) && parts.size() > 1) {
				problems.add(where + ": 사건 " + eventId + " 에 " + PythonRepr.of(NONE_MARK) + " 와 표지를 함께 적었다");
				continue;
			}
			if (new HashSet<>(parts).size() != parts.size()) {
				problems.add(where + ": 사건 " + eventId + " 의 표지가 겹친다 — " + PythonRepr.of(value));
				continue;
			}
			List<String> unknown = parts.stream().filter(part -> !part.equals(NONE_MARK) && !names.containsKey(part)).toList();
			if (!unknown.isEmpty()) {
				problems.add(where + ": 사건 " + eventId + " 의 표지 " + String.join(", ", unknown) + " 가 storylines 에 없다");
				continue;
			}
			written.put(eventId, parts.equals(List.of(NONE_MARK)) ? Set.of() : Set.copyOf(parts));
			String note = text(row, "note");
			notes.put(eventId, note == null ? "" : note);
		}
	}

	private static Set<Relation> readRelations(List<Object> rows, Map<String, String> names, List<String> problems) {
		Set<Relation> relations = new HashSet<>();
		Map<Set<String>, Integer> pairs = new HashMap<>();
		for (int index = 0; index < rows.size(); index++) {
			String where = FILE + ": relations[" + index + "]";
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
			String source = text(row, "source");
			String target = text(row, "target");
			List<String> unknown = new ArrayList<>();
			for (Object end : new Object[] {row.get("source"), row.get("target")}) {
				if (!(end instanceof String text) || !names.containsKey(text.strip())) {
					unknown.add(PythonRepr.text(end));
				}
			}
			if (!unknown.isEmpty()) {
				problems.add(where + ": 표지 " + String.join(", ", unknown) + " 가 storylines 에 없다");
				continue;
			}
			if (source.equals(target)) {
				problems.add(where + ": 흐름 " + source + " 가 자기 자신과 이어졌다");
				continue;
			}
			Set<String> pair = Set.of(source, target);
			if (pairs.containsKey(pair)) {
				problems.add(where + ": " + source + " · " + target + " 의 관계가 relations[" + pairs.get(pair)
					+ "] 에도 있다 — 두 흐름의 관계는 하나다");
				continue;
			}
			pairs.put(pair, index);
			relations.add(new Relation(source, target, kind));
		}
		return relations;
	}

	private static Set<BigMark> readBig(List<Object> rows, Map<String, String> names, StorylineSample sample,
		List<String> problems) {
		Set<BigMark> marks = new HashSet<>();
		Set<LocalDate> days = new HashSet<>(sample.period().days());
		for (int index = 0; index < rows.size(); index++) {
			String where = FILE + ": big[" + index + "]";
			Map<String, Object> row = Json.object(rows.get(index));
			String storyline = row == null ? null : text(row, "storyline");
			if (storyline == null || !names.containsKey(storyline)) {
				problems.add(where + ": 표지 " + PythonRepr.of(row == null ? null : row.get("storyline")) + " 가 storylines 에 없다");
				continue;
			}
			LocalDate day;
			try {
				day = LocalDate.parse(((String) row.get("day")).strip());
			}
			catch (ClassCastException | NullPointerException | DateTimeParseException error) {
				problems.add(where + ": 날짜를 읽을 수 없다 — " + PythonRepr.of(row.get("day")));
				continue;
			}
			if (!days.contains(day)) {
				problems.add(where + ": 날짜 " + day + " 이 표본 밖이다");
				continue;
			}
			if (!marks.add(new BigMark(storyline, day))) {
				problems.add(where + ": (" + storyline + ", " + day + ") 줄이 둘이다");
			}
		}
		return marks;
	}
}
