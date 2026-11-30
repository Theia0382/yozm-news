package net.yozmnews.clusterquality.storyline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.yozmnews.clusterquality.Main;
import net.yozmnews.clusterquality.common.FakeServer;
import net.yozmnews.clusterquality.common.Json;
import net.yozmnews.clusterquality.event.FakeAdmin;

/**
 * 스토리라인 명령 끝까지 — 사건 묶기 시험의 가짜 운영자 API 에 대해 돌린다. 기대값은 고정물에서 손으로 셈한 리터럴이다.
 */
class StorylineCommandsTest {

	static final String ZONE = "Asia/Seoul";
	static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-07T03:00:00Z"), ZoneOffset.UTC);

	/** {@code fixed-dump-bytes\n} 의 sha256(sha256sum 으로 셈한 값). */
	static final String DUMP_SHA256 = "d23a270e3d8c876b29f7d4a11b8ddcc0c883a6abf35a161963bef36be50e7871";
	/** {@code lineage-dump-bytes\n} 의 sha256. */
	static final String LINEAGE_SHA256 = "b4dc6e0605759e13b6890bdcf71f094ce548e1e33902fdb998e4bc0a2b7307a0";

	/**
	 * 가짜 운영자 API 의 사건 10(101 · 102) · 11(103 · 104 — 199 는 표본 밖) · 12(105 · 106 — 107 은 기사 정보 없음), 13 은 10
	 * 에 합쳐졌다. 시트는 첫 기사 시각 순, 출처는 사건 안에서 모아 정렬한다.
	 */
	static final String SHEET = """
		{
		  "events": [
		    {"eventId": 10, "firstPublishedAt": "2026-11-04T01:00:00Z", "lastPublishedAt": "2026-11-04T02:00:00Z", "sources": ["경향", "동아"], "title": "첫 사건 기사 하나", "articles": [{"articleId": 101, "publishedAt": "2026-11-04T01:00:00Z", "sources": ["동아"], "title": "첫 사건 기사 하나"}, {"articleId": 102, "publishedAt": "2026-11-04T02:00:00Z", "sources": ["경향"], "title": "첫 사건 기사 둘"}]},
		    {"eventId": 11, "firstPublishedAt": "2026-11-04T03:00:00Z", "lastPublishedAt": "2026-11-05T01:00:00Z", "sources": ["JTBC", "SBS"], "title": "첫 사건 기사 셋", "articles": [{"articleId": 103, "publishedAt": "2026-11-04T03:00:00Z", "sources": ["SBS"], "title": "첫 사건 기사 셋"}, {"articleId": 104, "publishedAt": "2026-11-05T01:00:00Z", "sources": ["JTBC"], "title": "둘째 사건 기사"}]},
		    {"eventId": 12, "firstPublishedAt": "2026-11-05T02:00:00Z", "lastPublishedAt": "2026-11-05T03:00:00Z", "sources": ["SBS", "동아"], "title": "오늘의 주요 뉴스", "articles": [{"articleId": 105, "publishedAt": "2026-11-05T02:00:00Z", "sources": ["동아"], "title": "오늘의 주요 뉴스"}, {"articleId": 106, "publishedAt": "2026-11-05T03:00:00Z", "sources": ["SBS"], "title": "라벨 밖 기사"}]}
		  ]
		}
		""";

	/** label() 뒤의 라벨 — y ⊃ x, 10 · 11 은 x, 12 는 없음. 큰 표시 y 11-04. */
	static final String LABELS = """
		{
		  "storylines": [
		    {"id": "x", "name": "첫 흐름"},
		    {"id": "y", "name": "큰 흐름"}
		  ],
		  "relations": [
		    {"source": "y", "target": "x", "kind": "CONTAINS"}
		  ],
		  "big": [
		    {"storyline": "y", "day": "2026-11-04"}
		  ],
		  "events": [
		    {"eventId": 12, "storylines": ["-"], "note": "? 여러 일"},
		    {"eventId": 10, "storylines": ["x"], "note": ""},
		    {"eventId": 11, "storylines": ["x"], "note": "! 대조로 고침"}
		  ]
		}
		""";

	/** 같은 덤프 결과 — s1 은 사건 10 · 11 을 기사로 펼친 것, s2 의 999 는 시트 밖. 관계 없음, 큰 표시 s1 11-04. */
	static final String SAME_RESULT = "{\"format\": 1, \"meta\": {\"lineage\": \"" + LINEAGE_SHA256 + "\", \"dump\": \""
		+ DUMP_SHA256 + "\", \"method\": \"baseline\", \"createdAt\": \"2026-11-20T03:00:00Z\", \"eventCriteria\": "
		+ "{\"upper\": 0.8}, \"embeddingModel\": \"onnx/e5-small\", \"judgementModels\": [\"jev-a\"], \"linking\": "
		+ "{\"window\": 14}}, \"storylines\": [{\"id\": \"s1\", \"articles\": [101, 102, 103, 104]}, {\"id\": \"s2\", "
		+ "\"articles\": [105, 999]}], \"relations\": [], \"big\": [{\"storyline\": \"s1\", \"day\": \"2026-11-04\"}]}\n";
	/** 같은 계보의 다른 실행 — 기사 104 를 s2 로 옮겼다. */
	static final String OTHER_RESULT = SAME_RESULT.replace("\"" + DUMP_SHA256 + "\"", "null")
		.replace("[101, 102, 103, 104]", "[101, 102, 103]").replace("[105, 999]", "[104, 105]");
	/** 포함이 있는 결과 — 직접 가진 기사만 담는다: sP = 사건 10(101 · 102), sC = 사건 11(103 · 104), sP ⊃ sC. */
	static final String CONTAINING_RESULT = SAME_RESULT
		.replace("{\"id\": \"s1\", \"articles\": [101, 102, 103, 104]}",
			"{\"id\": \"sP\", \"articles\": [101, 102]}, {\"id\": \"sC\", \"articles\": [103, 104]}")
		.replace("\"relations\": []", "\"relations\": [{\"source\": \"sP\", \"target\": \"sC\", \"kind\": \"CONTAINS\"}]")
		.replace("\"big\": [{\"storyline\": \"s1\", \"day\": \"2026-11-04\"}]", "\"big\": []");

	/** label() 뒤의 표본 디렉터리 파일과 SAME_RESULT 의 sha256 — CPython hashlib 으로 리터럴 글을 셈한 값. */
	static final Map<String, String> FILE_SHA256 = Map.of(
		"sheet.json", "d556c5fde89ba50b50100c4b4228a65e0dcb7e14f5ac9b2d2880ec2e42547059",
		"seeds.json", "bc3ccd2855504179ac288935e7bb615fa717ff66c7dc3d5ec8dc36d97d0cb4f3",
		"labels.json", "630744e5765a84a6016dc67d310115cb5932efb47c7a30be74bec4d113fba35f",
		"result", "d718f57d3e98542c87476649345121feeb5956f2f4fb2167ba442fac74a9b0d4");

	/** OTHER_RESULT 의 대응: s1(101 · 102 · 103) · s2(104 · 105) 모두 x(같으면 표지 순 앞) — 사건 12 는 시스템만, y 는 대응 없음. */
	static final String AGAINST = """
		대조 other.json — 실행 종류 OTHER_RUN, 시트 밖 기사 0
		== x 첫 흐름 · 대응 s1, s2
		  시스템만 1
		    12 · 11-05 11:00 · 2건 · 오늘의 주요 뉴스
		  정답만 0
		== y 큰 흐름 · 대응 없음
		  시스템만 0
		  정답만 2
		    10 · 11-04 10:00 · 2건 · 첫 사건 기사 하나
		    11 · 11-04 12:00 · 2건 · 첫 사건 기사 셋
		""";

	static final String REVIEW = """
		== x 첫 흐름 · 사건 2 · 큰 날짜 없음
		  상위: y
		  *  10 · 11-04 10:00 · 2건
		      11-04 10:00 [동아] 첫 사건 기사 하나
		      11-04 11:00 [경향] 첫 사건 기사 둘
		  *  11 · 11-04 12:00 · 2건  (! 대조로 고침)
		      11-04 12:00 [SBS] 첫 사건 기사 셋
		      11-05 10:00 [JTBC] 둘째 사건 기사
		== y 큰 흐름 · 사건 2 · 큰 날짜 2026-11-04
		  포함: x
		  *^ 10 · 11-04 10:00 · 2건
		      11-04 10:00 [동아] 첫 사건 기사 하나
		      11-04 11:00 [경향] 첫 사건 기사 둘
		  *^ 11 · 11-04 12:00 · 2건  (! 대조로 고침)
		      11-04 12:00 [SBS] 첫 사건 기사 셋
		      11-05 10:00 [JTBC] 둘째 사건 기사
		== 없음으로 적은 씨앗 1
		  *  12 · 11-05 11:00 · 2건  (? 여러 일)
		      11-05 11:00 [동아] 오늘의 주요 뉴스
		      11-05 12:00 [SBS] 라벨 밖 기사
		== ? · ! 메모 줄 2
		  11 [x] ! 대조로 고침
		  12 [-] ? 여러 일
		""";

	@TempDir
	Path root;
	Path data;
	Path dump;
	Path lineage;
	FakeAdmin admin = new FakeAdmin();
	FakeServer fake;

	@BeforeEach
	void start() throws IOException {
		fake = new FakeServer(admin::serve);
		data = root.resolve("sample");
		Path dumps = Files.createDirectories(root.resolve("dumps"));
		dump = Files.writeString(dumps.resolve("fixed.dump"), "fixed-dump-bytes\n");
		lineage = Files.writeString(dumps.resolve("lineage.dump"), "lineage-dump-bytes\n");
	}

	@AfterEach
	void stop() {
		fake.close();
	}

	record Run(int code, String out, String err) {
	}

	Run runWith(String token, String... args) {
		List<String> full = new ArrayList<>(List.of("storyline"));
		full.addAll(List.of(args));
		full.addAll(List.of("--data", data.toString()));
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ByteArrayOutputStream err = new ByteArrayOutputStream();
		int code = Main.run(full.toArray(String[]::new), token == null ? Map.of() : Map.of("YOZMNEWS_ADMIN_TOKEN", token),
			new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8), CLOCK);
		return new Run(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
	}

	Run run(String... args) {
		return runWith(null, args);
	}

	Run sheet(String token, Path dumpFile) {
		return runWith(token, "sheet", "--from", "2026-11-04", "--to", "2026-11-05", "--zone", ZONE, "--dump",
			dumpFile.toString(), "--lineage", lineage.toString(), "--base-url", fake.url());
	}

	String read(String name) throws IOException {
		return Files.readString(data.resolve(name));
	}

	void write(String name, String text) throws IOException {
		Files.writeString(data.resolve(name), text);
	}

	@Test
	void sheetWritesEventsOfThePeriod() throws Exception {
		Run run = sheet(FakeAdmin.TOKEN, dump);
		assertThat(run.err()).isEmpty();
		assertThat(run.code()).isZero();
		assertThat(read("sheet.json")).isEqualTo(SHEET);
		assertThat(Json.parse(read("sample.json"))).isEqualTo(Map.of("kind", "storyline", "labelRule", 1L,
			"start", "2026-11-04", "end", "2026-11-05", "zone", ZONE,
			"dump", Map.of("name", "fixed.dump", "sha256", DUMP_SHA256),
			"lineage", Map.of("name", "lineage.dump", "sha256", LINEAGE_SHA256)));
		assertThat(run.out()).isEqualTo("시트 " + data.resolve("sheet.json")
			+ ": 사건 3 · 기사 6건(기사 정보가 없어 뺀 기사 1건, 기간 밖이라 뺀 기사 1건)\n");
		// 다시 만들지 않는다 — 라벨을 붙인 시트를 덮지 않게
		Run again = sheet(FakeAdmin.TOKEN, dump);
		assertThat(again.code()).isEqualTo(2);
		assertThat(again.err()).contains("sample.json 가 이미 있다 — 덮지 않는다");
	}

	@Test
	void sheetNeedsTheTokenAndTheDumpFiles() {
		Run noToken = sheet(null, dump);
		assertThat(noToken.code()).isEqualTo(2);
		assertThat(noToken.err()).contains("YOZMNEWS_ADMIN_TOKEN");
		assertThat(fake.requests()).isEmpty();
		Run missing = sheet(FakeAdmin.TOKEN, root.resolve("dumps").resolve("missing.dump"));
		assertThat(missing.code()).isEqualTo(2);
		assertThat(missing.err()).contains("missing.dump 가 없다");
		assertThat(data).doesNotExist();
	}

	@Test
	void articleInTwoEventsStopsTheSheet() {
		admin.events.put(12L, new Object[] {"OPEN", List.of(105L, 106L, 101L)});
		Run run = sheet(FakeAdmin.TOKEN, dump);
		assertThat(run.code()).isEqualTo(2);
		assertThat(run.err()).contains("기사 101 가 사건");
		assertThat(data).doesNotExist();
	}

	/** 시트 · 씨앗(7 — 셋) 뒤 라벨: y ⊃ x, 10 · 11 은 x, 12 는 없음. 큰 표시 y 11-04. */
	void label() throws Exception {
		assertThat(sheet(FakeAdmin.TOKEN, dump).code()).isZero();
		Run first = run("seeds", "--count", "2", "--seed", "7");
		assertThat(first.err()).isEmpty();
		// random.Random(7).shuffle([10, 11, 12]) 를 CPython 3.15.2 에서 직접 돌린 순서: [12, 10, 11]
		assertThat(first.out()).isEqualTo("씨앗 7: 씨앗 사건 2개(시트 사건 3개), labels.json 에 더한 줄 2\n");
		assertThat(Json.parse(read("seeds.json"))).isEqualTo(Map.of("seed", 7L, "events", List.of(12L, 10L)));
		assertThat(read("labels.json")).isEqualTo("""
			{
			  "storylines": [],
			  "relations": [],
			  "big": [],
			  "events": [
			    {"eventId": 12, "storylines": null, "note": ""},
			    {"eventId": 10, "storylines": null, "note": ""}
			  ]
			}
			""");
		write("labels.json", read("labels.json").replace("{\"eventId\": 12, \"storylines\": null, \"note\": \"\"}",
			"{\"eventId\": 12, \"storylines\": [\"-\"], \"note\": \"? 여러 일\"}")
			.replace("{\"eventId\": 10, \"storylines\": null, \"note\": \"\"}",
				"{\"eventId\": 10, \"storylines\": [\"x\"], \"note\": \"\"}"));
		// 늘리기 — --seed 없이 있는 씨앗 값으로, 앞부분이 같고 적은 줄은 남는다
		Run grow = run("seeds", "--count", "3");
		assertThat(grow.err()).isEmpty();
		assertThat(grow.out()).isEqualTo("씨앗 7: 씨앗 사건 3개(시트 사건 3개), labels.json 에 더한 줄 1\n");
		assertThat(Json.parse(read("seeds.json"))).isEqualTo(Map.of("seed", 7L, "events", List.of(12L, 10L, 11L)));
		assertThat(read("labels.json")).contains("{\"eventId\": 12, \"storylines\": [\"-\"], \"note\": \"? 여러 일\"},\n"
			+ "    {\"eventId\": 10, \"storylines\": [\"x\"], \"note\": \"\"},\n"
			+ "    {\"eventId\": 11, \"storylines\": null, \"note\": \"\"}\n");
		write("labels.json", LABELS);
	}

	@Test
	void seedsThenReview() throws Exception {
		label();
		Run run = run("review");
		assertThat(run.err()).isEmpty();
		assertThat(run.out()).isEqualTo(REVIEW);
	}

	@Test
	void seedsWithAnotherSeedValueStops() throws Exception {
		label();
		Run run = run("seeds", "--count", "3", "--seed", "8");
		assertThat(run.code()).isEqualTo(2);
		assertThat(run.err()).contains("씨앗 값이 7 다 — 다른 씨앗 값 8 으로 바꾸지 않는다");
		assertThat(Json.parse(read("seeds.json"))).isEqualTo(Map.of("seed", 7L, "events", List.of(12L, 10L, 11L)));
	}

	@Test
	void seedsWithoutASeedValuePrintsTheOneItChose() throws Exception {
		assertThat(sheet(FakeAdmin.TOKEN, dump).code()).isZero();
		Run run = run("seeds", "--count", "1");
		assertThat(run.err()).isEmpty();
		Object seed = Json.object(Json.parse(read("seeds.json"))).get("seed");
		assertThat(run.out()).isEqualTo("씨앗 " + seed + ": 씨앗 사건 1개(시트 사건 3개), labels.json 에 더한 줄 1\n");
	}

	@Test
	void reviewStopsOnLabelsOutOfRule() throws Exception {
		label();
		write("labels.json", LABELS.replace("{\"eventId\": 11, \"storylines\": [\"x\"], \"note\": \"! 대조로 고침\"}",
			"{\"eventId\": 11, \"storylines\": null, \"note\": \"\"}"));
		Run run = run("review");
		assertThat(run.code()).isEqualTo(2);
		assertThat(run.out()).isEmpty();
		assertThat(run.err()).contains("사건 11 의 storylines 가 비었다");
	}

	@Test
	void storylineCommandsStopOnAnEventSample() throws Exception {
		// 사건 묶기 표본(kind 없음) — 버전을 스토리라인 버전과 같게 두어도 kind 로 멈춘다
		Files.createDirectories(data);
		write("sample.json", "{\"labelRule\": 1, \"start\": \"2026-11-04\", \"end\": \"2026-11-05\", \"zone\": \"Asia/Seoul\"}");
		Run run = run("seeds", "--count", "1");
		assertThat(run.code()).isEqualTo(2);
		assertThat(run.err()).contains("흐름 품질의 표본이 아니다");
		assertThat(data.resolve("seeds.json")).doesNotExist();
	}

	List<String> files() throws IOException {
		try (Stream<Path> paths = Files.walk(root)) {
			return paths.filter(Files::isRegularFile).map(path -> root.relativize(path).toString().replace('\\', '/'))
				.sorted().toList();
		}
	}

	@Test
	void commandsWriteOnlyInsideTheDataDirectoryAndOnlySheetCallsTheApi() throws Exception {
		label();
		int calls = fake.requests().size();
		assertThat(calls).isPositive(); // 대조 — sheet 는 운영자 API 를 불렀다
		assertThat(run("review").code()).isZero();
		assertThat(run("seeds", "--count", "3").code()).isEqualTo(2); // 늘리지 않는 seeds 는 멈춘다
		// seeds · review 는 토큰 없이 돌았고 운영자 API 를 부르지 않았다
		assertThat(fake.requests()).hasSize(calls);
		assertThat(files()).containsExactly("dumps/fixed.dump", "dumps/lineage.dump", "sample/labels.json",
			"sample/sample.json", "sample/seeds.json", "sample/sheet.json");
		// 덤프 파일은 읽기만 한다
		assertThat(Files.readString(dump)).isEqualTo("fixed-dump-bytes\n");
	}

	Path writeResult(String name, String text) throws IOException {
		Path path = Files.createDirectories(root.resolve("candidate")).resolve(name);
		Files.writeString(path, text);
		return path;
	}

	Map<String, Object> record() throws Exception {
		return Json.object(Json.read(data.resolve("results").resolve("20261107-030000.json")));
	}

	static double number(Object value) {
		return ((BigDecimal) value).doubleValue();
	}

	@SuppressWarnings("unchecked")
	static <T> T at(Object value, String... keys) {
		Object current = value;
		for (String key : keys) {
			current = Json.object(current).get(key);
		}
		return (T) current;
	}

	@Test
	void measureRecord() throws Exception {
		// 손 셈(사건 가중 — 기사마다 0.5): 정답 모든 층 10 · 11 = {x, y}, 12 는 없음. 시스템 s1 = {101 ~ 104}, s2 = {105}
		// ALL 정밀도 — 101 ~ 104 는 s1 동반 넷이 모두 min(1, 2) ÷ 1 = 1, 105 · 106 은 저 혼자 — 1
		// ALL 재현율 — 101 ~ 104 는 동반 넷이 min(1, 2) ÷ 2 = 0.5, 105 는 (1 + 0) ÷ 2, 106 도 0.5 — 0.5, F1 2/3
		// TOP · LEAF 는 10 · 11 의 표지가 하나(y · x) — 재현율 (4·0.5·1 + 2·0.5·0.5) ÷ 3 = 5/6, F1 10/11
		label();
		int calls = fake.requests().size();
		Path result = writeResult("same.json", SAME_RESULT);
		Run run = run("measure", "--result", result.toString(), "--note", "app=abc123");
		assertThat(run.err()).isEmpty();
		assertThat(run.code()).isZero();
		Map<String, Object> record = record();
		assertThat(record.get("format")).isEqualTo(3L);
		assertThat(record.get("measuredAt")).isEqualTo("2026-11-07T03:00:00Z");
		assertThat(record.get("sample")).isEqualTo(Map.of("start", "2026-11-04", "end", "2026-11-05", "zone", ZONE,
			"labelRule", 1L, "dump", Map.of("name", "fixed.dump", "sha256", DUMP_SHA256),
			"lineage", Map.of("name", "lineage.dump", "sha256", LINEAGE_SHA256)));
		assertThat(record.get("files")).isEqualTo(FILE_SHA256);
		assertThat(record.get("result")).isEqualTo(Map.of("runKind", "SAME_DUMP", "meta", Map.of(
			"lineage", LINEAGE_SHA256, "dump", DUMP_SHA256, "method", "baseline", "createdAt", "2026-11-20T03:00:00Z",
			"eventCriteria", Map.of("upper", new BigDecimal("0.8")), "embeddingModel", "onnx/e5-small",
			"judgementModels", List.of("jev-a"), "linking", Map.of("window", 14L))));
		assertThat(record.get("counts")).isEqualTo(Map.ofEntries(
			Map.entry("sheetEvents", 3L), Map.entry("sheetArticles", 6L), Map.entry("seedEvents", 3L),
			Map.entry("seedArticles", 6L), Map.entry("seedsWithoutStoryline", 1L), Map.entry("labeledEvents", 3L),
			Map.entry("memberEvents", 2L), Map.entry("goldStorylines", Map.of("ALL", 2L, "TOP", 1L, "LEAF", 1L)),
			Map.entry("relations", 1L), Map.entry("bigMarks", 1L), Map.entry("ambiguousEvents", 1L),
			Map.entry("againstEvents", 1L), Map.entry("systemStorylines", 2L), Map.entry("matchedSystemStorylines", 1L),
			Map.entry("resultArticlesOutsideSheet", 1L),
			Map.entry("bySource", Map.of("JTBC", 1L, "SBS", 2L, "경향", 1L, "동아", 2L)),
			Map.entry("byDay", Map.of("2026-11-04", 3L, "2026-11-05", 3L))));
		assertThat(record.get("settings")).isEqualTo(Map.of("farPairDays", 5L, "matchFloor", new BigDecimal("0.5"),
			"bootstrapRounds", 1000L, "bootstrapSeed", 20261111L));
		assertThat(record.get("notes")).isEqualTo(Map.of("app", "abc123"));
		Map<String, double[]> expected = Map.of("ALL", new double[] {1.0, 0.5, 2.0 / 3}, "TOP",
			new double[] {1.0, 5.0 / 6, 10.0 / 11}, "LEAF", new double[] {1.0, 5.0 / 6, 10.0 / 11});
		expected.forEach((view, values) -> {
			Object event = at(record, "metrics", "views", view, "bCubed", "event");
			assertThat(number(at(event, "precision"))).as(view).isCloseTo(values[0], within(1e-12));
			assertThat(number(at(event, "recall"))).as(view).isCloseTo(values[1], within(1e-12));
			assertThat(number(at(event, "f1"))).as(view).isCloseTo(values[2], within(1e-12));
		});
		// 씨앗 사건 셋의 ALL 정밀도 · 재현율이 모두 같아 부트스트랩 구간이 값에 붙는다
		Map<String, Double> allValues = Map.of("precision", 1.0, "recall", 0.5, "f1", 2.0 / 3);
		allValues.forEach((key, value) -> {
			List<Object> bounds = at(record, "metrics", "views", "ALL", "bCubed", "event", "interval", key);
			bounds.forEach(bound -> assertThat(number(bound)).isCloseTo(value, within(1e-12)));
		});
		Object article = at(record, "metrics", "views", "ALL", "bCubed", "article");
		assertThat(number(at(article, "precision"))).isCloseTo(1.0, within(1e-12));
		assertThat(number(at(article, "recall"))).isCloseTo(0.5, within(1e-12));
		// 정답 스토리라인별 대응 — ALL 은 x · y 둘, TOP 은 y 하나 · LEAF 는 x 하나, 모두 s1 이 같은 기사
		assertThat(Stream.of("ALL", "TOP", "LEAF").map(view -> (Object) at(record, "metrics", "views", view, "matches",
			"storylines")).toList()).containsExactly(2L, 1L, 1L);
		for (String bound : List.of("mean", "min")) {
			Map<String, Object> values = at(record, "metrics", "views", "ALL", "matches", bound);
			values.values().forEach(value -> assertThat(number(value)).isCloseTo(1.0, within(1e-12)));
		}
		// 이틀 표본 — 5일 이상 쌍이 없다
		Map<String, Object> farPairs = at(record, "metrics", "views", "ALL", "farPairs");
		assertThat(farPairs).containsEntry("recall", null).containsEntry("pairs", 0L);
		// s1 은 x 에 대응(자카드 x · y 같음 — 표지 순 앞). 정답 관계 y ⊃ x 는 결과에 관계가 없어 못 찾음
		Map<String, Object> relations = at(record, "metrics", "relations");
		assertThat(relations).containsEntry("judged", 0L).containsEntry("correct", 0L).containsEntry("unmapped", 0L)
			.containsEntry("sameGold", 0L).containsEntry("precision", null).containsEntry("gold", 1L)
			.containsEntry("found", 0L).containsEntry("recall", new BigDecimal("0.0"));
		// 큰 표시 (s1 → x, 11-04) 는 정답 (y, 11-04) 와 달라 틀림 — 0/1, Wilson 상한은 산식을 따로 셈한 값
		Map<String, Object> big = at(record, "metrics", "big");
		assertThat(List.of(big.get("judged"), big.get("correct"), big.get("outside"))).containsExactly(1L, 0L, 0L);
		assertThat(number(big.get("precision"))).isEqualTo(0.0);
		List<Object> interval = at(big, "interval");
		assertThat(number(interval.get(0))).isEqualTo(0.0);
		assertThat(number(interval.get(1))).isCloseTo(0.793451, within(1e-6));
		// 정답 큰 표시 하나를 못 찾았다 — 0/1. 날마다 수는 표본 이틀 모두(표시가 없는 날은 0)
		assertThat(List.of(big.get("found"), big.get("gold"))).containsExactly(0L, 1L);
		assertThat(number(big.get("recall"))).isEqualTo(0.0);
		assertThat(big.get("byDay")).isEqualTo(Map.of("2026-11-04", Map.of("system", 1L, "gold", 1L),
			"2026-11-05", Map.of("system", 0L, "gold", 0L)));
		assertThat(run.out()).contains("큰 화제 정밀도 0.0000(0/1) · 재현율 0.0000(0/1)", "기록 ",
			"주의 — 결과 파일의 시트 밖 기사 1");
		// 운영자 API 를 부르지 않았고 토큰 없이 돌았다, 기록에 제목이 없다
		assertThat(fake.requests()).hasSize(calls);
		assertThat(read("results/20261107-030000.json")).doesNotContain("첫 사건 기사");
	}

	@Test
	void measureBigRecallCountsGoldMarksNotSystemMarks() throws Exception {
		// 정답 큰 표시 넷 — x · y 가 이틀 모두. 결과: sA = 사건 10, sB = 사건 11 은 둘 다 x 에 대응하고(x · y 의 자카드가 같아
		// 표지 순 앞), sZ = 105 는 정답이 없는 사건이라 대응이 없다. 큰 표시는 셋 모두 11-04
		// 맞음 둘(sA · sB)이 같은 정답 큰 표시 (x, 11-04) 하나를 가리킨다 — 정밀도 2/3, 재현율 1/4
		label();
		write("labels.json", LABELS.replace("{\"storyline\": \"y\", \"day\": \"2026-11-04\"}",
			"{\"storyline\": \"x\", \"day\": \"2026-11-04\"},\n    {\"storyline\": \"x\", \"day\": \"2026-11-05\"},\n"
				+ "    {\"storyline\": \"y\", \"day\": \"2026-11-04\"},\n    {\"storyline\": \"y\", \"day\": \"2026-11-05\"}"));
		String text = SAME_RESULT.replace("{\"id\": \"s1\", \"articles\": [101, 102, 103, 104]}, {\"id\": \"s2\", "
				+ "\"articles\": [105, 999]}", "{\"id\": \"sA\", \"articles\": [101, 102]}, {\"id\": \"sB\", \"articles\": "
				+ "[103, 104]}, {\"id\": \"sZ\", \"articles\": [105]}")
			.replace("\"big\": [{\"storyline\": \"s1\", \"day\": \"2026-11-04\"}]", "\"big\": [{\"storyline\": \"sA\", "
				+ "\"day\": \"2026-11-04\"}, {\"storyline\": \"sB\", \"day\": \"2026-11-04\"}, {\"storyline\": \"sZ\", "
				+ "\"day\": \"2026-11-04\"}]");
		assertThat(text).contains("\"sZ\", \"day\"");
		Run run = run("measure", "--result", writeResult("three.json", text).toString());
		assertThat(run.err()).isEmpty();
		Map<String, Object> big = at(record(), "metrics", "big");
		assertThat(List.of(big.get("judged"), big.get("correct"), big.get("outside"))).containsExactly(3L, 2L, 0L);
		assertThat(number(big.get("precision"))).isCloseTo(2.0 / 3, within(1e-12));
		assertThat(List.of(big.get("found"), big.get("gold"))).containsExactly(1L, 4L);
		assertThat(number(big.get("recall"))).isEqualTo(0.25);
		assertThat(big.get("byDay")).isEqualTo(Map.of("2026-11-04", Map.of("system", 3L, "gold", 2L),
			"2026-11-05", Map.of("system", 0L, "gold", 2L)));
		assertThat(run.out()).contains("큰 화제 정밀도 0.6667(2/3) · 재현율 0.2500(1/4)");
	}

	@Test
	void containmentInTheResultIsClosedAndNarrowedPerView() throws Exception {
		// 정답: 10 · 11 은 x, y ⊃ x. 결과: sP = {101, 102}, sC = {103, 104}, sP ⊃ sC — 도구가 위로 닫아 103 · 104 는 sP 에도 든다
		// TOP — 정답 {y}, 시스템 101 ~ 104 모두 {sP}: 사건 10 · 11 의 재현율 1, 사건 12 는 0.5 — 5/6
		//   시스템을 닫지 않으면 101 · 102 와 103 · 104 가 갈려 사건 10 · 11 이 0.5 — 1/2 가 된다
		// LEAF — 정답 {x}, 시스템 101 · 102 는 {sP} · 103 · 104 는 {sC}: 사건 10 · 11 이 0.5 — 1/2
		// ALL — 정답 {x, y}, 시스템 101 · 102 는 {sP} · 103 · 104 는 {sP, sC}: 101 은 동반 넷이 모두 min(2, 1) ÷ 2 = 0.5,
		//   103 은 (0.5 + 0.5 + 1 + 1) ÷ 4 = 0.75 — (0.5 + 0.75 + 0.5) ÷ 3 = 7/12
		label();
		Run run = run("measure", "--result", writeResult("containing.json", CONTAINING_RESULT).toString());
		assertThat(run.err()).isEmpty();
		// 결과에 큰 표시가 없다 — 정밀도는 잴 수 없고 정답 큰 표시 하나를 못 찾았다
		assertThat(run.out()).contains("큰 화제 정밀도 없음 · 재현율 0.0000(0/1)");
		Map<String, Object> record = record();
		Map<String, Double> recalls = Map.of("ALL", 7.0 / 12, "TOP", 5.0 / 6, "LEAF", 0.5);
		recalls.forEach((view, recall) -> {
			Object event = at(record, "metrics", "views", view, "bCubed", "event");
			assertThat(number(at(event, "precision"))).as(view).isCloseTo(1.0, within(1e-12));
			assertThat(number(at(event, "recall"))).as(view).isCloseTo(recall, within(1e-12));
		});
		// 대응은 닫은 시스템으로 정한다 — sP · sC 모두 x. 양 끝이 같은 정답인 포함은 판정에서 뺀다
		Map<String, Object> relations = at(record, "metrics", "relations");
		assertThat(relations).containsEntry("judged", 0L).containsEntry("sameGold", 1L).containsEntry("unmapped", 0L)
			.containsEntry("precision", null).containsEntry("gold", 1L).containsEntry("found", 0L);
		assertThat((Object) at(record, "counts", "systemStorylines")).isEqualTo(3L);
		assertThat((Object) at(record, "counts", "matchedSystemStorylines")).isEqualTo(2L);
	}

	@Test
	void resultWhoseContainmentLoopsStops() throws Exception {
		label();
		String looping = CONTAINING_RESULT.replace(
			"[{\"source\": \"sP\", \"target\": \"sC\", \"kind\": \"CONTAINS\"}]",
			"[{\"source\": \"sP\", \"target\": \"sC\", \"kind\": \"CONTAINS\"}, {\"source\": \"sC\", \"target\": \"sP\", "
				+ "\"kind\": \"CONTAINS\"}]");
		Run run = run("measure", "--result", writeResult("looping.json", looping).toString());
		assertThat(run.code()).isEqualTo(2);
		assertThat(run.err()).contains("relations 의 CONTAINS 가 돌아 제자리로 온다 — sC ⊃ sP ⊃ sC");
		assertThat(data.resolve("results")).doesNotExist();
	}

	@Test
	void otherRunIsMeasuredByArticle() throws Exception {
		label();
		Path same = writeResult("same.json", SAME_RESULT);
		Path other = writeResult("other.json", OTHER_RESULT);
		assertThat(run("measure", "--result", same.toString()).code()).isZero();
		Object samePrecision = at(record(), "metrics", "views", "ALL", "bCubed", "event", "precision");
		Files.delete(data.resolve("results").resolve("20261107-030000.json"));
		Run run = run("measure", "--result", other.toString());
		assertThat(run.err()).isEmpty();
		Map<String, Object> record = record();
		assertThat((Object) at(record, "result", "runKind")).isEqualTo("OTHER_RUN");
		// 기사 104 하나를 옮긴 결과는 값이 다르다 — 104 의 정밀도가 (0.5 + 0) ÷ 1
		assertThat((Object) at(record, "metrics", "views", "ALL", "bCubed", "event", "precision")).isNotEqualTo(samePrecision);
	}

	@Test
	void resultOfAnotherLineageStops() throws Exception {
		label();
		Path result = writeResult("far.json", SAME_RESULT.replace(LINEAGE_SHA256, "c".repeat(64)));
		Run measure = run("measure", "--result", result.toString());
		assertThat(measure.code()).isEqualTo(2);
		assertThat(measure.err()).contains("다른 계보의 결과는 기사 ID 가 다른 기사일 수 있다");
		assertThat(data.resolve("results")).doesNotExist();
		Run review = run("review", "--against", result.toString());
		assertThat(review.code()).isEqualTo(2);
		assertThat(review.err()).contains("다른 계보");
	}

	@Test
	void reviewAgainstAResult() throws Exception {
		label();
		Run run = run("review", "--against", writeResult("other.json", OTHER_RESULT).toString());
		assertThat(run.err()).isEmpty();
		assertThat(run.out()).isEqualTo(AGAINST);
	}

	@Test
	void measureAndReviewWriteOnlyTheRecordInsideTheDataDirectory() throws Exception {
		label();
		Path same = writeResult("same.json", SAME_RESULT);
		List<String> before = files();
		int calls = fake.requests().size();
		assertThat(run("review", "--against", same.toString()).code()).isZero();
		assertThat(run("measure", "--result", same.toString()).code()).isZero();
		List<String> added = new ArrayList<>(files());
		added.removeAll(before);
		assertThat(added).containsExactly("sample/results/20261107-030000.json");
		assertThat(fake.requests()).hasSize(calls);
	}
}
