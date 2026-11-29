package net.yozmnews.reader;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import net.yozmnews.LlmKeyRows;
import net.yozmnews.TestcontainersConfiguration;
import net.yozmnews.account.SignedInUsers;
import net.yozmnews.account.application.PasswordHashing;
import net.yozmnews.account.domain.account.AccountRepository;
import net.yozmnews.account.domain.credential.PasswordCredentialRepository;
import net.yozmnews.digest.DigestRounds;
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
import org.springframework.test.web.servlet.MockMvc;

/**
 * 독자 화면의 사용자 격리 — 공용 타임라인 · 카드는 그 사용자가 볼 수 있는 스토리라인만 연다(다른 사용자의 정리된 흐름은 없는 스토리라인과 같은
 * 404 · 카드에서 빠짐). 타임라인의 받은 날짜, 앞 · 이어진 흐름에서 건너뛰는 꼭대기, 스토리라인의 이름은 그 사용자의 다이제스트 · 정리에서만 온다. 두 경로 모두 세션 없이 401, 키가 없으면 403(키 관문)이다
 * (docs/qa/test-strategy.md §13).
 * <p>
 * 지키는 규칙: account-R5 · account-R6 · reader-R5 · reader-R23 · reader-R26 · reader-R69 · reader-R71 · reader-R72
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
public class StorylineScreenScopeTests {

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

	private Instant at;

	private long event;

	@BeforeEach
	void stopDigestRounds() {
		DigestRounds.stop(this.digestJobs);
	}

	@BeforeEach
	@AfterEach
	void reset() {
		this.rows = new ReaderRows(this.jdbc);
		this.rows.clear();
		UserTables.deleteAll(this.jdbc);
		this.jdbc.sql("delete from login_failures").update();
		this.jdbc.sql("delete from llm_credentials").update();
	}

	@Test
	void anotherUsersSummarizedFlowIsNotFoundAndHasNoCard() throws Exception {
		SignedInUsers users = new SignedInUsers(this.mockMvc, this.accounts, this.credentials, this.hashing);
		SignedInUsers.SignedInUser a = users.signIn("reader-a@example.com");
		SignedInUsers.SignedInUser b = users.signIn("reader-b@example.com");
		long storyline = storylineReceivedBy(a, b);
		// 그 스토리라인 아래의 하위 — A 의 정리된 흐름의 나무에 든다
		long child = this.rows.storyline(this.at.toString(), this.at.toString(), this.event);
		UserStorylineFixtures.contains(this.jdbc, storyline, child);

		// A 만 그 스토리라인을 추적 대상으로 가진 정리된 흐름을 가진다
		UserStorylineSummaryRows summaries = new UserStorylineSummaryRows(this.jdbc);
		summaries.summarize(summaries.userStoryline(a.id().value(), storyline), "앨리스 흐름", this.at);

		// 대조 — A 는 그 스토리라인과 하위의 타임라인, 카드를 연다(기점에서도 통과하는 상태 코드 단언)
		this.mockMvc.perform(get("/api/storylines/{id}", storyline).with(a)).andExpect(status().isOk());
		this.mockMvc.perform(get("/api/storylines/{id}", child).with(a)).andExpect(status().isOk());
		assertThat(body("/api/storyline-cards?ids=" + storyline, a)).contains("\"requestedId\":" + storyline);
		// B 에게는 없는 스토리라인과 같은 404, 카드는 빠진다
		this.mockMvc.perform(get("/api/storylines/{id}", storyline).with(b)).andExpect(status().isNotFound());
		this.mockMvc.perform(get("/api/storylines/{id}", child).with(b)).andExpect(status().isNotFound());
		this.mockMvc.perform(get("/api/storyline-cards?ids=" + storyline + "," + child).with(b))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.cards").isEmpty());
	}

	@Test
	void receivedDatesAreOnlyTheirOwnEvenWhenBothCanViewTheStoryline() throws Exception {
		SignedInUsers users = new SignedInUsers(this.mockMvc, this.accounts, this.credentials, this.hashing);
		SignedInUsers.SignedInUser a = users.signIn("reader-a@example.com");
		SignedInUsers.SignedInUser b = users.signIn("reader-b@example.com");
		long storyline = storylineReceivedBy(a, b);
		// 둘 다 그 스토리라인을 추적 대상으로 가진 정리된 흐름을 가진다
		UserStorylineSummaryRows summaries = new UserStorylineSummaryRows(this.jdbc);
		summaries.summarize(summaries.userStoryline(a.id().value(), storyline), "앨리스 흐름", this.at);
		summaries.summarize(summaries.userStoryline(b.id().value(), storyline), "밥 흐름", this.at);

		// 받은 날짜만 본다 — 정리 칸은 다음 시험이 본다(이 시험은 기점에서도 통과하는 대조다)
		this.mockMvc.perform(get("/api/storylines/{id}", storyline).with(a))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.events[0].receivedOn").value("2026-11-05"));
		this.mockMvc.perform(get("/api/storylines/{id}", storyline).with(b))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.events[0].receivedOn").isEmpty());
	}

	@Test
	void theTimelineCarriesOnlyTheSessionUsersOwnSummaries() throws Exception {
		SignedInUsers users = new SignedInUsers(this.mockMvc, this.accounts, this.credentials, this.hashing);
		SignedInUsers.SignedInUser a = users.signIn("reader-a@example.com");
		SignedInUsers.SignedInUser b = users.signIn("reader-b@example.com");
		long storyline = storylineReceivedBy(a, b);
		UserStorylineSummaryRows summaries = new UserStorylineSummaryRows(this.jdbc);
		summaries.summarize(summaries.userStoryline(a.id().value(), storyline), "앨리스 흐름", this.at);
		summaries.summarize(summaries.userStoryline(b.id().value(), storyline), "밥 흐름", this.at);

		this.mockMvc.perform(get("/api/storylines/{id}", storyline).with(a))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.summaries.length()").value(1))
			.andExpect(jsonPath("$.summaries[0].title").value("앨리스 흐름 제목"));
		this.mockMvc.perform(get("/api/storylines/{id}", storyline).with(b))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.summaries.length()").value(1))
			.andExpect(jsonPath("$.summaries[0].title").value("밥 흐름 제목"));
	}

	@Test
	void skippedTopsAndNamesComeFromTheSessionUsersOwnSummaries() throws Exception {
		SignedInUsers users = new SignedInUsers(this.mockMvc, this.accounts, this.credentials, this.hashing);
		SignedInUsers.SignedInUser a = users.signIn("reader-a@example.com");
		SignedInUsers.SignedInUser b = users.signIn("reader-b@example.com");
		// S → M → T. A 는 S · M · T 를, B 는 S · T 를 정리된 흐름의 꼭대기로 가진다 — 같은 꼭대기도 글은 저마다다
		long storyline = storylineReceivedBy(a, b);
		long middle = another();
		long last = another();
		this.rows.relate("FOLLOWS", storyline, middle);
		this.rows.relate("FOLLOWS", middle, last);
		UserStorylineSummaryRows summaries = new UserStorylineSummaryRows(this.jdbc);
		flow(summaries, a, storyline, "앨리스 앞");
		flow(summaries, a, middle, "앨리스 가운데");
		flow(summaries, a, last, "앨리스 끝");
		flow(summaries, b, storyline, "밥 앞");
		flow(summaries, b, last, "밥 끝");

		// A 에게는 M 이 바로 이어진 흐름이고, B 에게는 볼 수 없는 M 을 건너 T 가 이어진 흐름이다. 이름은 저마다의 꼭대기 글
		this.mockMvc.perform(get("/api/storylines/{id}", storyline).with(a))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.following.length()").value(1))
			.andExpect(jsonPath("$.following[0].id").value(middle))
			.andExpect(jsonPath("$.following[0].title").value("앨리스 가운데 제목"));
		this.mockMvc.perform(get("/api/storylines/{id}", storyline).with(b))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.following.length()").value(1))
			.andExpect(jsonPath("$.following[0].id").value(last))
			.andExpect(jsonPath("$.following[0].title").value("밥 끝 제목"));
		// 카드 줄의 이름도 저마다의 꼭대기 글 — 같은 칸이 다르다
		this.mockMvc.perform(get("/api/storyline-cards?ids=" + last).with(a))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.cards[0].title").value("앨리스 끝 제목"));
		this.mockMvc.perform(get("/api/storyline-cards?ids=" + last).with(b))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.cards[0].title").value("밥 끝 제목"));
	}

	@Test
	void everyPathNeedsASessionAndAKey() throws Exception {
		SignedInUsers.SignedInUser keyless = new SignedInUsers(this.mockMvc, this.accounts, this.credentials,
				this.hashing)
			.signIn("reader-keyless@example.com");

		for (String path : new String[] { "/api/storylines/1", "/api/storyline-cards?ids=1" }) {
			this.mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
			this.mockMvc.perform(get(path).with(keyless))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.type").value("urn:yozmnews:problem:llm-key-required"));
		}
	}

	/** 기사 하나의 사건 하나를 가진 스토리라인 — 두 사용자에게 키를 주고, 그 기사를 A 의 다이제스트만 인용한다 */
	private long storylineReceivedBy(SignedInUsers.SignedInUser a, SignedInUsers.SignedInUser b) {
		LlmKeyRows.give(this.jdbc, a.id().value());
		LlmKeyRows.give(this.jdbc, b.id().value());
		this.at = Instant.now().truncatedTo(ChronoUnit.HOURS).minus(Duration.ofHours(2));
		this.event = this.rows.event(1, this.at.toString(), this.at.toString());
		long article = this.rows.article("격리 시험 기사");
		this.rows.assign(article, this.event, this.at.toString());
		long storyline = this.rows.storyline(this.at.toString(), this.at.toString(), this.event);
		this.rows.member(storyline, this.event);
		this.rows.cite(this.rows.digest(a.id().value(), "2026-11-05"), article);
		return storyline;
	}

	/** 기사 없는 사건 하나를 가진 스토리라인 — storylineReceivedBy 뒤에 부른다 */
	private long another() {
		long event = this.rows.event(1, this.at.toString(), this.at.toString());
		long storyline = this.rows.storyline(this.at.toString(), this.at.toString(), event);
		this.rows.member(storyline, event);
		return storyline;
	}

	/** 그 사용자의 정리된 흐름 하나 — 추적 대상 top, 그 꼭대기의 글 "{이름} 제목" … */
	private void flow(UserStorylineSummaryRows summaries, SignedInUsers.SignedInUser user, long top, String name) {
		long id = summaries.userStoryline(user.id().value(), top);
		summaries.summarize(id, name + " 흐름", this.at);
		summaries.top(id, top, name);
	}

	private String body(String path, SignedInUsers.SignedInUser user) throws Exception {
		return this.mockMvc.perform(get(path).with(user))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
	}

}
