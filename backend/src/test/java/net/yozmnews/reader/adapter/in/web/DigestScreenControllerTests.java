package net.yozmnews.reader.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;

import com.jayway.jsonpath.JsonPath;
import net.yozmnews.LlmKeyRows;
import net.yozmnews.TestClocks;
import net.yozmnews.TestcontainersConfiguration;
import net.yozmnews.account.SignedInUsers;
import net.yozmnews.account.application.PasswordHashing;
import net.yozmnews.account.domain.account.AccountRepository;
import net.yozmnews.account.domain.credential.PasswordCredentialRepository;
import net.yozmnews.digest.DigestRounds;
import net.yozmnews.platform.AppClock;
import net.yozmnews.reader.DigestScreenRows;
import net.yozmnews.reader.ReaderRows;
import net.yozmnews.reader.UserStorylineSummaryRows;
import net.yozmnews.user.UserStorylineFixtures;
import net.yozmnews.user.UserTables;
import org.jobrunr.scheduling.JobScheduler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 독자 화면의 다이제스트 — 홈의 날짜 보기와 수동 생성 상태, 인용 기사의 정보는 {@code article} 의 값(지운 기사의 인용은 빠짐), 가장 최근 시도의
 * 실패 코드 · 갈래(실패 메시지는 내지 않음), 날짜의 사용량, 날짜 목록의 쪽, 수동 생성 결과 넷, 요청의 400 · 404.
 * <p>
 * 실제 PostgreSQL 위에서 행을 SQL 로 넣는다. 기사의 출처 이름은 이름 있는 피드가 없어 비어 있다 — 엮는 규칙은 {@code article} 의 시험이 본다.
 * 설정 행이 없는 사용자라 시간대는 계정을 만들 때의 값(Asia/Seoul)이다. 생성 작업은 돌지 않는다(작업 서버 끔). 앱 시계는 고정 시계({@code NOW})라
 * 오늘(KST)은 2026-11-19 이고, 행의 시각은 리터럴이다.
 * <p>
 * 지키는 규칙: reader-R7 · reader-R9 ~ reader-R11
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "jobrunr.background-job-server.enabled=false")
class DigestScreenControllerTests {

	/** 시험의 지금 — KST 2026-11-19 12:00. 오늘(KST)은 2026-11-18T15:00:00Z 부터 2026-11-19T15:00:00Z 앞까지다 */
	private static final Instant NOW = Instant.parse("2026-11-19T03:00:00Z");

	@TestBean
	AppClock clock;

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

	private DigestScreenRows rows;

	private ReaderRows readerRows;

	private SignedInUsers.SignedInUser reader;

	@BeforeEach
	void signIn() throws Exception {
		DigestRounds.stop(this.digestJobs);
		this.rows = new DigestScreenRows(this.jdbc);
		this.readerRows = new ReaderRows(this.jdbc);
		clear();
		this.reader = new SignedInUsers(this.mockMvc, this.accounts, this.credentials, this.hashing)
			.signIn("digest-screen@example.com");
		LlmKeyRows.give(this.jdbc, this.reader.id().value());
	}

	@AfterEach
	void clear() {
		this.rows.clear();
		this.readerRows.clear();
		this.jdbc.sql("delete from storylines").update();
		UserTables.deleteAll(this.jdbc);
		this.jdbc.sql("delete from login_failures").update();
		this.jdbc.sql("delete from llm_credentials").update();
	}

	static AppClock clock() {
		return TestClocks.fixed(NOW);
	}

	@Test
	void theHomeCarriesTheLatestDateWithArticleInformationFromArticles() throws Exception {
		long user = this.reader.id().value();
		long kept = this.readerRows.article("남은 기사 제목");
		long removed = 999_999_999L;
		long ready = this.rows.digest(user, "2026-11-05", "READY", 100, 20, null);
		this.rows.section(ready, "OVERVIEW", 0, null, "오늘의 흐름");
		long story = this.rows.section(ready, "TOP_STORY", 1, "주요 뉴스 제목", "주요 뉴스 요약");
		this.rows.cite(story, 0, removed);
		this.rows.cite(story, 1, kept);
		// 항목의 이유는 섹션 사건의 이유에서 — 큰 슬롯 사건이 있으면 큰 화제
		this.rows.sectionEvent(story, 0, 70, "SUBSCRIBED");
		this.rows.sectionEvent(story, 1, 71, "MAJOR_STORYLINE");
		long more = this.rows.section(ready, "HEADLINE", 2, "헤드라인 제목", "한 줄 코멘트");
		this.rows.cite(more, 0, kept);
		this.rows.sectionEvent(more, 0, 80, "INTEREST");
		// 주요 뉴스 항목을 묶은 스토리라인 — 헤드라인은 혼자 한 항목이다
		long storyline = UserStorylineFixtures.storyline(this.jdbc, Instant.parse("2026-11-05T00:00:00Z"));
		this.jdbc.sql("update digest_sections set storyline_id = :storyline where id = :id")
			.param("storyline", storyline)
			.param("id", story)
			.update();
		long failed = this.rows.digest(user, "2026-11-05", "FAILED", 50, 0, "NO_CITATION");
		this.rows.digest(user, "2026-11-04", "EMPTY", null, null, null);
		String url = this.jdbc.sql("select canonical_url from articles where id = :id")
			.param("id", kept)
			.query(String.class)
			.single();

		String body = this.mockMvc.perform(get("/api/digests/latest").with(this.reader))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.day.date").value("2026-11-05"))
			.andExpect(jsonPath("$.day.previousDate").value("2026-11-04"))
			.andExpect(jsonPath("$.day.nextDate").isEmpty())
			.andExpect(jsonPath("$.day.shown.digestId").value(ready))
			.andExpect(jsonPath("$.day.shown.periodStart").value("2026-11-04T15:00:00Z"))
			.andExpect(jsonPath("$.day.shown.periodEnd").value("2026-11-05T15:00:00Z"))
			.andExpect(jsonPath("$.day.shown.provider").value("openai"))
			.andExpect(jsonPath("$.day.shown.model").value("m"))
			.andExpect(jsonPath("$.day.shown.candidateCount").value(30))
			.andExpect(jsonPath("$.day.shown.inputTokens").value(100))
			.andExpect(jsonPath("$.day.shown.outputTokens").value(20))
			.andExpect(jsonPath("$.day.shown.sections.length()").value(3))
			.andExpect(jsonPath("$.day.shown.sections[0].kind").value("OVERVIEW"))
			.andExpect(jsonPath("$.day.shown.sections[0].body").value("오늘의 흐름"))
			.andExpect(jsonPath("$.day.shown.sections[0].reason").isEmpty())
			.andExpect(jsonPath("$.day.shown.sections[0].citations").isEmpty())
			.andExpect(jsonPath("$.day.shown.sections[0].eventIds").isEmpty())
			.andExpect(jsonPath("$.day.shown.sections[0].storylineId").isEmpty())
			.andExpect(jsonPath("$.day.shown.sections[1].kind").value("TOP_STORY"))
			.andExpect(jsonPath("$.day.shown.sections[1].title").value("주요 뉴스 제목"))
			.andExpect(jsonPath("$.day.shown.sections[1].body").value("주요 뉴스 요약"))
			.andExpect(jsonPath("$.day.shown.sections[1].reason").value("MAJOR_STORYLINE"))
			// 항목의 사건 — 위치 순, 첫 사건이 항목 키(반응을 누르는 손잡이)
			.andExpect(jsonPath("$.day.shown.sections[1].eventIds").value(contains(70, 71)))
			// 항목을 묶은 스토리라인 — 흐름 추적의 대상
			.andExpect(jsonPath("$.day.shown.sections[1].storylineId").value(storyline))
			// 그 스토리라인의 정리된 사용자 스토리라인이 없으면 제목 · 링크가 없다
			.andExpect(jsonPath("$.day.shown.sections[1].userStorylines").isEmpty())
			// 지운 기사의 인용은 빠진다
			.andExpect(jsonPath("$.day.shown.sections[1].citations.length()").value(1))
			.andExpect(jsonPath("$.day.shown.sections[1].citations[0].articleId").value(kept))
			.andExpect(jsonPath("$.day.shown.sections[1].citations[0].reason").doesNotExist())
			.andExpect(jsonPath("$.day.shown.sections[1].citations[0].article.title").value("남은 기사 제목"))
			.andExpect(jsonPath("$.day.shown.sections[1].citations[0].article.url").value(url))
			.andExpect(jsonPath("$.day.shown.sections[1].citations[0].article.publishedAt")
				.value("2026-11-05T00:00:00Z"))
			.andExpect(jsonPath("$.day.shown.sections[1].citations[0].article.sources").isEmpty())
			.andExpect(jsonPath("$.day.shown.sections[2].kind").value("HEADLINE"))
			.andExpect(jsonPath("$.day.shown.sections[2].title").value("헤드라인 제목"))
			.andExpect(jsonPath("$.day.shown.sections[2].body").value("한 줄 코멘트"))
			.andExpect(jsonPath("$.day.shown.sections[2].reason").value("INTEREST"))
			.andExpect(jsonPath("$.day.shown.sections[2].eventIds").value(contains(80)))
			.andExpect(jsonPath("$.day.shown.sections[2].storylineId").isEmpty())
			.andExpect(jsonPath("$.day.shown.sections[2].citations[0].articleId").value(kept))
			.andExpect(jsonPath("$.day.shown.sections[2].citations[0].note").doesNotExist())
			.andExpect(jsonPath("$.day.latest.digestId").value(failed))
			.andExpect(jsonPath("$.day.latest.status").value("FAILED"))
			.andExpect(jsonPath("$.day.latest.failure").value("NO_CITATION"))
			.andExpect(jsonPath("$.day.latest.cause").value("OUTPUT"))
			.andExpect(jsonPath("$.day.usage.attempts").value(2))
			.andExpect(jsonPath("$.day.usage.inputTokens").value(150))
			.andExpect(jsonPath("$.day.usage.outputTokens").value(20))
			.andExpect(jsonPath("$.status.usableModel").value(true))
			.andExpect(jsonPath("$.status.inProgress").value(false))
			.andExpect(jsonPath("$.status.remainingToday").value(3))
			.andReturn()
			.getResponse()
			.getContentAsString();

		// 실패 메시지 · 요약문은 내지 않는다
		assertThat(body).doesNotContain("운영 로그용 실패 메시지").doesNotContain("errorMessage").doesNotContain("요약문 원문");
	}

	@Test
	void anItemOfAStorylineBeforeAForkCarriesEverySummarizedUserStorylineHoldingIt() throws Exception {
		long user = this.reader.id().value();
		Instant at = Instant.parse("2026-11-05T00:00:00Z");
		// 갈라지기 전 스토리라인 shared 가 두 갈래(사용자 스토리라인)의 추적 대상에 함께 든다
		long shared = UserStorylineFixtures.storyline(this.jdbc, at);
		long left = UserStorylineFixtures.storyline(this.jdbc, at);
		long right = UserStorylineFixtures.storyline(this.jdbc, at);
		long ready = this.rows.digest(user, "2026-11-05", "READY", 100, 20, null);
		long item = this.rows.section(ready, "TOP_STORY", 0, "갈라지기 전 흐름의 항목", "요약");
		this.rows.sectionEvent(item, 0, 70, "SUBSCRIBED");
		this.jdbc.sql("update digest_sections set storyline_id = :storyline where id = :id")
			.param("storyline", shared)
			.param("id", item)
			.update();
		UserStorylineSummaryRows summaries = new UserStorylineSummaryRows(this.jdbc);
		long first = summaries.userStoryline(user, shared, left);
		summaries.summarize(first, "왼쪽 갈래", at);
		long second = summaries.userStoryline(user, shared, right);
		summaries.summarize(second, "오른쪽 갈래", at);

		this.mockMvc.perform(get("/api/digests/2026-11-05").with(this.reader))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.shown.sections[0].storylineId").value(shared))
			// 두 갈래 모두 — 사용자 스토리라인 ID 순
			.andExpect(jsonPath("$.shown.sections[0].userStorylines.length()").value(2))
			.andExpect(jsonPath("$.shown.sections[0].userStorylines[0].id").value(first))
			.andExpect(jsonPath("$.shown.sections[0].userStorylines[0].title").value("왼쪽 갈래 제목"))
			.andExpect(jsonPath("$.shown.sections[0].userStorylines[1].id").value(second))
			.andExpect(jsonPath("$.shown.sections[0].userStorylines[1].title").value("오른쪽 갈래 제목"));
	}

	@Test
	void anItemOfASummarizedStorylineCarriesTheTitleAndIdOfThatUserStoryline() throws Exception {
		long user = this.reader.id().value();
		Instant at = Instant.parse("2026-11-05T00:00:00Z");
		long summarized = UserStorylineFixtures.storyline(this.jdbc, at);
		long unsummarized = UserStorylineFixtures.storyline(this.jdbc, at);
		long ready = this.rows.digest(user, "2026-11-05", "READY", 100, 20, null);
		this.rows.section(ready, "OVERVIEW", 0, null, "오늘의 흐름");
		long[] items = { this.rows.section(ready, "TOP_STORY", 1, "정리된 흐름의 항목", "요약"),
				this.rows.section(ready, "HEADLINE", 2, "정리 없는 흐름의 항목", null),
				this.rows.section(ready, "HEADLINE", 3, "흐름 없는 항목", null) };
		for (int i = 0; i < items.length; i++) {
			this.rows.sectionEvent(items[i], 0, 70 + i, "SUBSCRIBED");
		}
		this.jdbc.sql("update digest_sections set storyline_id = :storyline where id = :id")
			.param("storyline", summarized)
			.param("id", items[0])
			.update();
		this.jdbc.sql("update digest_sections set storyline_id = :storyline where id = :id")
			.param("storyline", unsummarized)
			.param("id", items[1])
			.update();
		UserStorylineSummaryRows summaries = new UserStorylineSummaryRows(this.jdbc);
		long userStoryline = summaries.userStoryline(user, summarized);
		summaries.summarize(userStoryline, "정리된 흐름", at);
		summaries.userStoryline(user, unsummarized);

		for (String path : new String[] { "/api/digests/latest", "/api/digests/2026-11-05" }) {
			String day = path.endsWith("latest") ? "$.day" : "$";
			this.mockMvc.perform(get(path).with(this.reader))
				.andExpect(status().isOk())
				.andExpect(jsonPath(day + ".shown.sections[0].userStorylines").isEmpty())
				.andExpect(jsonPath(day + ".shown.sections[1].storylineId").value(summarized))
				.andExpect(jsonPath(day + ".shown.sections[1].userStorylines.length()").value(1))
				.andExpect(jsonPath(day + ".shown.sections[1].userStorylines[0].id").value(userStoryline))
				.andExpect(jsonPath(day + ".shown.sections[1].userStorylines[0].title").value("정리된 흐름 제목"))
				// 정리가 없는 사용자 스토리라인의 스토리라인은 버튼의 대상만 있고 제목 · 링크가 없다
				.andExpect(jsonPath(day + ".shown.sections[2].storylineId").value(unsummarized))
				.andExpect(jsonPath(day + ".shown.sections[2].userStorylines").isEmpty())
				.andExpect(jsonPath(day + ".shown.sections[3].storylineId").isEmpty())
				.andExpect(jsonPath(day + ".shown.sections[3].userStorylines").isEmpty());
		}
	}

	/**
	 * 정리된 사용자 스토리라인이 저장한 꼭대기가 그 뒤 새 상위 아래로 들어도(저장 행을 맞추기 전) 항목은 그 흐름의 제목을 단다 — 견주기는 저장한
	 * 꼭대기를 지금 꼭대기로 푼 값으로 한다(user-R143). 맞추기를 거치지 않게 저장 행을 직접 넣고 처리기만 부른다.
	 */
	@Test
	void anItemCarriesTheSummarizedFlowWhoseStoredTopMovedUnderTheItemsTop() throws Exception {
		long user = this.reader.id().value();
		Instant at = Instant.parse("2026-11-05T00:00:00Z");
		long stored = UserStorylineFixtures.storyline(this.jdbc, at);
		long parent = UserStorylineFixtures.storyline(this.jdbc, at);
		long other = UserStorylineFixtures.storyline(this.jdbc, at);
		long ready = this.rows.digest(user, "2026-11-05", "READY", 100, 20, null);
		this.rows.section(ready, "OVERVIEW", 0, null, "오늘의 흐름");
		long[] items = { this.rows.section(ready, "TOP_STORY", 1, "새 상위의 항목", "요약"),
				this.rows.section(ready, "HEADLINE", 2, "다른 흐름의 항목", null) };
		for (int i = 0; i < items.length; i++) {
			this.rows.sectionEvent(items[i], 0, 80 + i, "SUBSCRIBED");
		}
		this.jdbc.sql("update digest_sections set storyline_id = :storyline where id = :id")
			.param("storyline", parent)
			.param("id", items[0])
			.update();
		this.jdbc.sql("update digest_sections set storyline_id = :storyline where id = :id")
			.param("storyline", other)
			.param("id", items[1])
			.update();
		UserStorylineSummaryRows summaries = new UserStorylineSummaryRows(this.jdbc);
		long userStoryline = summaries.userStoryline(user, stored);
		summaries.summarize(userStoryline, "옮겨 간 흐름", at);
		// 정리 뒤에 저장한 꼭대기 stored 가 parent 아래로 들었다 — 저장 행은 stored 그대로다
		UserStorylineFixtures.contains(this.jdbc, parent, stored);

		this.mockMvc.perform(get("/api/digests/2026-11-05").with(this.reader))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.shown.sections[1].storylineId").value(parent))
			.andExpect(jsonPath("$.shown.sections[1].userStorylines.length()").value(1))
			.andExpect(jsonPath("$.shown.sections[1].userStorylines[0].id").value(userStoryline))
			.andExpect(jsonPath("$.shown.sections[1].userStorylines[0].title").value("옮겨 간 흐름 제목"))
			// 대조 — 무관한 흐름의 항목에는 붙지 않는다
			.andExpect(jsonPath("$.shown.sections[2].storylineId").value(other))
			.andExpect(jsonPath("$.shown.sections[2].userStorylines").isEmpty());
	}

	/**
	 * 수동 생성 상태의 시간대 · 해결되지 않은 마지막 실패. 오늘 일정 생성 시각은 가장 늦은 날짜(2099-01-01)가 오늘보다 늦은 행이라 null 이다 — 일정
	 * 생성 시각의 값은 {@code DigestDirectoryServiceTests} 가 본다.
	 */
	@Test
	void theStatusCarriesTheTimezoneAndTheUnresolvedFailureUntilACoveringRow() throws Exception {
		long user = this.reader.id().value();
		this.rows.digest(user, "2099-01-01", "FAILED", null, null, "PROVIDER_UNAVAILABLE");

		this.mockMvc.perform(get("/api/digests/latest").with(this.reader))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status.timezone").value("Asia/Seoul"))
			.andExpect(jsonPath("$.status.scheduledAt").isEmpty())
			.andExpect(jsonPath("$.status.unresolvedFailure.digestDate").value("2099-01-01"))
			.andExpect(jsonPath("$.status.unresolvedFailure.failedAt").value("2026-11-05T15:05:00Z"));

		this.rows.digest(user, "2099-01-01", "READY", 100, 20, null);

		this.mockMvc.perform(get("/api/digests/latest").with(this.reader))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status.unresolvedFailure").isEmpty());
	}

	@Test
	void aUserWithoutDigestsHasAnEmptyHomeAndADateWithoutDigestsIsNotFound() throws Exception {
		this.mockMvc.perform(get("/api/digests/latest").with(this.reader))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.day").isEmpty())
			.andExpect(jsonPath("$.status.targetDate").isNotEmpty())
			.andExpect(jsonPath("$.status.regenerates").value(false));
		this.mockMvc.perform(get("/api/digests/2026-11-05").with(this.reader)).andExpect(status().isNotFound());
	}

	@Test
	void malformedDatesAreBadRequests() throws Exception {
		// 연도는 네 자리다 — 부호 붙은 긴 연도(LocalDate 로는 읽힌다)는 DB 의 날짜 범위를 넘을 수 있다
		for (String date : new String[] { "2026-13-01", "20261105", "today", "+10000-01-01", "+100000000-01-01" }) {
			this.mockMvc.perform(get("/api/digests/{date}", date).with(this.reader))
				.andExpect(status().isBadRequest());
			this.mockMvc.perform(get("/api/digests").param("before", date).with(this.reader))
				.andExpect(status().isBadRequest());
		}
	}

	@Test
	void theDateListComesInPagesOfThirtyLatestFirst() throws Exception {
		long user = this.reader.id().value();
		LocalDate first = LocalDate.parse("2026-10-01");
		for (int i = 0; i < 31; i++) {
			this.rows.digest(user, first.plusDays(i).toString(), "EMPTY", null, null, null);
		}
		this.rows.digest(user, "2026-10-31", "READY", 100, 20, null);

		this.mockMvc.perform(get("/api/digests").with(this.reader))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.dates.length()").value(30))
			.andExpect(jsonPath("$.dates[0].date").value("2026-10-31"))
			.andExpect(jsonPath("$.dates[0].state").value("CONTENT"))
			.andExpect(jsonPath("$.dates[1].date").value("2026-10-30"))
			.andExpect(jsonPath("$.dates[1].state").value("EMPTY"))
			.andExpect(jsonPath("$.dates[29].date").value("2026-10-02"))
			.andExpect(jsonPath("$.next").value("2026-10-02"));
		this.mockMvc.perform(get("/api/digests").param("before", "2026-10-02").with(this.reader))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.dates.length()").value(1))
			.andExpect(jsonPath("$.dates[0].date").value("2026-10-01"))
			.andExpect(jsonPath("$.next").isEmpty());
	}

	@Test
	void aRequestIsAcceptedForTheTargetDateTheHomeShowed() throws Exception {
		String home = this.mockMvc.perform(get("/api/digests/latest").with(this.reader))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		String target = JsonPath.read(home, "$.status.targetDate");

		this.mockMvc.perform(post("/api/digests").with(this.reader))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.result").value("REQUESTED"))
			.andExpect(jsonPath("$.digestDate").value(target))
			.andExpect(jsonPath("$.regenerated").value(false))
			.andExpect(jsonPath("$.resetsAt").isEmpty());
		// 받은 뒤 홈은 진행 중이다
		this.mockMvc.perform(get("/api/digests/latest").with(this.reader))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.day.latest.status").value("SCHEDULED"))
			.andExpect(jsonPath("$.status.inProgress").value(true))
			.andExpect(jsonPath("$.status.remainingToday").value(2));
	}

	@Test
	void aRequestWhileOneIsInProgressIsRefused() throws Exception {
		this.rows.digest(this.reader.id().value(), "2026-11-05", "RUNNING", null, null, null);

		this.mockMvc.perform(post("/api/digests").with(this.reader))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.result").value("IN_PROGRESS"))
			.andExpect(jsonPath("$.digestDate").isEmpty())
			.andExpect(jsonPath("$.regenerated").isEmpty())
			.andExpect(jsonPath("$.resetsAt").isEmpty());
	}

	@Test
	void aFourthRequestOfTheDayIsRefusedUntilTheNextLocalMidnight() throws Exception {
		long user = this.reader.id().value();
		// KST 2026-11-19 01:00 에 만든 수동 셋 — 오늘의 몫을 다 썼다
		manualRows(user, "2026-11-18T16:00:00Z");

		this.mockMvc.perform(post("/api/digests").with(this.reader))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.result").value("DAILY_LIMIT_REACHED"))
			.andExpect(jsonPath("$.resetsAt").value("2026-11-19T15:00:00Z"))
			.andExpect(jsonPath("$.digestDate").isEmpty())
			.andExpect(jsonPath("$.regenerated").isEmpty());
		this.mockMvc.perform(get("/api/digests/latest").with(this.reader))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status.remainingToday").value(0));
		assertThat(this.rows.count(user)).isEqualTo(3);
	}

	@Test
	void rowsMadeBeforeTheLocalMidnightAreNotCountedToday() throws Exception {
		long user = this.reader.id().value();
		// 대조 — KST 2026-11-18 23:59:59 에 만든 셋은 어제의 몫이다
		manualRows(user, "2026-11-18T14:59:59Z");

		this.mockMvc.perform(get("/api/digests/latest").with(this.reader))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status.remainingToday").value(3));
	}

	@Test
	void aRequestWithoutAUsableModelIsRefused() throws Exception {
		this.jdbc.sql("update llm_credentials set status = 'INVALID' where user_id = :user")
			.param("user", this.reader.id().value())
			.update();

		this.mockMvc.perform(post("/api/digests").with(this.reader))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.result").value("NO_USABLE_MODEL"));
		this.mockMvc.perform(get("/api/digests/latest").with(this.reader))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status.usableModel").value(false));
		assertThat(this.rows.count(this.reader.id().value())).isZero();
	}

	/** 다 끝난 수동 다이제스트 행 셋 — 만든 시각이 {@code createdAt} */
	private void manualRows(long user, String createdAt) {
		for (int i = 0; i < 3; i++) {
			long row = this.rows.digest(user, "2026-11-19", "EMPTY", null, null, null);
			this.jdbc.sql("update digests set created_at = cast(:at as timestamptz) where id = :id")
				.param("at", createdAt)
				.param("id", row)
				.update();
		}
	}

}
