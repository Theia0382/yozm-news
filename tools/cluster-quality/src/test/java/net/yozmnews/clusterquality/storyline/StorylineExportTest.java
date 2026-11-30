package net.yozmnews.clusterquality.storyline;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.yozmnews.clusterquality.Main;
import net.yozmnews.clusterquality.common.FakeServer;
import net.yozmnews.clusterquality.common.Json;
import net.yozmnews.clusterquality.event.FakeAdmin;

/**
 * 스토리라인 결과 파일 · 물은 쌍 파일 내보내기 끝까지 — 사건 묶기 시험의 가짜 운영자 API 에 스토리라인 경로를 더해 돌린다.
 * 기대값은 고정물에서 손으로 적은 리터럴이다.
 */
class StorylineExportTest {

	static Map<String, Object> judgement(long id, long first, long second, String model, String reading, Double sameMatter) {
		boolean read = reading.equals("READ");
		Map<String, Object> json = new LinkedHashMap<>();
		json.put("id", id);
		json.put("firstId", first);
		json.put("secondId", second);
		json.put("modelVersion", model);
		json.put("reading", reading);
		json.put("none", read ? 0.1 : null);
		json.put("sameMatter", read ? sameMatter : null);
		json.put("secondPartOfFirst", read ? 0.7 : null);
		json.put("firstPartOfSecond", read ? 0.05 : null);
		json.put("firstLedToSecond", read ? 0.1 : null);
		json.put("secondLedToFirst", read ? 0.05 : null);
		json.put("firstOneMatter", read ? 0.8 : null);
		json.put("secondOneMatter", read ? 0.6 : null);
		return json;
	}

	static Map<String, Object> asked(long other, String outcome, long smaller, Long judgementId, Object found) {
		Map<String, Object> json = new LinkedHashMap<>();
		json.put("otherId", other);
		json.put("smallerEvents", smaller);
		json.put("outcome", outcome);
		json.put("askedAt", "2026-11-06T00:00:00Z");
		json.put("judgementId", judgementId);
		json.put("judgement", found);
		return json;
	}

	static final Map<String, Object> CONTAINS = Map.of("kind", "CONTAINS", "sourceId", 20L, "targetId", 21L,
		"judgement", judgement(501, 20, 21, "jev-r1", "READ", null));

	/**
	 * 스토리라인 20 은 사건 10(직접) · 11(하위 21 에서), 21 은 사건 11, 22 는 기사 없는 사건 14 만 — 내지 않는다. 목록의 23 은
	 * 그새 20 에 합쳐졌다(상세가 20 을 낸다). 21 → 40 은 내보내지 않은 스토리라인과의 이어짐이라 뺀다. 물은 쌍 (21, 31) 은
	 * 원본의 앞이 31 · 뒤가 21.
	 */
	static final Map<Long, Object> DETAILS = new HashMap<>(Map.of(
		20L, Map.of("id", 20L, "events", List.of(Map.of("id", 10L, "direct", true), Map.of("id", 11L, "direct", false)),
			"relations", List.of(CONTAINS),
			"asked", List.of(asked(21, "LINKED", 3, 501L, judgement(501, 20, 21, "jev-r1", "READ", null)),
				asked(30, "NOTHING_TO_ASK", 4, null, null))),
		21L, Map.of("id", 21L, "events", List.of(Map.of("id", 11L, "direct", true)),
			"relations", List.of(CONTAINS, Map.of("kind", "FOLLOWS", "sourceId", 21L, "targetId", 40L,
				"judgement", judgement(504, 21, 40, "jev-r9", "READ", null))),
			"asked", List.of(asked(20, "LINKED", 3, 501L, judgement(501, 20, 21, "jev-r1", "READ", null)),
				asked(22, "LOW_PROBABILITY", 3, 502L, null),
				asked(31, "CYCLE", 5, 503L, judgement(503, 31, 21, "jev-r3", "OTHER_EVALUATOR", null)),
				asked(32, "UNMERGED", 3, 505L, judgement(505, 21, 32, "jev-r1", "READ", 0.6)))),
		22L, Map.of("id", 22L, "events", List.of(Map.of("id", 14L, "direct", true)), "relations", List.of(),
			"asked", List.of())));

	static final Map<String, Object> LINKING = Map.of("windowSeconds", 259200L, "lower", 0.6, "upper", 0.62,
		"probability", 0.5);
	static final Map<String, Object> RELATION = Map.of("probability", 0.6, "oneMatter", 0.2, "minEvents", 3L,
		"candidateScore", 0.88, "windowSeconds", 1209600L, "mergeProbability", 0.6);

	/** 스토리라인 목록 · 상세 · 큰 스토리라인을 더한 가짜 운영자 API. */
	static final class StorylineAdmin extends FakeAdmin {

		List<List<Long>> listing = List.of(List.of(20L, 21L), List.of(22L, 23L));
		Map<String, Object> linking = LINKING;

		StorylineAdmin() {
			events.put(14L, new Object[] {"OPEN", List.of()});
			DETAILS.put(23L, DETAILS.get(20L));
		}

		@Override
		public FakeServer.Response serve(FakeServer.Request request) {
			String path = request.path();
			if (!path.startsWith("/api/admin/storylines") && !path.startsWith("/api/admin/big-storylines")) {
				return super.serve(request);
			}
			if (!("Bearer " + TOKEN).equals(request.authorization())) {
				return json(401, "application/json", "{\"title\": \"Unauthorized\"}");
			}
			if (path.equals("/api/admin/storylines")) {
				int index = request.query().containsKey("afterId") ? 1 : 0;
				Map<String, Object> page = new LinkedHashMap<>();
				page.put("storylines", listing.get(index).stream().map(id -> Map.of("id", id)).toList());
				page.put("next", index == 0 ? Map.of("lastArticleAt", "2026-11-05T00:00:00Z", "id", 21L) : null);
				page.put("linkingCriteria", linking);
				page.put("relationCriteria", RELATION);
				return FakeServer.Response.json(page);
			}
			if (path.equals("/api/admin/big-storylines")) {
				// 20 의 포함 나무 아래에서 21 도 크다 — 목록은 20 한 행이고 21 은 그 아래에 실린다
				Object big = request.query().get("from").equals("2026-11-04")
					? List.of(Map.of("id", 20L, "branches", List.of(Map.of("id", 21L, "branches", List.of()))),
						Map.of("id", 22L, "branches", List.of()))
					: List.of();
				return FakeServer.Response.json(Map.of("storylines", big));
			}
			return FakeServer.Response.json(DETAILS.get(Long.parseLong(path.substring(path.lastIndexOf('/') + 1))));
		}
	}

	@TempDir
	Path root;
	Path data;
	Path result;
	Path pairs;
	StorylineAdmin admin = new StorylineAdmin();
	FakeServer fake;

	@BeforeEach
	void start() throws Exception {
		fake = new FakeServer(admin::serve);
		data = Files.createDirectories(root.resolve("sample"));
		Path dump = Files.writeString(root.resolve("fixed.dump"), "fixed-dump-bytes\n");
		Path lineage = Files.writeString(root.resolve("lineage.dump"), "lineage-dump-bytes\n");
		StorylineSample.create(LocalDate.of(2026, 11, 4), LocalDate.of(2026, 11, 5), "Asia/Seoul", dump, lineage).write(data);
		result = root.resolve("instance.json");
		pairs = root.resolve("instance-pairs.json");
	}

	@AfterEach
	void stop() {
		fake.close();
	}

	record Run(int code, String out, String err) {
	}

	Run export(String token, String... extra) {
		List<String> args = new ArrayList<>(List.of("storyline", "export", "--data", data.toString(), "--result",
			result.toString(), "--pairs", pairs.toString(), "--method", "instance", "--embedding-model", "onnx e5-small",
			"--base-url", fake.url()));
		args.addAll(List.of(extra));
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ByteArrayOutputStream err = new ByteArrayOutputStream();
		int code = Main.run(args.toArray(String[]::new), token == null ? Map.of() : Map.of("YOZMNEWS_ADMIN_TOKEN", token),
			new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8),
			StorylineCommandsTest.CLOCK);
		return new Run(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
	}

	static BigDecimal decimal(String text) {
		return new BigDecimal(text);
	}

	static Map<String, Object> pair(long low, long high, long smaller, String outcome, Long judgementId, String reading,
		Long first, Long second, String sameMatter, boolean read) {
		Map<String, Object> probabilities = new LinkedHashMap<>();
		probabilities.put("none", read ? decimal("0.1") : null);
		probabilities.put("sameMatter", sameMatter == null ? null : decimal(sameMatter));
		probabilities.put("secondPartOfFirst", read ? decimal("0.7") : null);
		probabilities.put("firstPartOfSecond", read ? decimal("0.05") : null);
		probabilities.put("firstLedToSecond", read ? decimal("0.1") : null);
		probabilities.put("secondLedToFirst", read ? decimal("0.05") : null);
		Map<String, Object> row = new LinkedHashMap<>();
		row.put("low", low);
		row.put("high", high);
		row.put("smallerEvents", smaller);
		row.put("outcome", outcome);
		row.put("askedAt", "2026-11-06T00:00:00Z");
		row.put("judgementId", judgementId);
		row.put("reading", reading);
		row.put("first", first);
		row.put("second", second);
		row.put("probabilities", probabilities);
		row.put("firstOneMatter", read ? decimal("0.8") : null);
		row.put("secondOneMatter", read ? decimal("0.6") : null);
		return row;
	}

	@Test
	void keepsALinkingCriteriaWithoutAProbabilityAsNull() throws Exception {
		// 띠가 생기기 전의 기준처럼 확률 기준이 없는 잇기 기준도 응답 그대로 결과 파일에 남는다
		Map<String, Object> linking = new LinkedHashMap<>();
		linking.put("windowSeconds", 1209600L);
		linking.put("lower", 0.86);
		linking.put("upper", 0.86);
		linking.put("probability", null);
		admin.linking = linking;
		Run run = export(FakeAdmin.TOKEN);
		assertThat(run.err()).isEmpty();
		Map<String, Object> expected = new LinkedHashMap<>();
		expected.put("windowSeconds", 1209600L);
		expected.put("lower", decimal("0.86"));
		expected.put("upper", decimal("0.86"));
		expected.put("probability", null);
		assertThat(StorylineCommandsTest.<Object>at(Json.read(result), "meta", "linking", "linking")).isEqualTo(expected);
	}

	@Test
	void writesTheResultAndTheAskedPairsOfTheInstance() throws Exception {
		Run run = export(FakeAdmin.TOKEN);
		assertThat(run.err()).isEmpty();
		assertThat(run.code()).isZero();
		Map<String, Object> written = Json.object(Json.read(result));
		assertThat(written.get("format")).isEqualTo(1L);
		assertThat(written.get("meta")).isEqualTo(Map.of(
			"lineage", StorylineCommandsTest.LINEAGE_SHA256, "dump", StorylineCommandsTest.DUMP_SHA256,
			"method", "instance", "createdAt", "2026-11-07T03:00:00Z",
			"eventCriteria", Map.of("windowSeconds", 259200L, "upper", decimal("0.8"), "lower", decimal("0.55"),
				"store", decimal("0.4"), "probability", decimal("0.5")),
			"embeddingModel", "onnx e5-small",
			// 사건 판정 기록에서 내보낸 기사(101 · 104)의 버전 + 내보낸 관계 · 물은 쌍 원본의 버전 — 빼낸 21 → 40 의 jev-r9 는 들지 않는다
			"judgementModels", List.of("jev-a", "jev-b", "jev-r1", "jev-r3"),
			"linking", Map.of("linking", Map.of("windowSeconds", 259200L, "lower", decimal("0.6"), "upper", decimal("0.62"),
				"probability", decimal("0.5")),
				"relation", Map.of("probability", decimal("0.6"), "oneMatter", decimal("0.2"), "minEvents", 3L,
					"candidateScore", decimal("0.88"), "windowSeconds", 1209600L, "mergeProbability", decimal("0.6")))));
		assertThat(written.get("storylines")).isEqualTo(List.of(Map.of("id", "20", "articles", List.of(101L, 102L)),
			Map.of("id", "21", "articles", List.of(103L, 104L, 199L))));
		assertThat(written.get("relations")).isEqualTo(List.of(Map.of("source", "20", "target", "21", "kind", "CONTAINS")));
		assertThat(written.get("big")).isEqualTo(List.of(Map.of("storyline", "20", "day", "2026-11-04")));
		assertThat(Json.object(Json.read(pairs)).get("pairs")).isEqualTo(List.of(
			// 조각 답이 없던 문구 버전의 원본 — sameMatter 가 null
			pair(20, 21, 3, "LINKED", 501L, "READ", 20L, 21L, null, true),
			pair(20, 30, 4, "NOTHING_TO_ASK", null, null, null, null, null, false),
			pair(21, 22, 3, "LOW_PROBABILITY", 502L, null, null, null, null, false),
			pair(21, 31, 5, "CYCLE", 503L, "OTHER_EVALUATOR", 31L, 21L, null, false),
			// 조각 답이 있는 문구 버전의 원본
			pair(21, 32, 3, "UNMERGED", 505L, "READ", 21L, 32L, "0.6", true)));
		assertThat(run.out()).isEqualTo("결과 " + result + ": 흐름 2 · 관계 1 · 큰 표시 1(직접 기사가 없어 내지 않은 흐름 1)\n"
			+ "물은 쌍 " + pairs + ": 5쌍(확률 없는 쌍 3)\n");
		// 측정이 받는 결과 파일이다 — 같은 덤프 위의 결과
		assertThat(Result.read(result).runKind(StorylineSample.read(data))).isEqualTo(Result.RunKind.SAME_DUMP);
		// 직접 사건의 기사만 읽고(사건 11 은 21 의 직접 사건), 날마다 큰 스토리라인을 한 번씩
		assertThat(fake.requests().stream().map(FakeServer.Request::path).filter(path -> path.startsWith("/api/admin/events/")))
			.containsExactly("/api/admin/events/10", "/api/admin/events/11", "/api/admin/events/14");
		assertThat(fake.requests().stream().filter(request -> request.path().equals("/api/admin/big-storylines"))
			.map(request -> request.query().get("from"))).containsExactly("2026-11-04", "2026-11-05");
	}

	@Test
	void bigMarksTakeTheRowsOnlyUnlessTheBranchesAreAskedFor() throws Exception {
		// 기본은 행만 — 위 시험의 결과가 20 하나다. --big-branches 면 20 아래의 21 도 큰 표시에 든다
		Run run = export(FakeAdmin.TOKEN, "--big-branches");
		assertThat(run.err()).isEmpty();
		assertThat(Json.object(Json.read(result)).get("big")).isEqualTo(List.of(Map.of("storyline", "20", "day", "2026-11-04"),
			Map.of("storyline", "21", "day", "2026-11-04")));
		assertThat(run.out()).contains("큰 표시 2");
	}

	@Test
	void doesNotOverwriteAndNeedsTheToken() throws Exception {
		Files.writeString(pairs, "old\n");
		Run existing = export(FakeAdmin.TOKEN);
		assertThat(existing.code()).isEqualTo(2);
		assertThat(existing.err()).contains("instance-pairs.json 가 이미 있다 — 덮지 않는다");
		assertThat(result).doesNotExist();
		assertThat(fake.requests()).isEmpty();
		Files.delete(pairs);
		Run noToken = export(null);
		assertThat(noToken.code()).isEqualTo(2);
		assertThat(noToken.err()).contains("YOZMNEWS_ADMIN_TOKEN");
		assertThat(result).doesNotExist();
	}

	@Test
	void aStorylineListedTwiceStopsTheExport() {
		admin.listing = List.of(List.of(20L, 21L), List.of(21L));
		Run run = export(FakeAdmin.TOKEN);
		assertThat(run.code()).isEqualTo(3);
		assertThat(run.err()).contains("흐름 21 가 목록에 두 번 나왔다");
		assertThat(result).doesNotExist();
		assertThat(pairs).doesNotExist();
	}
}
