package net.yozmnews.clusterquality.storyline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.yozmnews.clusterquality.common.Json;
import net.yozmnews.clusterquality.common.LabelError;
import net.yozmnews.clusterquality.common.Sample;
import net.yozmnews.clusterquality.storyline.Sheet.SheetArticle;

/**
 * 스토리라인 표본 · 시트 · 씨앗 · 라벨 파일 형식과 검증. 기대값은 고정물에서 손으로 셈한 리터럴이다.
 */
class StorylineLabelsTest {

	static final String ZONE = "Asia/Seoul";
	static final StorylineSample SAMPLE = new StorylineSample(new Sample(1, LocalDate.of(2026, 11, 4),
		LocalDate.of(2026, 11, 5), ZONE), new StorylineSample.Snapshot("fixed.dump", "f".repeat(64)),
		new StorylineSample.Snapshot("lineage.dump", "e".repeat(64)));
	static final String SAMPLE_JSON = "{\"kind\": \"storyline\", \"labelRule\": 1, \"start\": \"2026-11-04\", \"end\": "
		+ "\"2026-11-05\", \"zone\": \"Asia/Seoul\", \"dump\": {\"name\": \"fixed.dump\", \"sha256\": \"" + "f".repeat(64)
		+ "\"}, \"lineage\": {\"name\": \"lineage.dump\", \"sha256\": \"" + "e".repeat(64) + "\"}}";

	/** 사건 1 ~ 6 — 사건 i 의 기사는 100 + i(사건 1 은 101 · 111 두 건). */
	static String sheetJson(String firstPublished) {
		return "{\"events\": [\n"
			+ event(1, "{\"articleId\": 101, \"publishedAt\": \"" + firstPublished + "\", \"sources\": [\"동아\"], \"title\": \"하나\"}, "
				+ "{\"articleId\": 111, \"publishedAt\": \"2026-11-04T01:00:00Z\", \"sources\": [\"SBS\", \"경향\"], \"title\": \"하나 둘\"}") + ",\n"
			+ event(2, article(102, "2026-11-04T02:00:00Z", "둘")) + ",\n"
			+ event(3, article(103, "2026-11-04T03:00:00Z", "셋")) + ",\n"
			+ event(4, article(104, "2026-11-05T01:00:00Z", "넷")) + ",\n"
			+ event(5, article(105, "2026-11-05T02:00:00Z", "다섯")) + ",\n"
			+ event(6, article(106, "2026-11-05T14:59:59Z", "여섯")) + "\n]}\n";
	}

	static String event(long id, String articles) {
		return "{\"eventId\": " + id + ", \"articles\": [" + articles + "]}";
	}

	static String article(long id, String published, String title) {
		return "{\"articleId\": " + id + ", \"publishedAt\": \"" + published + "\", \"sources\": [\"동아\"], \"title\": \"" + title + "\"}";
	}

	/** a ⊃ b, b → c. 사건 1 · 2 는 b(위로 닫으면 a 도), 3 은 a, 4 · 5 는 c, 6 은 없음. 씨앗 1 · 4 · 6. */
	static Map<String, Object> labels() {
		Map<String, Object> labels = new LinkedHashMap<>();
		labels.put("storylines", new ArrayList<>(List.of(Map.of("id", "a", "name", "큰 흐름"), Map.of("id", "b", "name", "갈래"),
			Map.of("id", "c", "name", "다른 흐름"))));
		labels.put("relations", new ArrayList<>(List.of(Map.of("source", "a", "target", "b", "kind", "CONTAINS"),
			Map.of("source", "b", "target", "c", "kind", "FOLLOWS"))));
		labels.put("big", new ArrayList<>(List.of(Map.of("storyline", "a", "day", "2026-11-04"))));
		labels.put("events", new ArrayList<>(List.of(row(1, List.of("b"), ""), row(4, List.of("c"), ""),
			row(6, List.of("-"), "? 여러 일"), row(2, List.of("b"), ""), row(3, List.of("a"), ""),
			row(5, List.of("c"), "! 대조로 더함"))));
		return labels;
	}

	static Map<String, Object> row(long event, Object storylines, String note) {
		Map<String, Object> row = new LinkedHashMap<>();
		row.put("eventId", event);
		row.put("storylines", storylines);
		row.put("note", note);
		return row;
	}

	static final Seeds SEEDS = new Seeds(BigInteger.valueOf(7), List.of(1L, 4L, 6L));

	@TempDir
	Path directory;

	void write(String name, String text) throws Exception {
		Files.writeString(directory.resolve(name), text);
	}

	Sheet writeSheet() throws Exception {
		write("sheet.json", sheetJson("2026-11-03T15:00:00Z"));
		return Sheet.read(directory, SAMPLE);
	}

	@SuppressWarnings("unchecked")
	static List<Object> part(Map<String, Object> labels, String name) {
		return (List<Object>) labels.get(name);
	}

	String labelsError(java.util.function.Consumer<Map<String, Object>> change) throws Exception {
		Sheet sheet = writeSheet();
		Map<String, Object> labels = labels();
		change.accept(labels);
		write("labels.json", Json.writeRows(labels));
		LabelError error = (LabelError) org.assertj.core.api.Assertions.catchThrowable(
			() -> Labels.read(directory, sheet, SEEDS, SAMPLE));
		assertThat(error).isNotNull();
		return error.getMessage();
	}

	@Test
	void sampleRoundTripAndKind() throws Exception {
		write("sample.json", SAMPLE_JSON);
		assertThat(StorylineSample.read(directory)).isEqualTo(SAMPLE);
		// 사건 묶기 표본(kind 없음)은 버전이 같아도 멈춘다 — 버전 번호가 우연히 달라 멈추는 것에 기대지 않는다
		write("sample.json", "{\"labelRule\": 1, \"start\": \"2026-11-04\", \"end\": \"2026-11-05\", \"zone\": \"Asia/Seoul\"}");
		assertThatThrownBy(() -> StorylineSample.read(directory)).hasMessageContaining("흐름 품질의 표본이 아니다(kind None)");
		write("sample.json", "{\"labelRule\": 2, \"start\": \"2026-11-04\", \"end\": \"2026-11-05\", \"zone\": \"Asia/Seoul\"}");
		assertThatThrownBy(() -> StorylineSample.read(directory)).hasMessageContaining("흐름 품질의 표본이 아니다(kind None)")
			.message().doesNotContain("로 만든 표본이다");
		// 대조 — 파일이 없으면 kind 가 아니라 표본 읽기의 안내로 멈춘다
		Files.delete(directory.resolve("sample.json"));
		assertThatThrownBy(() -> StorylineSample.read(directory)).hasMessageContaining("sample.json 가 없다 — sheet 로 먼저 만든다");
	}

	@Test
	void sampleOfAnotherLabelRuleStops() throws Exception {
		write("sample.json", SAMPLE_JSON.replace("\"labelRule\": 1", "\"labelRule\": 2"));
		assertThatThrownBy(() -> StorylineSample.read(directory))
			.hasMessageContaining("라벨 기준 버전 2 로 만든 표본이다 — 이 도구는 버전 1 이다");
	}

	@Test
	void newSampleDigestsDumpFiles() throws Exception {
		write("fixed.dump", "fixed-dump-bytes\n");
		write("lineage.dump", "lineage-dump-bytes\n");
		StorylineSample sample = StorylineSample.create(LocalDate.of(2026, 11, 4), LocalDate.of(2026, 11, 5), ZONE,
			directory.resolve("fixed.dump"), directory.resolve("lineage.dump"));
		// sha256 은 sha256sum 으로 셈한 값
		assertThat(sample).isEqualTo(new StorylineSample(new Sample(1, LocalDate.of(2026, 11, 4), LocalDate.of(2026, 11, 5), ZONE),
			new StorylineSample.Snapshot("fixed.dump", "d23a270e3d8c876b29f7d4a11b8ddcc0c883a6abf35a161963bef36be50e7871"),
			new StorylineSample.Snapshot("lineage.dump", "b4dc6e0605759e13b6890bdcf71f094ce548e1e33902fdb998e4bc0a2b7307a0")));
		assertThatThrownBy(() -> StorylineSample.create(LocalDate.of(2026, 11, 4), LocalDate.of(2026, 11, 5), ZONE,
			directory.resolve("none.dump"), directory.resolve("lineage.dump"))).hasMessageContaining("none.dump 가 없다");
	}

	@Test
	void readSheet() throws Exception {
		Map<Long, List<SheetArticle>> events = writeSheet().events();
		assertThat(events.keySet()).containsExactly(1L, 2L, 3L, 4L, 5L, 6L);
		assertThat(events.get(1L)).containsExactly(
			new SheetArticle(1, 101, Instant.parse("2026-11-03T15:00:00Z"), List.of("동아"), "하나"),
			new SheetArticle(1, 111, Instant.parse("2026-11-04T01:00:00Z"), List.of("SBS", "경향"), "하나 둘"));
	}

	@Test
	void sheetArticleOutsideThePeriodOrTwiceOrEmptyEventStops() throws Exception {
		// 11-03 23:59:59 KST 는 표본(11-04 ~ 05 KST) 밖
		write("sheet.json", sheetJson("2026-11-03T14:59:59Z").replace("\n]}\n",
			",\n" + event(7, article(102, "2026-11-04T02:00:00Z", "둘")) + ",\n{\"eventId\": 8, \"articles\": []},\n"
				+ event(2, article(109, "2026-11-04T02:00:00Z", "다시")) + "\n]}\n"));
		assertThatThrownBy(() -> Sheet.read(directory, SAMPLE)).isInstanceOf(LabelError.class)
			.hasMessageContaining("sheet.json: events[0].articles[0]: 기사 101 의 발행일 2026-11-03 이 표본 밖이다")
			.hasMessageContaining("sheet.json: events[6].articles[0]: 기사 102 가 events[1].articles[0] 에도 있다")
			.hasMessageContaining("sheet.json: events[7]: 사건 8 에 기사가 없다")
			.hasMessageContaining("sheet.json: events[8]: 사건 2 줄이 둘이다");
	}

	static Sheet sheetOf(int count) {
		List<SheetArticle> articles = new ArrayList<>();
		for (long event = 1; event <= count; event++) {
			articles.add(new SheetArticle(event, 100 + event, Instant.parse("2026-11-04T00:00:00Z"), List.of("동아"), "t"));
		}
		return new Sheet(articles);
	}

	@Test
	void drawSeedsShufflesSortedEvents() throws Exception {
		// random.Random(7).shuffle([1, …, 8]) 를 CPython 에서 직접 돌린 순서: [7, 8, 3, 5, 1, 4, 2, 6]
		assertThat(Seeds.draw(sheetOf(8), 3, BigInteger.valueOf(7)).events()).containsExactly(7L, 8L, 3L);
		// 늘려도 앞부분이 같다
		assertThat(Seeds.draw(sheetOf(8), 5, BigInteger.valueOf(7)).events()).containsExactly(7L, 8L, 3L, 5L, 1L);
		// 대조 — 씨앗 값이 다르면 다르다
		assertThat(Seeds.draw(sheetOf(8), 3, BigInteger.valueOf(8)).events()).isNotEqualTo(List.of(7L, 8L, 3L));
	}

	@Test
	void drawSeedsCountBounds() throws Exception {
		assertThat(Seeds.draw(sheetOf(8), 8, BigInteger.valueOf(7)).events()).hasSize(8);
		for (int count : new int[] {0, 9}) {
			assertThatThrownBy(() -> Seeds.draw(sheetOf(8), count, BigInteger.valueOf(7))).isInstanceOf(LabelError.class);
		}
	}

	@Test
	void writeSeedsOnlyGrowsWithTheSameSeed() throws Exception {
		new Seeds(BigInteger.valueOf(7), List.of(7L, 8L)).write(directory, null);
		Seeds existing = Seeds.read(directory, sheetOf(8));
		assertThat(existing).isEqualTo(new Seeds(BigInteger.valueOf(7), List.of(7L, 8L)));
		Map<Seeds, String> wrong = Map.of(new Seeds(BigInteger.valueOf(8), List.of(7L, 8L, 3L)), "다른 씨앗 값 8",
			new Seeds(BigInteger.valueOf(7), List.of(7L, 8L)), "늘리기만",
			new Seeds(BigInteger.valueOf(7), List.of(7L)), "늘리기만",
			new Seeds(BigInteger.valueOf(7), List.of(8L, 7L, 3L)), "늘리기만");
		wrong.forEach((seeds, message) -> assertThatThrownBy(() -> seeds.write(directory, existing))
			.hasMessageContaining(message));
		new Seeds(BigInteger.valueOf(7), List.of(7L, 8L, 3L)).write(directory, existing);
		assertThat(Json.read(directory.resolve("seeds.json"))).isEqualTo(Map.of("seed", 7L, "events", List.of(7L, 8L, 3L)));
	}

	@Test
	void seedsMustBeInTheSheet() throws Exception {
		write("seeds.json", "{\"seed\": 7, \"events\": [7, 9]}");
		assertThatThrownBy(() -> Seeds.read(directory, sheetOf(8))).hasMessageContaining("씨앗 사건 9 가 시트에 없다");
		write("seeds.json", "{\"seed\": 7, \"events\": []}");
		assertThatThrownBy(() -> Seeds.read(directory, sheetOf(8))).hasMessageContaining("seeds.json: 씨앗 사건이 없다");
	}

	@Test
	void labelTemplatesAddOnlyNewSeedRows() throws Exception {
		assertThat(Labels.writeTemplates(directory, new Seeds(BigInteger.valueOf(7), List.of(7L, 8L)))).isEqualTo(2);
		assertThat(Files.readString(directory.resolve("labels.json"))).isEqualTo("""
			{
			  "storylines": [],
			  "relations": [],
			  "big": [],
			  "events": [
			    {"eventId": 7, "storylines": null, "note": ""},
			    {"eventId": 8, "storylines": null, "note": ""}
			  ]
			}
			""");
		// 라벨러가 적은 줄 · 더한 줄과 다른 부분은 그대로 두고 새 씨앗 줄만 뒤에 더한다
		write("labels.json", """
			{"storylines": [{"id": "x", "name": "이름"}], "relations": [], "big": [], "events": [
			{"eventId": 7, "storylines": ["x"], "note": "메모"}, {"eventId": 8, "storylines": null, "note": ""},
			{"eventId": 2, "storylines": ["y"], "note": ""}]}
			""");
		assertThat(Labels.writeTemplates(directory, new Seeds(BigInteger.valueOf(7), List.of(7L, 8L, 3L)))).isEqualTo(1);
		assertThat(Files.readString(directory.resolve("labels.json"))).isEqualTo("""
			{
			  "storylines": [
			    {"id": "x", "name": "이름"}
			  ],
			  "relations": [],
			  "big": [],
			  "events": [
			    {"eventId": 7, "storylines": ["x"], "note": "메모"},
			    {"eventId": 8, "storylines": null, "note": ""},
			    {"eventId": 2, "storylines": ["y"], "note": ""},
			    {"eventId": 3, "storylines": null, "note": ""}
			  ]
			}
			""");
		// 더할 줄이 없으면 파일을 다시 쓰지 않는다
		write("labels.json", "{\"events\": [{\"eventId\": 7}]}");
		assertThat(Labels.writeTemplates(directory, new Seeds(BigInteger.valueOf(7), List.of(7L)))).isZero();
		assertThat(Files.readString(directory.resolve("labels.json"))).isEqualTo("{\"events\": [{\"eventId\": 7}]}");
	}

	@Test
	void readLabels() throws Exception {
		Sheet sheet = writeSheet();
		write("labels.json", Json.writeRows(labels()));
		Labels labels = Labels.read(directory, sheet, SEEDS, SAMPLE);
		assertThat(labels.written()).containsExactly(Map.entry(1L, Set.of("b")), Map.entry(4L, Set.of("c")),
			Map.entry(6L, Set.of()), Map.entry(2L, Set.of("b")), Map.entry(3L, Set.of("a")), Map.entry(5L, Set.of("c")));
		assertThat(labels.notes()).containsEntry(6L, "? 여러 일").containsEntry(5L, "! 대조로 더함").containsEntry(1L, "");
		assertThat(labels.names()).containsExactly(Map.entry("a", "큰 흐름"), Map.entry("b", "갈래"), Map.entry("c", "다른 흐름"));
		assertThat(labels.relations()).containsExactlyInAnyOrder(new Relation("a", "b", Relation.Kind.CONTAINS),
			new Relation("b", "c", Relation.Kind.FOLLOWS));
		assertThat(labels.big()).containsExactly(new Labels.BigMark("a", LocalDate.of(2026, 11, 4)));
		// 위로 닫힘 — b 의 사건은 a 에도 들고, FOLLOWS 는 닫지 않는다
		assertThat(labels.closed(1)).containsExactlyInAnyOrder("a", "b");
		assertThat(labels.closed(4)).containsExactly("c");
		assertThat(labels.closed(6)).isEmpty();
	}

	@Test
	void closedClimbsEveryLevel() {
		Labels labels = new Labels(Map.of(1L, Set.of("c")), Map.of(), Map.of("a", "", "b", "", "c", ""),
			Set.of(new Relation("a", "b", Relation.Kind.CONTAINS), new Relation("b", "c", Relation.Kind.CONTAINS)), Set.of());
		assertThat(labels.closed(1)).containsExactlyInAnyOrder("a", "b", "c");
		assertThat(labels.closed(2)).isEmpty();
	}

	@Test
	void labelProblemsStop() throws Exception {
		Map<String, java.util.function.Consumer<Map<String, Object>>> changes = new LinkedHashMap<>();
		Map<String, String> messages = new LinkedHashMap<>();
		changes.put("empty", labels -> part(labels, "events").set(3, row(2, null, "")));
		messages.put("empty", "labels.json: events[3]: 사건 2 의 storylines 가 비었다");
		changes.put("unknown", labels -> part(labels, "events").set(3, row(2, List.of("b", "z"), "")));
		messages.put("unknown", "사건 2 의 표지 z 가 storylines 에 없다");
		changes.put("none mixed", labels -> part(labels, "events").set(2, row(6, List.of("-", "c"), "")));
		messages.put("none mixed", "사건 6 에 '-' 와 표지를 함께 적었다");
		changes.put("doubled", labels -> part(labels, "events").set(3, row(2, List.of("b", "b"), "")));
		messages.put("doubled", "사건 2 의 표지가 겹친다");
		changes.put("blank", labels -> part(labels, "events").set(3, row(2, List.of(" "), "")));
		messages.put("blank", "사건 2 의 storylines 가 비었거나 문자열 배열이 아니다");
		changes.put("not in sheet", labels -> part(labels, "events").add(row(9, List.of("c"), "")));
		messages.put("not in sheet", "labels.json: events[6]: 사건 9 가 시트에 없다");
		changes.put("twice", labels -> part(labels, "events").add(row(2, List.of("b"), "")));
		messages.put("twice", "labels.json: events[6]: 사건 2 가 events[3] 에도 있다");
		changes.put("seed row", labels -> part(labels, "events").remove(1));
		messages.put("seed row", "씨앗 사건 4 의 줄이 없다");
		changes.put("self", labels -> part(labels, "relations").add(Map.of("source", "c", "target", "c", "kind", "FOLLOWS")));
		messages.put("self", "흐름 c 가 자기 자신과 이어졌다");
		changes.put("pair", labels -> part(labels, "relations").add(Map.of("source", "c", "target", "b", "kind", "CONTAINS")));
		messages.put("pair", "labels.json: relations[2]: c · b 의 관계가 relations[1] 에도 있다");
		changes.put("kind", labels -> part(labels, "relations").set(1, Map.of("source", "b", "target", "c", "kind", "NEXT")));
		messages.put("kind", "kind 는 CONTAINS 이나 FOLLOWS 다");
		changes.put("relation end", labels -> part(labels, "relations").add(Map.of("source", "a", "target", "z", "kind", "FOLLOWS")));
		messages.put("relation end", "표지 z 가 storylines 에 없다");
		changes.put("big day", labels -> part(labels, "big").add(Map.of("storyline", "c", "day", "2026-11-06")));
		messages.put("big day", "labels.json: big[1]: 날짜 2026-11-06 이 표본 밖이다");
		changes.put("big storyline", labels -> part(labels, "big").add(Map.of("storyline", "z", "day", "2026-11-05")));
		messages.put("big storyline", "labels.json: big[1]: 표지 'z' 가 storylines 에 없다");
		changes.put("storyline mark", labels -> part(labels, "storylines").add(Map.of("id", "-", "name", "없음")));
		messages.put("storyline mark", "labels.json: storylines[3]: 표지 '-' 는 쓸 수 없다");
		changes.put("storyline twice", labels -> part(labels, "storylines").add(Map.of("id", "a", "name", "또")));
		messages.put("storyline twice", "labels.json: storylines[3]: 표지 a 가 둘이다");
		changes.put("big twice", labels -> part(labels, "big").add(Map.of("storyline", "a", "day", "2026-11-04")));
		messages.put("big twice", "labels.json: big[1]: (a, 2026-11-04) 줄이 둘이다");
		changes.put("one member", labels -> {
			part(labels, "storylines").add(Map.of("id", "d", "name", "외톨이"));
			part(labels, "events").set(5, row(5, List.of("c", "d"), ""));
		});
		messages.put("one member", "흐름 d 의 구성 사건이 1개다 — 둘 이상이어야 한다");
		for (String name : changes.keySet()) {
			assertThat(labelsError(changes.get(name))).as(name).contains(messages.get(name));
		}
	}

	@Test
	void cycleNamesTheLoop() throws Exception {
		String message = labelsError(labels -> labels.put("relations", List.of(
			Map.of("source", "a", "target", "b", "kind", "CONTAINS"), Map.of("source", "b", "target", "c", "kind", "CONTAINS"),
			Map.of("source", "c", "target", "a", "kind", "CONTAINS"))));
		assertThat(message).contains("a ⊃ b ⊃ c ⊃ a");
	}

	@Test
	void containmentCountsTowardTheTwoMemberFloor() throws Exception {
		// a 에 직접 적힌 사건은 3 하나뿐이지만 b 의 사건 1 · 2 가 위로 닫혀 a 는 셋이다 — 대조: a ⊃ b 를 빼면 a 는 하나
		Sheet sheet = writeSheet();
		write("labels.json", Json.writeRows(labels()));
		Labels labels = Labels.read(directory, sheet, SEEDS, SAMPLE);
		assertThat(List.of(1L, 2L, 3L, 4L, 5L, 6L).stream().filter(event -> labels.closed(event).contains("a"))).hasSize(3);
		assertThat(labelsError(changed -> changed.put("relations", List.of(Map.of("source", "b", "target", "c", "kind", "FOLLOWS")))))
			.contains("흐름 a 의 구성 사건이 1개다");
	}
}
