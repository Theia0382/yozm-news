package net.yozmnews.reader.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.yozmnews.LlmKeyRows;
import net.yozmnews.TestcontainersConfiguration;
import net.yozmnews.account.SignedInUsers;
import net.yozmnews.account.application.PasswordHashing;
import net.yozmnews.account.domain.account.AccountRepository;
import net.yozmnews.account.domain.credential.PasswordCredentialRepository;
import net.yozmnews.digest.DigestRounds;
import net.yozmnews.reader.ReaderRows;
import net.yozmnews.reader.UserStorylineSummaryRows;
import net.yozmnews.user.UserTables;
import org.jobrunr.scheduling.JobScheduler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 독자 화면의 공용 스토리라인 — 타임라인(사건 순서 · 직접 소속 · 대표 기사 · 관계 넷과 볼 수 있는가 · 받은 날짜 · 합쳐진 ID · 그
 * 스토리라인이 든 정리), 카드 여럿과 볼 수 있는 범위, 요청의 400 · 404. 세션 사용자는 S 의 나무를 추적 대상으로 가진 정리된 흐름 하나를
 * 가진다 — 그 밖의 스토리라인은 타임라인이 404 이고, 카드는 추적 목록 · 이력에 있을 때만 열린다. 응답 객체마다 키 집합을 STRICT 로 본다 — 판정 근거 · 보도 강도 · 요약문이 새지 않는다.
 * <p>
 * 실제 PostgreSQL 위에서 행을 SQL 로 넣는다. 시각은 지금에서 거슬러 정한다(상태가 진행으로 정해지게). 기사의 출처 이름은 이름 있는 피드가 없어 비어
 * 있다 — 엮는 규칙은 {@code article} 의 시험이 본다.
 * <p>
 * 지키는 규칙: reader-R3 ~ reader-R7 · reader-R69 ~ reader-R71
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class StorylineScreenControllerTests {

	@Autowired
	JobScheduler digestJobs;

	@Autowired
	MockMvc mockMvc;

	@Autowired
	AccountRepository accounts;

	@Autowired
	PasswordCredentialRepository credentials;

	@Autowired
	PasswordHashing hashing;

	@Autowired
	JdbcClient jdbc;

	private ReaderRows rows;

	private SignedInUsers.SignedInUser reader;

	/** 기준 시각 — 지금을 시 단위로 자르고 30시간 거슬러 간다 */
	private Instant t0;

	private long s;

	private long c;

	private long p;

	private long f;

	private long m;

	private long e1;

	private long e2;

	private long e3;

	private long a1;

	private long a2;

	private long flow;

	@BeforeEach
	void stopDigestRounds() {
		DigestRounds.stop(this.digestJobs);
	}

	@BeforeEach
	void startFromTheFixture() throws Exception {
		this.rows = new ReaderRows(this.jdbc);
		clear();
		this.reader = new SignedInUsers(this.mockMvc, this.accounts, this.credentials, this.hashing)
			.signIn("reader@example.com");
		LlmKeyRows.give(this.jdbc, this.reader.id().value());
		this.t0 = Instant.now().truncatedTo(ChronoUnit.HOURS).minus(Duration.ofHours(30));
		// S — 사건 e1(기사 둘) · e2(기사 하나), 세 기사 모두 중요도 5 · 같은 소스 → 하루 기간의 보도 강도 15 로 큰 스토리라인
		this.e1 = this.rows.event(2, at(1), at(2));
		this.a1 = this.rows.article("국회 본회의 통과", 5);
		this.a2 = this.rows.article("본회의 표결 뒤 반응", 5);
		this.rows.assign(this.a1, this.e1, at(1));
		this.rows.assign(this.a2, this.e1, at(2));
		this.e2 = this.rows.event(1, at(3), at(3));
		long a3 = this.rows.article("법안 공포", 5);
		this.rows.assign(a3, this.e2, at(3));
		this.s = this.rows.storyline(at(1), at(3), this.e1);
		this.rows.member(this.s, this.e1);
		this.rows.member(this.s, this.e2);
		// C — S 의 하위(포함). 사건 e3 은 S 의 타임라인에 물려받은 사건으로 나온다
		this.e3 = this.rows.event(1, at(5), at(5));
		long a4 = this.rows.article("시행령 입법 예고");
		this.rows.assign(a4, this.e3, at(5));
		this.c = this.rows.storyline(at(5), at(5), this.e3);
		this.rows.member(this.c, this.e3);
		this.rows.relate("CONTAINS", this.s, this.c);
		// P — S 를 낳은 앞 스토리라인(기간 밖), F — S 가 낳은 이어진 스토리라인
		long e4 = this.rows.event(1, at(-14), at(-14));
		long a5 = this.rows.article("법안 발의");
		this.rows.assign(a5, e4, at(-14));
		this.p = this.rows.storyline(at(-14), at(-14), e4);
		this.rows.member(this.p, e4);
		this.rows.relate("FOLLOWS", this.p, this.s);
		long e5 = this.rows.event(1, at(7), at(7));
		long a6 = this.rows.article("헌법 소원 제기");
		this.rows.assign(a6, e5, at(7));
		this.f = this.rows.storyline(at(7), at(7), e5);
		this.rows.member(this.f, e5);
		this.rows.relate("FOLLOWS", this.s, this.f);
		// M — S 에 합쳐진 스토리라인
		this.m = this.rows.storyline(at(1), at(1), this.e1);
		this.rows.merge(this.m, this.s);
		// 받은 소식 — 11-04 다이제스트가 a1 을, 11-05 다이제스트가 a2 를 인용했다 → e1 은 이른 11-04
		this.rows.cite(this.rows.digest(this.reader.id().value(), "2026-11-04"), this.a1);
		this.rows.cite(this.rows.digest(this.reader.id().value(), "2026-11-05"), this.a2);
		// 정리된 흐름 — 추적 대상 S(꼭대기), S 의 글 "갈래"
		UserStorylineSummaryRows summaries = new UserStorylineSummaryRows(this.jdbc);
		this.flow = summaries.userStoryline(this.reader.id().value(), this.s);
		summaries.summarize(this.flow, "흐름", this.t0);
		summaries.top(this.flow, this.s, "갈래");
	}

	@AfterEach
	void endWithoutTheFixture() {
		clear();
	}

	@Test
	void theTimelineCarriesTheEventsTheRelationsAndTheReceivedDates() throws Exception {
		JsonNode timeline = json("/api/storylines/" + this.s);

		assertKeys(timeline, "storyline", "parent", "children", "preceding", "following", "events", "summaries");
		JSONAssert.assertEquals("""
				{"id":%d,
				 "title":{"title":"국회 본회의 통과","sources":[],"publishedAt":"2026-11-05T00:00:00Z","url":"%s"},
				 "state":"ACTIVE","eventCount":3,"articleCount":4,"firstArticleAt":"%s","lastArticleAt":"%s",
				 "parentId":null}
				""".formatted(this.s, url(this.a1), at(1), at(5)), timeline.path("storyline").toString(),
				JSONCompareMode.STRICT);
		JSONAssert.assertEquals("""
				{"parent":null,
				 "children":[{"id":%d,"title":"시행령 입법 예고","state":"ACTIVE","viewable":true}],
				 "preceding":[{"id":%d,"title":"법안 발의","state":"ACTIVE","viewable":false}],
				 "following":[{"id":%d,"title":"헌법 소원 제기","state":"ACTIVE","viewable":false}]}
				""".formatted(this.c, this.p, this.f), timeline.toString(), JSONCompareMode.LENIENT);
		// 관계 상대의 키는 넷뿐이다 — 하위는 같은 나무라 볼 수 있고, 정리된 흐름 밖의 앞 · 이어진 스토리라인은 볼 수 없다
		assertKeys(timeline.path("children").get(0), "id", "title", "state", "viewable");
		// 그 스토리라인이 든 정리 — 흐름 전체의 제목과 그 꼭대기의 제목 · 흐름 요약(최근 전개는 싣지 않는다)
		JSONAssert.assertEquals("""
				[{"userStorylineId":%d,"title":"흐름 제목","topTitle":"갈래 제목","topSummary":"갈래 요약"}]
				""".formatted(this.flow), timeline.path("summaries").toString(), JSONCompareMode.STRICT);
		// 사건 — 첫 기사 시각 순, e3 은 하위에서 물려받았다. 받은 날짜는 e1 만(두 다이제스트 가운데 이른 11-04)
		JsonNode events = timeline.path("events");
		assertThat(events.size()).isEqualTo(3);
		JSONAssert.assertEquals("""
				{"eventId":%d,"direct":true,"articleCount":2,"firstArticleAt":"%s","lastArticleAt":"%s",
				 "representative":{"title":"국회 본회의 통과","sources":[],"publishedAt":"2026-11-05T00:00:00Z","url":"%s"},
				 "receivedOn":"2026-11-04"}
				""".formatted(this.e1, at(1), at(2), url(this.a1)), events.get(0).toString(), JSONCompareMode.STRICT);
		JSONAssert.assertEquals("""
				{"eventId":%d,"direct":true,"receivedOn":null}
				""".formatted(this.e2), events.get(1).toString(), JSONCompareMode.LENIENT);
		JSONAssert.assertEquals("""
				{"eventId":%d,"direct":false,"receivedOn":null}
				""".formatted(this.e3), events.get(2).toString(), JSONCompareMode.LENIENT);
		// 하위의 상위는 S
		JSONAssert.assertEquals("""
				{"parent":{"id":%d,"title":"국회 본회의 통과","state":"ACTIVE","viewable":true},"children":[],"preceding":[],
				 "following":[],"summaries":[{"userStorylineId":%d,"topTitle":"갈래 제목"}]}
				""".formatted(this.s, this.flow), json("/api/storylines/" + this.c).toString(), JSONCompareMode.LENIENT);
		assertKeys(json("/api/storylines/" + this.c).path("parent"), "id", "title", "state", "viewable");
	}

	@Test
	void aMergedIdLeadsToItsSurvivorAndAnUnknownIdIsNotFound() throws Exception {
		assertThat(json("/api/storylines/" + this.m).path("storyline").path("id").asLong()).isEqualTo(this.s);
		this.mockMvc.perform(get("/api/storylines/999999999").with(this.reader)).andExpect(status().isNotFound());
		this.mockMvc.perform(get("/api/storylines/0").with(this.reader)).andExpect(status().isNotFound());
	}

	@Test
	void cardsFollowTheRequestedOrderOnceEachAndLeaveOutUnknownIds() throws Exception {
		JsonNode cards = json("/api/storyline-cards?ids=" + this.c + "," + this.m + "," + this.c + ",999999999");

		assertKeys(cards, "cards");
		assertThat(cards.path("cards").size()).isEqualTo(2);
		JSONAssert.assertEquals("""
				{"requestedId":%d,"storyline":{"id":%d,"title":{"title":"시행령 입법 예고"}},"viewable":true}
				""".formatted(this.c, this.c), cards.path("cards").get(0).toString(), JSONCompareMode.LENIENT);
		// 합쳐진 ID 는 받은 ID 와 남는 스토리라인의 카드
		JSONAssert.assertEquals("""
				{"requestedId":%d,"storyline":{"id":%d},"viewable":true}
				""".formatted(this.m, this.s), cards.path("cards").get(1).toString(), JSONCompareMode.LENIENT);
		assertKeys(cards.path("cards").get(0), "requestedId", "storyline", "viewable");
	}

	@Test
	void storylinesOutsideTheSummarizedFlowsHaveNoTimelineAndCardsOnlyFromTrackingOrHistory() throws Exception {
		long user = this.reader.id().value();
		// P — 정리 없는 추적 흐름의 헤드, F — 직접 한 구독 이력에만 있다(지금은 추적하지 않는다)
		UserStorylineSummaryRows summaries = new UserStorylineSummaryRows(this.jdbc);
		long tracked = summaries.userStoryline(user, this.p);
		this.jdbc.sql("update user_storylines set head = :head where id = :id")
			.param("head", this.p)
			.param("id", tracked)
			.update();
		summaries.track(user, tracked);
		this.jdbc.sql("""
				insert into user_storyline_subscription_events (user_id, storyline_id, action, cause, occurred_at)
				values (:user, :storyline, 'ADD', 'USER', now())
				""").param("user", user).param("storyline", this.f).update();
		long unrelated = this.rows.storyline(at(9), at(9), this.e2);

		// 타임라인은 셋 다 없는 스토리라인과 같은 404 다
		for (long id : new long[] { this.p, this.f, unrelated }) {
			this.mockMvc.perform(get("/api/storylines/" + id).with(this.reader)).andExpect(status().isNotFound());
		}
		// 볼 수 없는 스토리라인의 404 본문은 없는 스토리라인의 것과 ID 만 다르다 — 응답으로 있음 · 없음을 가르지 못한다
		assertThat(notFoundBody(this.p).replace(String.valueOf(this.p), "{id}"))
			.isEqualTo(notFoundBody(999_999_999L).replace("999999999", "{id}"));
		// 카드는 추적 헤드 · 이력은 있되 타임라인을 볼 수 없음으로, 무관한 스토리라인은 빠진다
		JsonNode cards = json("/api/storyline-cards?ids=" + this.p + "," + this.f + "," + unrelated + "," + this.s);
		assertThat(cards.path("cards").size()).isEqualTo(3);
		JSONAssert.assertEquals("""
				{"cards":[{"requestedId":%d,"viewable":false},{"requestedId":%d,"viewable":false},
				          {"requestedId":%d,"viewable":true}]}
				""".formatted(this.p, this.f, this.s), cards.toString(), JSONCompareMode.LENIENT);
	}

	@Test
	void aTopBeforeAForkCarriesEverySummarizedFlowAndATopWithoutTextHasNullText() throws Exception {
		// 둘째 흐름도 S 를 추적 대상으로 가진다(갈라지기 전 꼭대기) — 그 흐름에는 S 의 글이 없다
		UserStorylineSummaryRows summaries = new UserStorylineSummaryRows(this.jdbc);
		long second = summaries.userStoryline(this.reader.id().value(), this.s);
		summaries.summarize(second, "둘째 흐름", this.t0);

		// 사용자 스토리라인 ID 순, 글 없는 꼭대기는 두 칸이 null
		JSONAssert.assertEquals("""
				[{"userStorylineId":%d,"title":"흐름 제목","topTitle":"갈래 제목","topSummary":"갈래 요약"},
				 {"userStorylineId":%d,"title":"둘째 흐름 제목","topTitle":null,"topSummary":null}]
				""".formatted(this.flow, second), json("/api/storylines/" + this.s).path("summaries").toString(),
				JSONCompareMode.STRICT);
	}

	@Test
	void cardsRejectNoIdsTooManyIdsAndIdsBelowOne() throws Exception {
		List<String> many = new ArrayList<>();
		for (int i = 0; i < 101; i++) {
			many.add(String.valueOf(this.s));
		}
		this.mockMvc.perform(get("/api/storyline-cards?ids=" + String.join(",", many)).with(this.reader))
			.andExpect(status().isBadRequest());
		this.mockMvc.perform(get("/api/storyline-cards?ids=").with(this.reader)).andExpect(status().isBadRequest());
		this.mockMvc.perform(get("/api/storyline-cards?ids=" + this.s + ",0").with(this.reader))
			.andExpect(status().isBadRequest());
	}

	@Test
	void noResponseCarriesJudgementGroundsCoverageIntensityOrSummaries() throws Exception {
		List<String> keys = new ArrayList<>();
		collectKeys(json("/api/storylines/" + this.s), keys);
		collectKeys(json("/api/storyline-cards?ids=" + this.s), keys);

		// 빈 응답이 통과하지 않게 모은 키 수의 하한을 먼저 본다
		assertThat(keys).hasSizeGreaterThan(50);
		assertThat(keys).doesNotContain("score", "probability", "cosine", "intensity", "summary", "importance",
				"importanceSum", "judgement", "criteria");
	}

	private void clear() {
		this.rows.clear();
		UserTables.deleteAll(this.jdbc);
		this.jdbc.sql("delete from login_failures").update();
		this.jdbc.sql("delete from llm_credentials").update();
	}

	private String at(int hours) {
		return this.t0.plus(Duration.ofHours(hours)).toString();
	}

	private String url(long article) {
		return this.jdbc.sql("select canonical_url from articles where id = :id")
			.param("id", article)
			.query(String.class)
			.single();
	}

	private JsonNode json(String path) throws Exception {
		String body = this.mockMvc.perform(get(path).with(this.reader))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return JsonMapper.builder().build().readTree(body);
	}

	/** 타임라인의 404 문제 응답 본문 — 비지 않음을 먼저 본다 */
	private String notFoundBody(long id) throws Exception {
		String body = this.mockMvc.perform(get("/api/storylines/" + id).with(this.reader))
			.andExpect(status().isNotFound())
			.andReturn()
			.getResponse()
			.getContentAsString();
		assertThat(body).contains(String.valueOf(id));
		return body;
	}

	private static void assertKeys(JsonNode node, String... keys) {
		assertThat(node.properties().stream().map(Map.Entry::getKey).toList()).containsExactlyInAnyOrder(keys);
	}

	private static void collectKeys(JsonNode node, List<String> keys) {
		if (node.isObject()) {
			node.properties().forEach(entry -> {
				keys.add(entry.getKey());
				collectKeys(entry.getValue(), keys);
			});
		}
		else if (node.isArray()) {
			node.forEach(child -> collectKeys(child, keys));
		}
	}

}
