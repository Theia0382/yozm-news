package net.yozmnews.clusterquality.event;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.yozmnews.clusterquality.Main;
import net.yozmnews.clusterquality.common.FakeServer;
import net.yozmnews.clusterquality.common.Json;

/**
 * 사건 묶기 명령 끝까지 — 가짜 운영자 API 에 대해 돌린다. 기대값은 고정물에서 손으로 셈한 리터럴이다.
 */
class EventCommandsTest {

	static final String TOKEN = FakeAdmin.TOKEN;
	static final String ZONE = "Asia/Seoul";
	static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-07T03:00:00Z"), ZoneOffset.UTC); // 11-07 12:00 KST

	static final String LABELS = """
		{
		  "articles": [
		    {"articleId": 101, "publishedAt": "2026-11-04T01:00:00Z", "sources": ["동아"], "title": "첫 사건 기사 하나", "event": "a", "note": ""},
		    {"articleId": 102, "publishedAt": "2026-11-04T02:00:00Z", "sources": ["경향"], "title": "첫 사건 기사 둘", "event": "a", "note": ""},
		    {"articleId": 103, "publishedAt": "2026-11-04T03:00:00Z", "sources": ["SBS"], "title": "첫 사건 기사 셋", "event": "a", "note": ""},
		    {"articleId": 104, "publishedAt": "2026-11-05T01:00:00Z", "sources": ["JTBC"], "title": "둘째 사건 기사", "event": "b", "note": ""},
		    {"articleId": 105, "publishedAt": "2026-11-05T02:00:00Z", "sources": ["동아"], "title": "오늘의 주요 뉴스", "event": "-", "note": ""}
		  ]
		}
		""";
	static final String LABELS_SHA256 = "c9f0aef44960e96875135fe8c2004162279c4cde2c921d1648f8b8db01b0e49e";
	static final String SAMPLE = "{\"labelRule\": 2, \"start\": \"2026-11-04\", \"end\": \"2026-11-05\", \"zone\": \"Asia/Seoul\"}";

	static final String SHEET = """
		{
		  "articles": [
		    {"articleId": 101, "publishedAt": "2026-11-04T01:00:00Z", "sources": ["동아"], "title": "첫 사건 기사 하나", "event": null, "note": ""},
		    {"articleId": 102, "publishedAt": "2026-11-04T02:00:00Z", "sources": ["경향"], "title": "첫 사건 기사 둘", "event": null, "note": ""},
		    {"articleId": 103, "publishedAt": "2026-11-04T03:00:00Z", "sources": ["SBS"], "title": "첫 사건 기사 셋", "event": null, "note": ""},
		    {"articleId": 104, "publishedAt": "2026-11-05T01:00:00Z", "sources": ["JTBC"], "title": "둘째 사건 기사", "event": null, "note": ""},
		    {"articleId": 105, "publishedAt": "2026-11-05T02:00:00Z", "sources": ["동아"], "title": "오늘의 주요 뉴스", "event": null, "note": ""},
		    {"articleId": 106, "publishedAt": "2026-11-05T03:00:00Z", "sources": ["SBS"], "title": "라벨 밖 기사", "event": null, "note": ""}
		  ]
		}
		""";

	@TempDir
	Path temporary;
	Path data;
	FakeAdmin admin = new FakeAdmin();
	FakeServer fake;

	@BeforeEach
	void start() {
		data = temporary.resolve("sample");
		fake = admin();
	}

	@AfterEach
	void stop() {
		fake.close();
	}

	FakeServer admin() {
		return new FakeServer(admin::serve);
	}

	record Run(int code, String out, String err) {
	}

	Run run(List<String> args, String token, String baseUrl) {
		List<String> full = new ArrayList<>(List.of("event"));
		full.addAll(args);
		full.addAll(List.of("--data", data.toString()));
		if (args.getFirst().equals("sheet") || args.getFirst().equals("measure")) {
			full.addAll(List.of("--base-url", baseUrl == null ? fake.url() : baseUrl));
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ByteArrayOutputStream err = new ByteArrayOutputStream();
		int code = Main.run(full.toArray(String[]::new), token == null ? Map.of() : Map.of("YOZMNEWS_ADMIN_TOKEN", token),
			new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8), CLOCK);
		return new Run(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
	}

	Run run(String... args) {
		return run(List.of(args), TOKEN, null);
	}

	void writeFixture(String labels) throws IOException {
		Files.createDirectories(data);
		Files.writeString(data.resolve("sample.json"), SAMPLE);
		Files.writeString(data.resolve("articles.json"), labels);
	}

	@Test
	void sheetWritesAssignedArticlesOfThePeriod() throws Exception {
		Run run = run("sheet", "--from", "2026-11-04", "--to", "2026-11-05", "--zone", ZONE);
		assertThat(run.err()).isEmpty();
		assertThat(run.code()).isZero();
		// 시트 전체를 리터럴과 견준다 — 사건 ID 칸이 없고, 표본 밖 199 · 지운 107 이 없고, 합쳐진 13 의 기사는 한 번만 있다
		assertThat(Files.readString(data.resolve("articles.json"))).isEqualTo(SHEET);
		assertThat(Json.read(data.resolve("sample.json"))).isEqualTo(Map.of("labelRule", 2L, "start", "2026-11-04",
			"end", "2026-11-05", "zone", ZONE));
		assertThat(run.out()).contains("기사 6건(기사 정보가 없어 뺀 기사 1건)");
		Run again = run("sheet", "--from", "2026-11-04", "--to", "2026-11-05", "--zone", ZONE);
		assertThat(again.code()).isEqualTo(2);
		assertThat(again.err()).contains("이미 있다");
	}

	@Test
	void review() throws Exception {
		writeFixture(LABELS);
		Run run = run("review");
		assertThat(run.code()).isZero();
		assertThat(run.out()).contains("== a · 3건\n", "== b · 1건\n", "== 뺀 기사 1건");
		// 검토 화면에는 제목이 있다 — 아래 measure 검사의 대조 leg
		assertThat(run.out()).contains("첫 사건 기사 하나");
		assertThat(run.out()).contains("  11-04 10:00 [동아] 101 첫 사건 기사 하나\n");
	}

	@Test
	void reviewSampleIncludesAmbiguousExcludedArticles() throws Exception {
		writeFixture(LABELS.replace("\"오늘의 주요 뉴스\", \"event\": \"-\", \"note\": \"\"",
				"\"오늘의 주요 뉴스\", \"event\": \"-\", \"note\": \"? 여러 일을 모은 기사\"")
			.replace("\"첫 사건 기사 하나\", \"event\": \"a\", \"note\": \"\"",
				"\"첫 사건 기사 하나\", \"event\": \"a\", \"note\": \"? 갈래가 애매하다\""));
		Run run = run("review", "--sample", "0", "--seed", "1");
		assertThat(run.code()).isZero();
		assertThat(run.out()).contains("씨앗 1");
		// 뺀 기사에 단 ? 도 검토 대상이다
		assertThat(run.out()).contains("105 오늘의 주요 뉴스  (? 여러 일을 모은 기사)");
		// 대조 — 애매한 기사가 든 a 는 나오고, 표본 0 · 애매한 기사가 없는 b 는 나오지 않는다
		assertThat(run.out()).contains("첫 사건 기사 하나").doesNotContain("둘째 사건 기사");
	}

	@Test
	void reviewSampleDrawsWithTheCpythonSequence() throws Exception {
		// 정답 사건 c · d · e · a 가운데 2건 이상인 것 셋(a · c · d) — random.Random(7).sample(["a", "c", "d"], 2)
		// 은 CPython 3.15.2 에서 ["c", "a"] 다
		String extra = LABELS.replace("\"둘째 사건 기사\", \"event\": \"b\"", "\"둘째 사건 기사\", \"event\": \"c\"")
			.replace("\"오늘의 주요 뉴스\", \"event\": \"-\"", "\"오늘의 주요 뉴스\", \"event\": \"c\"")
			.replace("\"첫 사건 기사 셋\", \"event\": \"a\"", "\"첫 사건 기사 셋\", \"event\": \"d\"");
		extra = extra.replace("\n  ]", ",\n    {\"articleId\": 106, \"publishedAt\": \"2026-11-05T03:00:00Z\", "
			+ "\"sources\": [\"SBS\"], \"title\": \"라벨 밖 기사\", \"event\": \"d\", \"note\": \"\"}\n  ]");
		writeFixture(extra);
		Run run = run("review", "--sample", "2", "--seed", "7");
		assertThat(run.code()).isZero();
		List<String> headings = run.out().lines().filter(line -> line.startsWith("== ") && line.contains("건"))
			.filter(line -> !line.startsWith("== 뺀")).toList();
		assertThat(headings).containsExactly("== c · 2건", "== a · 2건");
	}

	@Test
	void reviewRejectsNegativeSample() throws Exception {
		writeFixture(LABELS);
		assertThat(run("review", "--sample", "-1").code()).isEqualTo(2);
	}

	String labelSheetAndMeasure() throws Exception {
		Run sheet = run("sheet", "--from", "2026-11-04", "--to", "2026-11-05", "--zone", ZONE);
		assertThat(sheet.err()).isEmpty();
		Path path = data.resolve("articles.json");
		Map<Long, String> gold = Map.of(101L, "a", 102L, "a", 103L, "a", 104L, "b");
		String text = Files.readString(path);
		String labeled = text.lines().map(line -> {
			for (Map.Entry<Long, String> entry : gold.entrySet()) {
				if (line.contains("\"articleId\": " + entry.getKey() + ",")) {
					return line.replace("\"event\": null", "\"event\": \"" + entry.getValue() + "\"");
				}
			}
			return line.replace("\"event\": null", "\"event\": \"-\"");
		}).collect(Collectors.joining("\n", "", "\n"));
		Files.writeString(path, labeled);
		Run measure = run("measure", "--embedding-model", "m");
		assertThat(measure.err()).isEmpty();
		assertThat(measure.code()).isZero();
		return Files.readString(path);
	}

	@Test
	void sheetFeedsMeasure() throws Exception {
		// 대조 leg — 발행 시각이 초 단위
		assertThat(labelSheetAndMeasure()).contains("{\"articleId\": 101, \"publishedAt\": \"2026-11-04T01:00:00Z\",");
	}

	@Test
	void subSecondPublishedAtSurvivesTheSheet() throws Exception {
		// 발행 시각을 읽지 못한 기사는 받은 시각(소수 초)을 발행 시각으로 갖는다 — 시트가 소수 초를 버리면 측정이 어긋남으로 멈춘다
		admin.articles.put(101L, new Object[] {"2026-11-04T01:00:00.123456Z", List.of("동아"), "첫 사건 기사 하나"});
		assertThat(labelSheetAndMeasure()).contains("\"publishedAt\": \"2026-11-04T01:00:00.123456Z\"");
	}

	@Test
	void measureRecord() throws Exception {
		writeFixture(LABELS);
		Run run = run("measure", "--embedding-model", "onnx/e5-small", "--note", "app=abc123");
		assertThat(run.err()).isEmpty();
		assertThat(run.code()).isZero();
		Path recordPath = data.resolve("results").resolve("20261107-030000.json");
		Map<String, Object> record = Json.object(Json.read(recordPath));
		assertThat(record.get("format")).isEqualTo(4L);
		assertThat(record.get("measuredAt")).isEqualTo("2026-11-07T03:00:00Z");
		assertThat(record.get("sample")).isEqualTo(Map.of("start", "2026-11-04", "end", "2026-11-05", "zone", ZONE,
			"labelRule", 2L));
		assertThat(record.get("labels")).isEqualTo(Map.of("articlesSha256", LABELS_SHA256));
		assertThat(record.get("counts")).isEqualTo(Map.of("articles", 4L, "excluded", 1L, "goldEvents", 2L,
			"bySource", Map.of("JTBC", 1L, "SBS", 1L, "경향", 1L, "동아", 1L),
			"byDay", Map.of("2026-11-04", 3L, "2026-11-05", 1L),
			"unlabeledSystemArticles", 2L, "closedSystemEvents", 1L));
		assertThat(Json.object(Json.object(record.get("counts")).get("bySource")).keySet())
			.containsExactly("JTBC", "SBS", "경향", "동아");
		assertThat(record.get("settings")).isEqualTo(Map.of(
			"assignment", Map.of("windowSeconds", 259200L, "upper", new java.math.BigDecimal("0.8"),
				"lower", new java.math.BigDecimal("0.55"), "store", new java.math.BigDecimal("0.4"),
				"probability", new java.math.BigDecimal("0.5")),
			"judgementModels", List.of("jev-a", "jev-b"),
			"embeddingModel", "onnx/e5-small", "notes", Map.of("app", "abc123")));
		Map<String, Object> bcubed = Json.object(record.get("bCubed"));
		assertThat(((java.math.BigDecimal) bcubed.get("precision")).doubleValue()).isEqualTo(0.75);
		assertThat(((java.math.BigDecimal) bcubed.get("recall")).doubleValue()).isCloseTo(2.0 / 3, org.assertj.core.api.Assertions.within(1e-12));
		assertThat(((java.math.BigDecimal) bcubed.get("f1")).doubleValue()).isCloseTo(12.0 / 17, org.assertj.core.api.Assertions.within(1e-12));
		assertThat(List.of(bcubed.get("systemEvents"), bcubed.get("unassigned"), bcubed.get("goldSingletons"),
			bcubed.get("systemSingletons"))).containsExactly(2L, 0L, 1L, 0L);
		// 큰 판정은 재지 않는다 — 기록에 그 칸이 없고, 큰 판정 엔드포인트를 부르지 않는다
		assertThat(record.keySet()).containsExactlyInAnyOrder("bCubed", "counts", "format", "labels", "measuredAt",
			"sample", "settings");
		Set<String> paths = fake.requests().stream().map(FakeServer.Request::path).collect(Collectors.toSet());
		assertThat(paths).contains("/api/admin/events");
		assertThat(paths.stream().filter(path -> path.contains("big"))).isEmpty();
		assertThat(run.out()).doesNotContain("큰 ");
		assertThat(run.out()).contains("B-cubed P 0.7500 · R 0.6667 · F1 0.7059 — 기사 4 · 정답 사건 2 · 시스템 사건 2 · 배정 없음 0");
		// 측정은 기사 텍스트를 내지 않고, 토큰을 출력 · 기록에 싣지 않는다
		String text = run.out() + Files.readString(recordPath);
		for (Object[] article : admin.articles.values()) {
			if (article[2] != null) {
				assertThat(text).doesNotContain((String) article[2]);
			}
		}
		assertThat(text).doesNotContain(TOKEN);
	}

	@Test
	void removedCommandsAreRejected() throws Exception {
		writeFixture(LABELS);
		Run events = run(List.of("events"), TOKEN, null);
		assertThat(events.code()).isEqualTo(2);
		assertThat(events.err()).contains("events");
		Run big = run("measure", "--embedding-model", "m", "--big-criteria", "2:2.5");
		assertThat(big.code()).isEqualTo(2);
		assertThat(big.err()).contains("--big-criteria");
		// 대조 — 같은 표본으로 남은 명령은 돈다
		assertThat(run("review").code()).isZero();
		assertThat(fake.requests()).isEmpty();
	}

	@Test
	void articleInTwoEventsStops() throws Exception {
		writeFixture(LABELS);
		admin.events.put(12L, new Object[] {"OPEN", List.of(105L, 106L, 101L)});
		Run run = run("measure", "--embedding-model", "m");
		assertThat(run.code()).isEqualTo(2);
		assertThat(run.err()).contains("기사 101 가 사건");
		assertThat(data.resolve("results")).doesNotExist();
	}

	@Test
	void publishedAtMismatchStops() throws Exception {
		writeFixture(LABELS.replace("\"articleId\": 101, \"publishedAt\": \"2026-11-04T01:00:00Z\"",
			"\"articleId\": 101, \"publishedAt\": \"2026-11-04T01:00:01Z\""));
		Run run = run("measure", "--embedding-model", "m");
		assertThat(run.code()).isEqualTo(2);
		assertThat(run.err()).contains("기사 101 의 발행 시각이");
	}

	@Test
	void sampleOfAnotherLabelRuleStops() throws Exception {
		// 다른 버전의 라벨 기준으로 만든 표본은 재지 않는다 — 버전이 다른 결과를 견주지 않게
		writeFixture(LABELS);
		Files.writeString(data.resolve("sample.json"), SAMPLE.replace("\"labelRule\": 2", "\"labelRule\": 1"));
		Run run = run("measure", "--embedding-model", "m");
		assertThat(run.code()).isEqualTo(2);
		assertThat(run.err()).isEqualTo("멈춤 — " + data.resolve("sample.json")
			+ ": 라벨 기준 버전 1 로 만든 표본이다 — 이 도구는 버전 2 이다\n");
		assertThat(data.resolve("results")).doesNotExist();
		assertThat(fake.requests()).isEmpty();
	}

	@Test
	void wrongToken() throws Exception {
		writeFixture(LABELS);
		Run run = run(List.of("measure", "--embedding-model", "m"), "wrong-token-value", null);
		assertThat(run.code()).isEqualTo(3);
		assertThat(run.err()).contains("401", "운영자 토큰을 확인한다").doesNotContain("wrong-token-value");
	}

	@Test
	void missingToken() throws Exception {
		writeFixture(LABELS);
		Run run = run(List.of("measure", "--embedding-model", "m"), null, null);
		assertThat(run.code()).isEqualTo(2);
		assertThat(run.err()).contains("YOZMNEWS_ADMIN_TOKEN");
		assertThat(fake.requests()).isEmpty();
	}

	@Test
	void serverPeriodLimitIsReported() {
		Run run = run("sheet", "--from", "2026-10-01", "--to", "2026-11-05", "--zone", ZONE);
		assertThat(run.code()).isEqualTo(3);
		assertThat(run.err()).contains("기간은 31일까지다").doesNotContain(TOKEN);
		assertThat(data).doesNotExist();
	}

	@Test
	void redirectIsNotFollowed() {
		try (FakeServer other = admin()) {
			// 대조 leg — 두 번째 서버에 직접 보낸 요청은 기록된다
			assertThat(run(List.of("sheet", "--from", "2026-11-04", "--to", "2026-11-05", "--zone", ZONE), TOKEN,
				other.url()).code()).isZero();
			assertThat(other.requests()).isNotEmpty();
			int before = other.requests().size();
			admin.redirectTo = other.url();
			data = data.resolveSibling("second");
			Run run = run("sheet", "--from", "2026-11-04", "--to", "2026-11-05", "--zone", ZONE);
			assertThat(run.code()).isEqualTo(3);
			assertThat(run.err()).contains("302");
			assertThat(other.requests()).hasSize(before);
		}
	}
}
