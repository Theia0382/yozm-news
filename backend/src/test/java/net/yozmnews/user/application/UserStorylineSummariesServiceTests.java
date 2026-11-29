package net.yozmnews.user.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.yozmnews.TestcontainersConfiguration;
import net.yozmnews.platform.UserId;
import net.yozmnews.storyline.StorylineId;
import net.yozmnews.user.SummaryUsage;
import net.yozmnews.user.TopSummary;
import net.yozmnews.user.UserStorylineFixtures;
import net.yozmnews.user.UserStorylineId;
import net.yozmnews.user.UserStorylineSummaries;
import net.yozmnews.user.UserStorylineSummaryRef;
import net.yozmnews.user.UserStorylineSummaryTop;
import net.yozmnews.user.UserStorylineSummaryView;
import net.yozmnews.user.domain.summary.StorylineSummary;
import net.yozmnews.user.domain.summary.StorylineSummaryRepository;
import net.yozmnews.user.domain.summary.SummaryText;
import net.yozmnews.user.domain.userstoryline.UserStorylineRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 정리 조회 — 정리가 있는 사용자 스토리라인만, 그 사용자의 것만 낸다. 추적 대상은 저장한 추적 대상이고 꼭대기마다의 글은 그 꼭대기만 낸다.
 * 사용량은 마지막 정리의 모델 · 토큰과 시도 기록의 호출 수 · 합이다. 조회는 사용자 스토리라인을 맞추지도 쓰지도 않는다.
 * <p>
 * 지키는 규칙: docs/specs/user.md §3 의 {@code UserStorylineSummaries}. 기대값은 손으로 쓴 값이다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@TestPropertySource(properties = "jobrunr.background-job-server.enabled=false")
class UserStorylineSummariesServiceTests {

	private static final Instant FIRST = Instant.parse("2026-11-20T01:00:00Z");

	private static final Instant LATER = Instant.parse("2026-11-21T01:00:00Z");

	@Autowired
	UserStorylineSummaries directory;

	@Autowired
	StorylineSummaryRepository summaries;

	@Autowired
	UserStorylineRepository userStorylines;

	@Autowired
	TransactionTemplate transaction;

	@Autowired
	JdbcClient jdbc;

	UserId alice;

	UserId bob;

	@BeforeEach
	void users() {
		UserStorylineFixtures.clear(this.jdbc);
		this.alice = UserStorylineFixtures.user(this.jdbc, "alice@example.com");
		this.bob = UserStorylineFixtures.user(this.jdbc, "bob@example.com");
	}

	@AfterEach
	void clean() {
		UserStorylineFixtures.clear(this.jdbc);
	}

	@Test
	void aSummarizedUserStorylineIsShownWithItsTextsMembersTrackingAndUsage() {
		long id = userStoryline(this.alice, Set.of(11L, 12L), true);
		summarize(id, "전체", Map.of(11L, new SummaryText("가 제목", "가 요약", "가 최근"), 12L, SummaryText.NONE), FIRST, LATER);
		this.transaction.executeWithoutResult(status -> {
			this.summaries.recordFailed(id, 300, 40, "OUTPUT_TRUNCATED", FIRST);
			this.summaries.recordStored(id, 1_200, 300);
		});

		// 헤드를 저장하기 전의 개체라 손잡이는 가장 작은 꼭대기다
		assertThat(this.directory.shown(this.alice)).containsExactly(new UserStorylineSummaryView(new UserStorylineId(id),
				new StorylineId(11), "전체 제목", "전체 요약", "전체 최근", true, Set.of(new StorylineId(11), new StorylineId(12)),
				List.of(new TopSummary(new StorylineId(11), "가 제목", "가 요약", "가 최근"),
						TopSummary.without(new StorylineId(12))),
				new SummaryUsage("ANTHROPIC", "claude-sonnet-5-5", 1_200, 300, 2, 1_500, 340), FIRST, LATER));
	}

	@Test
	void theHandleIsTheStoredHead() {
		long id = userStoryline(this.alice, Set.of(11L, 12L), true);
		this.transaction.executeWithoutResult(status -> this.userStorylines.setHead(id, 12));
		summarize(id, "전체", Map.of(11L, SummaryText.NONE, 12L, SummaryText.NONE), FIRST, LATER);

		// 대조 — 저장한 헤드가 가장 작은 꼭대기보다 앞선다
		assertThat(this.directory.shown(this.alice)).singleElement()
			.extracting(UserStorylineSummaryView::head)
			.isEqualTo(new StorylineId(12));
	}

	@Test
	void topTextsFollowTheStoredTrackedTargetsNotTheTopsAtTheLastSummary() {
		long id = userStoryline(this.alice, Set.of(11L, 13L), false);
		summarize(id, "전체", Map.of(11L, new SummaryText("가 제목", "가 요약", "가 최근"), 12L,
				new SummaryText("빠진 꼭대기", "요약", "최근")), FIRST, FIRST);

		UserStorylineSummaryView view = this.directory.find(this.alice, new UserStorylineId(id)).orElseThrow();

		assertThat(view.members()).containsExactlyInAnyOrder(new StorylineId(11), new StorylineId(13));
		assertThat(view.tops()).containsExactly(new TopSummary(new StorylineId(11), "가 제목", "가 요약", "가 최근"),
				TopSummary.without(new StorylineId(13)));
		assertThat(view.tracked()).isFalse();
		// 시도 기록이 없으면 호출 수와 합은 0 이다
		assertThat(view.usage()).isEqualTo(new SummaryUsage("ANTHROPIC", "claude-sonnet-5-5", 1_200, 300, 0, 0, 0));
	}

	@Test
	void onlySummarizedUserStorylinesAreShownLatestFirst() {
		long older = userStoryline(this.alice, Set.of(11L), false);
		long newer = userStoryline(this.alice, Set.of(21L), false);
		long unsummarized = userStoryline(this.alice, Set.of(31L), true);
		summarize(older, "앞", Map.of(11L, new SummaryText("앞", "요약", "최근")), FIRST, FIRST);
		summarize(newer, "뒤", Map.of(21L, new SummaryText("뒤", "요약", "최근")), FIRST, LATER);

		assertThat(this.directory.shown(this.alice)).extracting(UserStorylineSummaryView::id)
			.containsExactly(new UserStorylineId(newer), new UserStorylineId(older));
		assertThat(this.directory.find(this.alice, new UserStorylineId(unsummarized))).isEmpty();
	}

	@Test
	void aRemovedSummaryIsNoLongerShown() {
		long s11 = storyline();
		long id = userStoryline(this.alice, Set.of(s11), false);
		summarize(id, "전체", Map.of(s11, new SummaryText("가", "요약", "최근")), FIRST, FIRST);
		assertThat(this.directory.shown(this.alice)).hasSize(1);

		this.transaction.executeWithoutResult(status -> this.summaries.delete(id));

		assertThat(this.directory.shown(this.alice)).isEmpty();
		assertThat(this.directory.find(this.alice, new UserStorylineId(id))).isEmpty();
		assertThat(this.directory.summariesOf(this.alice, List.of(new StorylineId(s11)))).isEmpty();
	}

	@Test
	void anotherUsersSummariesAreNeverGiven() {
		long s11 = storyline();
		long s21 = storyline();
		long alices = userStoryline(this.alice, Set.of(s11), false);
		long bobs = userStoryline(this.bob, Set.of(s11, s21), false);
		summarize(alices, "앨리스", Map.of(s11, new SummaryText("가", "요약", "최근")), FIRST, FIRST);
		summarize(bobs, "밥", Map.of(s11, new SummaryText("나", "요약", "최근"), s21, new SummaryText("다", "요약", "최근")),
				FIRST, FIRST);

		assertThat(this.directory.shown(this.alice)).extracting(UserStorylineSummaryView::id)
			.containsExactly(new UserStorylineId(alices));
		assertThat(this.directory.find(this.alice, new UserStorylineId(bobs))).isEmpty();
		assertThat(this.directory.summariesOf(this.alice, List.of(new StorylineId(s11), new StorylineId(s21))))
			.isEqualTo(Map.of(new StorylineId(s11),
					List.of(held(alices, "앨리스 제목", new TopSummary(new StorylineId(s11), "가", "요약", "최근")))));
	}

	@Test
	void storylinesAreMappedToTheSummarizedUserStorylineThatTracksThem() {
		long s11 = storyline();
		long s12 = storyline();
		long s21 = storyline();
		long s31 = storyline();
		long two = userStoryline(this.alice, Set.of(s11, s12), false);
		long one = userStoryline(this.alice, Set.of(s21), false);
		userStoryline(this.alice, Set.of(s31), true);
		summarize(two, "둘", Map.of(s11, new SummaryText("가", "요약", "최근"), s12, SummaryText.NONE), FIRST, FIRST);
		summarize(one, "하나", Map.of(s21, new SummaryText("나", "요약", "최근")), FIRST, FIRST);

		// 정리 없는 추적 흐름(s31)과 없는 스토리라인(999999999)은 빠진다. 글 없는 꼭대기(s12)는 세 칸이 null 이다
		assertThat(this.directory.summariesOf(this.alice, List.of(new StorylineId(s12), new StorylineId(s21),
				new StorylineId(s31), new StorylineId(999_999_999L), new StorylineId(s12))))
			.isEqualTo(Map.of(new StorylineId(s12),
					List.of(held(two, "둘 제목", new TopSummary(new StorylineId(s12), null, null, null))),
					new StorylineId(s21),
					List.of(held(one, "하나 제목", new TopSummary(new StorylineId(s21), "나", "요약", "최근")))));
		assertThat(this.directory.summariesOf(this.alice, List.of())).isEmpty();
	}

	@Test
	void aTopBeforeAForkIsMappedToEverySummarizedUserStorylineHoldingIt() {
		long s11 = storyline();
		long s12 = storyline();
		long s13 = storyline();
		// 갈라지기 전 꼭대기 s11 이 두 갈래의 추적 대상에 함께 든다 — 마지막 정리 시각은 뒤 개체가 늦다(shown 은 뒤 개체가 먼저)
		long first = userStoryline(this.alice, Set.of(s11, s12), false);
		long second = userStoryline(this.alice, Set.of(s11, s13), false);
		summarize(first, "왼쪽", Map.of(s11, new SummaryText("왼앞", "요약", "최근"), s12, SummaryText.NONE), FIRST, FIRST);
		summarize(second, "오른쪽", Map.of(s11, new SummaryText("오른앞", "요약", "최근"), s13, SummaryText.NONE), FIRST,
				LATER);

		// 사용자 스토리라인 ID 순 — 마지막 정리 시각 순(shown)이 아니다. 같은 꼭대기도 정리마다 제 글을 낸다
		assertThat(this.directory.summariesOf(this.alice, List.of(new StorylineId(s11), new StorylineId(s13))))
			.isEqualTo(Map.of(new StorylineId(s11),
					List.of(held(first, "왼쪽 제목", new TopSummary(new StorylineId(s11), "왼앞", "요약", "최근")),
							held(second, "오른쪽 제목", new TopSummary(new StorylineId(s11), "오른앞", "요약", "최근"))),
					new StorylineId(s13),
					List.of(held(second, "오른쪽 제목", new TopSummary(new StorylineId(s13), null, null, null)))));
	}

	@Test
	void storylinesAreMatchedThroughTheirCurrentTopsWithoutWaitingForReconciliation() {
		long top = storyline();
		long child = storyline();
		long merged = storyline();
		long parent = storyline();
		long unrelated = storyline();
		long id = userStoryline(this.alice, Set.of(top), false);
		summarize(id, "흐름", Map.of(top, new SummaryText("갈래", "요약", "최근")), FIRST, FIRST);
		// 정리 뒤에 저장한 꼭대기 top 이 새 상위 parent 아래로 들고, top 아래에 child, top 으로 합쳐진 merged 가 생겼다 — 저장 행은 그대로다
		UserStorylineFixtures.contains(this.jdbc, parent, top);
		UserStorylineFixtures.contains(this.jdbc, top, child);
		UserStorylineFixtures.merge(this.jdbc, merged, top);

		Map<StorylineId, List<UserStorylineSummaryTop>> found = this.directory.summariesOf(this.alice,
				List.of(new StorylineId(parent), new StorylineId(top), new StorylineId(child), new StorylineId(merged),
						new StorylineId(unrelated)));

		// 넷 모두 지금 꼭대기 parent 로 풀려 그 흐름에 든다. 글은 지금 꼭대기가 parent 인 저장 추적 대상 top 의 글이다
		UserStorylineSummaryTop expected = held(id, "흐름 제목",
				new TopSummary(new StorylineId(parent), "갈래", "요약", "최근"));
		assertThat(found).isEqualTo(Map.of(new StorylineId(parent), List.of(expected), new StorylineId(top),
				List.of(expected), new StorylineId(child), List.of(expected), new StorylineId(merged), List.of(expected)));
		// 대조 — 그 흐름과 무관한 스토리라인은 빠진다
		assertThat(found).doesNotContainKey(new StorylineId(unrelated));
	}

	@Test
	void summarizedMembersAreTheStoredTrackedTargetsOfEverySummarizedUserStorylineOfThatUserOnly() {
		long s11 = storyline();
		long s12 = storyline();
		long s21 = storyline();
		long s31 = storyline();
		long s41 = storyline();
		long two = userStoryline(this.alice, Set.of(s11, s12), false);
		long one = userStoryline(this.alice, Set.of(s21), false);
		userStoryline(this.alice, Set.of(s31), true);
		long bobs = userStoryline(this.bob, Set.of(s41), false);
		summarize(two, "둘", Map.of(s11, new SummaryText("가", "요약", "최근"), s12, SummaryText.NONE), FIRST, FIRST);
		summarize(one, "하나", Map.of(s21, new SummaryText("나", "요약", "최근")), FIRST, FIRST);
		summarize(bobs, "밥", Map.of(s41, new SummaryText("다", "요약", "최근")), FIRST, FIRST);

		// 정리된 두 흐름의 저장 추적 대상 — 글 없는 꼭대기(s12)도 든다. 정리 없는 추적 흐름(s31)과 다른 사용자의 흐름(s41)은 빠진다
		Set<StorylineId> members = this.directory.summarizedMembers(this.alice);
		assertThat(members).containsExactlyInAnyOrder(new StorylineId(s11), new StorylineId(s12), new StorylineId(s21));
		// 대조 — 같은 픽스처에서 summariesOf 가 값을 내는 스토리라인과 같은 집합이다
		assertThat(this.directory.summariesOf(this.alice, List.of(new StorylineId(s11), new StorylineId(s12),
				new StorylineId(s21), new StorylineId(s31), new StorylineId(s41))).keySet())
			.isEqualTo(members);
		assertThat(this.directory.summarizedMembers(this.bob)).containsExactly(new StorylineId(s41));
	}

	@Test
	void summarizedMembersAreEmptyWithoutSummaries() {
		long s11 = storyline();
		userStoryline(this.alice, Set.of(s11), true);

		assertThat(this.directory.summarizedMembers(this.alice)).isEmpty();
	}

	@Test
	void moreThanAHundredStorylinesAreRefused() {
		List<StorylineId> hundred = new ArrayList<>();
		for (long id = 1; id <= 100; id++) {
			hundred.add(new StorylineId(id));
		}
		List<StorylineId> over = new ArrayList<>(hundred);
		over.add(new StorylineId(101));

		assertThat(this.directory.summariesOf(this.alice, hundred)).isEmpty();
		assertThatIllegalArgumentException().isThrownBy(() -> this.directory.summariesOf(this.alice, over));
	}

	@Test
	void readingWritesNothing() {
		long s11 = storyline();
		long id = userStoryline(this.alice, Set.of(s11), false);
		summarize(id, "전체", Map.of(s11, new SummaryText("가", "요약", "최근")), FIRST, FIRST);
		String before = rows();

		this.directory.shown(this.alice);
		this.directory.find(this.alice, new UserStorylineId(id));
		this.directory.summariesOf(this.alice, List.of(new StorylineId(s11)));

		assertThat(rows()).isEqualTo(before);
		assertThat(this.jdbc.sql("select count(*) from user_settings").query(Integer.class).single()).isZero();
	}

	private long storyline() {
		return UserStorylineFixtures.storyline(this.jdbc, FIRST);
	}

	private static UserStorylineSummaryTop held(long userStorylineId, String title, TopSummary top) {
		return new UserStorylineSummaryTop(new UserStorylineSummaryRef(new UserStorylineId(userStorylineId), title), top);
	}

	private long userStoryline(UserId user, Set<Long> members, boolean tracked) {
		return this.transaction.execute(status -> {
			long id = this.userStorylines.create(user, FIRST);
			this.userStorylines.replaceMembers(id, members);
			if (tracked) {
				this.userStorylines.subscribe(user, id, FIRST);
			}
			return id;
		});
	}

	private void summarize(long id, String name, Map<Long, SummaryText> tops, Instant createdAt, Instant updatedAt) {
		this.transaction.executeWithoutResult(
				status -> this.summaries.create(new StorylineSummary(id, new SummaryText(name + " 제목", name + " 요약", name + " 최근"),
						tops, Map.of(101L, 1_001L), "ANTHROPIC", "claude-sonnet-5-5", 1_200, 300, createdAt, updatedAt, 0)));
	}

	private String rows() {
		return this.jdbc.sql("""
				select (select coalesce(string_agg(u::text, '|' order by id), '') from user_storylines u)
				    || '#' || (select coalesce(string_agg(m::text, '|' order by user_storyline_id, storyline_id), '')
				               from user_storyline_members m)
				    || '#' || (select coalesce(string_agg(s::text, '|' order by user_storyline_id), '')
				               from user_storyline_summaries s)
				""").query(String.class).single();
	}

}
