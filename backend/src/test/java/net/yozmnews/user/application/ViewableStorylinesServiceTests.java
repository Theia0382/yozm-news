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
import net.yozmnews.user.StorylineSubscriptionAction;
import net.yozmnews.user.StorylineSubscriptionCause;
import net.yozmnews.user.UserStorylineFixtures;
import net.yozmnews.user.ViewableStorylines;
import net.yozmnews.user.domain.subscription.StorylineSubscriptionRepository;
import net.yozmnews.user.domain.subscription.SubscriptionChange;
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
 * 카드를 볼 수 있는 스토리라인 — 정리된 흐름에 든 것, 추적 중인 사용자 스토리라인의 저장한 헤드, 사용자가 직접 한 구독 이력의 스토리라인(지금
 * 푼 ID). 그 밖과 다른 사용자의 것은 빠진다. 조회는 쓰지 않는다.
 * <p>
 * 지키는 규칙: docs/specs/user.md §3 의 {@code ViewableStorylines} · §5 user-R144. 기대값은 손으로 쓴 값이다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@TestPropertySource(properties = "jobrunr.background-job-server.enabled=false")
class ViewableStorylinesServiceTests {

	private static final Instant AT = Instant.parse("2026-11-20T01:00:00Z");

	@Autowired
	ViewableStorylines viewable;

	@Autowired
	StorylineSummaryRepository summaries;

	@Autowired
	UserStorylineRepository userStorylines;

	@Autowired
	StorylineSubscriptionRepository history;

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
	void summarizedTrackedHeadAndHistoryStorylinesHaveCardsAndOthersDoNot() {
		long summarized = storyline();
		long child = storyline();
		UserStorylineFixtures.contains(this.jdbc, summarized, child);
		long head = storyline();
		long historyOld = storyline();
		long historySurvivor = storyline();
		long unrelated = storyline();
		long bobsHead = storyline();
		// 정리된 흐름 — 그 꼭대기의 하위도 든다
		long flow = userStoryline(this.alice, summarized, false);
		summarize(flow, summarized);
		// 정리 없는 추적 흐름의 헤드
		userStoryline(this.alice, head, true);
		// 직접 한 구독 이력 — 기록된 옛 ID 가 그 뒤 합쳐졌다
		record(this.alice, historyOld, StorylineSubscriptionCause.USER);
		UserStorylineFixtures.merge(this.jdbc, historyOld, historySurvivor);
		// 다른 사용자의 추적 헤드
		userStoryline(this.bob, bobsHead, true);

		Set<StorylineId> cardable = this.viewable.cardable(this.alice,
				ids(summarized, child, head, historyOld, historySurvivor, unrelated, bobsHead, 999_999_999L));

		assertThat(cardable).containsExactlyInAnyOrderElementsOf(ids(summarized, child, head, historyOld, historySurvivor));
		// 대조 — 무관한 스토리라인, 다른 사용자의 헤드, 없는 스토리라인은 빠진다
		assertThat(cardable).doesNotContain(new StorylineId(unrelated), new StorylineId(bobsHead),
				new StorylineId(999_999_999L));
		assertThat(this.viewable.cardable(this.bob, ids(head))).isEmpty();
	}

	@Test
	void historyRowsNotCausedByTheUserAndUntrackedHeadsOpenNoCard() {
		long merged = storyline();
		long untracked = storyline();
		// 사용자가 아닌 원인(합쳐짐)의 이력 행, 추적하지 않는(관심 신호로만 생긴) 사용자 스토리라인의 헤드
		record(this.alice, merged, StorylineSubscriptionCause.STORYLINE_MERGED);
		userStoryline(this.alice, untracked, false);

		assertThat(this.viewable.cardable(this.alice, ids(merged, untracked))).isEmpty();
	}

	@Test
	void moreThanAHundredStorylinesAreRefused() {
		List<StorylineId> hundred = new ArrayList<>();
		for (long id = 1; id <= 100; id++) {
			hundred.add(new StorylineId(id));
		}
		List<StorylineId> over = new ArrayList<>(hundred);
		over.add(new StorylineId(101));

		assertThat(this.viewable.cardable(this.alice, hundred)).isEmpty();
		assertThatIllegalArgumentException().isThrownBy(() -> this.viewable.cardable(this.alice, over));
		assertThat(this.viewable.cardable(this.alice, List.of())).isEmpty();
	}

	private long storyline() {
		return UserStorylineFixtures.storyline(this.jdbc, AT);
	}

	/** 꼭대기 하나 · 헤드가 그 꼭대기인 사용자 스토리라인 */
	private long userStoryline(UserId user, long top, boolean tracked) {
		return this.transaction.execute(status -> {
			long id = this.userStorylines.create(user, AT);
			this.userStorylines.replaceMembers(id, Set.of(top));
			this.userStorylines.setHead(id, top);
			if (tracked) {
				this.userStorylines.subscribe(user, id, AT);
				this.userStorylines.replaceSeeds(id, Set.of(top));
			}
			return id;
		});
	}

	private void summarize(long id, long top) {
		this.transaction.executeWithoutResult(status -> this.summaries.create(new StorylineSummary(id,
				new SummaryText("제목", "요약", "최근"), Map.of(top, new SummaryText("갈래", "요약", "최근")), Map.of(),
				"ANTHROPIC", "claude-sonnet-5-5", 1_200, 300, AT, AT, 0)));
	}

	private void record(UserId user, long storyline, StorylineSubscriptionCause cause) {
		this.transaction.executeWithoutResult(status -> this.history.record(user,
				List.of(new SubscriptionChange(storyline, StorylineSubscriptionAction.ADD)), cause, AT));
	}

	private static List<StorylineId> ids(long... values) {
		List<StorylineId> ids = new ArrayList<>();
		for (long value : values) {
			ids.add(new StorylineId(value));
		}
		return ids;
	}

}
