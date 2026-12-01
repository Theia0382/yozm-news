package net.yozmnews.report.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import net.yozmnews.TestClocks;
import net.yozmnews.TestcontainersConfiguration;
import net.yozmnews.article.ArticleDirectory;
import net.yozmnews.event.EventArticles;
import net.yozmnews.event.EventDirectory;
import net.yozmnews.event.EventId;
import net.yozmnews.llm.ReasoningEffort;
import net.yozmnews.platform.UserId;
import net.yozmnews.report.InterestShift;
import net.yozmnews.report.ReportDirectory;
import net.yozmnews.report.ReportFixtures;
import net.yozmnews.report.ReportId;
import net.yozmnews.report.ReportPeriodKind;
import net.yozmnews.report.ReportSectionKind;
import net.yozmnews.report.adapter.out.fake.FakeReportGenerator;
import net.yozmnews.report.domain.content.ReportSectionRepository;
import net.yozmnews.report.domain.input.Count;
import net.yozmnews.report.domain.input.EventLine;
import net.yozmnews.report.domain.input.InputSection;
import net.yozmnews.report.domain.input.InterestsSection;
import net.yozmnews.report.domain.input.PriorReport;
import net.yozmnews.report.domain.input.PriorSection;
import net.yozmnews.report.domain.input.ReportInput;
import net.yozmnews.report.domain.input.StorylinesSection;
import net.yozmnews.report.domain.input.TopicInterestLine;
import net.yozmnews.report.domain.input.UserStorylineInterestLine;
import net.yozmnews.report.domain.input.UserStorylineMaterial;
import net.yozmnews.report.domain.input.UserStorylineSummary;
import net.yozmnews.report.domain.report.ReportPeriod;
import net.yozmnews.report.domain.report.ReportRepository;
import net.yozmnews.report.domain.report.ReportStartRecords;
import net.yozmnews.report.domain.view.ReportViewRepository;
import net.yozmnews.storyline.StorylineDirectory;
import net.yozmnews.storyline.StorylineId;
import net.yozmnews.storyline.StorylineRows;
import net.yozmnews.tag.TagSetDirectory;
import net.yozmnews.tag.TagSetId;
import net.yozmnews.tag.TagSetNames;
import net.yozmnews.tag.TagSetThresholds;
import net.yozmnews.tag.TagSetView;
import net.yozmnews.user.DigestInterests;
import net.yozmnews.user.DigestInterestsDirectory;
import net.yozmnews.user.InterestHistory;
import net.yozmnews.user.InterestHistorySpan;
import net.yozmnews.user.InterestPoint;
import net.yozmnews.user.InterestTimeline;
import net.yozmnews.user.StorylineSubscriptionAction;
import net.yozmnews.user.StorylineSubscriptionCause;
import net.yozmnews.user.StorylineSubscriptionChange;
import net.yozmnews.user.StorylineSubscriptionDirectory;
import net.yozmnews.user.SummaryLength;
import net.yozmnews.user.SummaryUsage;
import net.yozmnews.user.TopicSubscription;
import net.yozmnews.user.UserStorylineDirectory;
import net.yozmnews.user.UserStorylineId;
import net.yozmnews.user.UserStorylineSummaries;
import net.yozmnews.user.UserStorylineSummaryTop;
import net.yozmnews.user.UserStorylineSummaryView;
import net.yozmnews.user.UserStorylineView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * 재료 조립 — 갈래 둘의 재료 · 직전 리포트의 스냅숏(옛 판 포함)과 글 · 월간은 직전 값을 잇지 않음 · 주간 리포트 고르기 · 재료 없음(구독 주제만 있어도) ·
 * 계정 없음 · 태그 체계 버전 어긋남.
 * <p>
 * {@code tag} · {@code storyline} · {@code event} · {@code article} · {@code report} 는 실제 조회와 저장소다. 계정과 관심 신호 이력이 있어야 하는
 * {@code user} 의 관심 설정 · 관심사 히스토리 · 사용자 스토리라인 · 정리 · 추적 이력은 그 모듈의 공개 조회 계약대로 값을 돌려주는
 * 대역이다 — 그 조회의 판정은 각 모듈의 시험이 지킨다. 지키는 규칙: report-R14 ~ report-R21
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@TestPropertySource(properties = "jobrunr.background-job-server.enabled=false")
class ReportMaterialCollectionTests {

	private static final UserId USER = new UserId(7);

	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	/** 서울 시간대 11-05 ~ 11-11 주간 */
	private static final ReportPeriod WEEK = new ReportPeriod(ReportPeriodKind.WEEK,
			Instant.parse("2026-11-04T15:00:00Z"), Instant.parse("2026-11-11T15:00:00Z"));

	/** 직전 주간 — 끝이 이번 시작 */
	private static final ReportPeriod PREVIOUS = new ReportPeriod(ReportPeriodKind.WEEK,
			Instant.parse("2026-10-28T15:00:00Z"), Instant.parse("2026-11-04T15:00:00Z"));

	private static final Instant SUMMARIZED = Instant.parse("2026-11-03T00:00:00Z");

	/** 정리만 남은 사용자 스토리라인의 헤드 — 사용자 스토리라인 조회에는 없고 저장한 정리에만 있다 */
	private static final StorylineId SUMMARY_ONLY = new StorylineId(999_999_999L);

	private static final JsonMapper JSON = JsonMapper.builder().build();

	@Autowired
	TagSetDirectory tagSets;

	@Autowired
	StorylineDirectory storylines;

	@Autowired
	EventDirectory events;

	@Autowired
	ArticleDirectory articles;

	@Autowired
	ReportViewRepository views;

	@Autowired
	ReportDirectory reports;

	@Autowired
	ReportRepository reportRows;

	@Autowired
	ReportStartRecords startRecords;

	@Autowired
	ReportSectionRepository sections;

	@Autowired
	TransactionTemplate transaction;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	ReportEndings endings;

	private TagSetId active;

	private String topic;

	private String topicName;

	private long storylineA;

	private long storylineB;

	/** 추적하지 않는 사용자 스토리라인의 헤드 — 관심 줄에는 들고 추적한 사용자 스토리라인에는 들지 않는다 */
	private long storylineC;

	private long eventFirst;

	private long eventSecond;

	@BeforeEach
	void plantStorylines() {
		clear();
		this.active = this.tagSets.activeTagSet().id();
		TagSetNames names = this.tagSets.names(this.active);
		this.topic = names.subtopics().getFirst().key();
		this.topicName = names.subtopics().getFirst().name();
		long criteria = this.jdbc.sql("""
				insert into event_assignment_criteria (window_seconds, upper, lower, store, probability, created_at)
				values (259200, 0.8, 0.55, 0.4, 0.5, now()) returning id
				""").query(Long.class).single();
		// 기간 안 사건 둘(기사 하나씩), 기간 앞 사건 하나
		this.eventFirst = event("금리 인상 발표", "2026-11-05T01:00:00Z", criteria);
		this.eventSecond = event("환율 급등", "2026-11-06T01:00:00Z", criteria);
		long eventBefore = event("기간 앞 사건", "2026-11-01T01:00:00Z", criteria);
		this.storylineA = storyline("2026-11-01T01:00:00Z", "2026-11-05T01:00:00Z", this.eventFirst);
		member(this.storylineA, eventBefore);
		member(this.storylineA, this.eventFirst);
		this.storylineB = storyline("2026-11-06T01:00:00Z", "2026-11-06T01:00:00Z", this.eventSecond);
		member(this.storylineB, this.eventSecond);
		this.storylineC = storyline("2026-11-01T01:00:00Z", "2026-11-01T01:00:00Z", eventBefore);
		member(this.storylineC, eventBefore);
	}

	@AfterEach
	void clear() {
		this.jdbc.sql("delete from reports").update();
		StorylineRows.clear(this.jdbc);
	}

	@Test
	void collectsTheTwoKindsWithThePreviousSnapshotAndText() {
		// 직전 주간의 스냅숏은 옛 판(2판 — 흐름 줄에 상태가 없고 구독 주제 보도량 칸이 있다)이어도 흐름의 직전 값을 잇는다
		ReportId previous = previousReport(USER, """
				{"version": 2, "tagSet": %d,
				 "period": {"kind": "WEEK", "start": "2026-10-28T15:00:00Z", "end": "2026-11-04T15:00:00Z"},
				 "storylines": {"basis": "PUBLISHED", "userStorylines": [{"head": %d, "tops": [%d], "articles": 5, "previous": null,
				   "trend": "NO_COMPARISON", "trackedInPeriod": false}]},
				 "coverage": {"basis": "FIRST_EVALUATED", "topics": [{"key": "%s", "name": "%s", "articles": 4,
				   "previous": null, "trend": "NO_COMPARISON"}]}}"""
			.formatted(this.active.value(), this.storylineA, this.storylineA, this.topic, this.topicName));
		// 끝이 같은 뒤 행이라도 시작하지 않은 리포트는 직전 리포트가 아니다(report-R18) — 같은 사용자 · 종류 · 기간은 하나라 시작을 하루 늦춘다
		generation().schedule(USER, new ReportPeriod(ReportPeriodKind.WEEK, PREVIOUS.start().plus(Duration.ofDays(1)),
				PREVIOUS.end()));

		ReportInput input = collection(this.tagSets).collect(USER, WEEK, List.of()).orElseThrow();

		assertThat(input.user()).isEqualTo(USER);
		assertThat(input.period()).isEqualTo(WEEK);
		assertThat(input.zone()).isEqualTo(SEOUL);
		assertThat(input.sections()).extracting(InputSection::kind)
			.containsExactly(ReportSectionKind.STORYLINES, ReportSectionKind.INTERESTS);
		StorylineId head = new StorylineId(this.storylineB);
		UserStorylineSummary summary = new UserStorylineSummary("금리 흐름", "흐름 요약", "최근 전개", SUMMARIZED);
		// 사용자 스토리라인 — 꼭대기 둘의 기간 안 기사 2(기간 앞 사건은 빠진다), 직전 5 → 줄었다, 기간 안에 사용자가 추적을 더했다
		// 추적 중인 사용자 스토리라인만 — 추적하지 않는 사용자 스토리라인(헤드 C)은 이 갈래에 없다(report-R14 · report-R16)
		assertThat(((StorylinesSection) input.sections().get(0)).userStorylines()).hasSize(1);
		UserStorylineMaterial userStoryline = ((StorylinesSection) input.sections().get(0)).userStorylines().getFirst();
		assertThat(userStoryline.head()).isEqualTo(head);
		assertThat(userStoryline.tops()).containsExactlyInAnyOrder(new StorylineId(this.storylineA), head);
		assertThat(userStoryline.summary()).isEqualTo(summary);
		assertThat(userStoryline.headState()).isEqualTo(this.storylines.find(head).orElseThrow().state());
		assertThat(userStoryline.trackedInPeriod()).isTrue();
		assertThat(userStoryline.articles()).isEqualTo(new Count(2, 5L));
		assertThat(userStoryline.events()).containsExactly(
				new EventLine(new EventId(this.eventFirst), "금리 인상 발표", LocalDate.of(2026, 11, 5), 1, true),
				new EventLine(new EventId(this.eventSecond), "환율 급등", LocalDate.of(2026, 11, 6), 1, true));
		// 관심 — 주제 생김, 사용자 스토리라인은 헤드의 값. 사용자 스토리라인 줄은 사용자 스토리라인 전부(추적하지 않는 C 포함)와 정리만 남은 사용자 스토리라인의 합집합(report-R17)
		InterestsSection interests = (InterestsSection) input.sections().get(1);
		assertThat(interests.topics())
			.containsExactly(new TopicInterestLine(this.topic, this.topicName, 0.1, 0.3, InterestShift.ENTERED));
		// 값만 있고 변화가 없는 사용자 스토리라인 관심 줄(헤드 B · C)은 관심 줄 고르기가 뺀다 — 갈래 · 스냅숏이 같은 줄을 쓴다
		assertThat(interests.userStorylines()).containsExactly(new UserStorylineInterestLine(SUMMARY_ONLY, new UserStorylineSummary("지난 흐름", "지난 요약", "지난 전개", SUMMARIZED), 0.5, null,
						InterestShift.LEFT));
		assertThat(interests.subscriptionChanges()).isEmpty();
		// 직전 리포트 — 시작할 때 행에 남긴다
		assertThat(input.previous()).isEqualTo(previous);
		// 직전 리포트의 보이는 글
		assertThat(input.priors()).containsExactly(new PriorReport(previous, ReportPeriodKind.WEEK, PREVIOUS.start(),
				PREVIOUS.end(), List.of(new PriorSection(ReportSectionKind.STORYLINES, "로컬 섹션 1", "로컬 대체물이 만든 본문이다."))));
		// 스냅숏 — 3판, 이은 직전 값과 판정, 생성 때 헤드의 상태
		assertThat(JSON.readTree(input.statsSnapshot())).isEqualTo(JSON.readTree("""
				{"version": 3, "tagSet": %d,
				 "period": {"kind": "WEEK", "start": "2026-11-04T15:00:00Z", "end": "2026-11-11T15:00:00Z"},
				 "storylines": {"basis": "PUBLISHED", "userStorylines": [{"head": %d, "tops": [%d, %d], "articles": 2,
				   "previous": 5, "trend": "FELL", "trackedInPeriod": true, "state": "%s"}]},
				 "interests": {"topics": [{"key": "%s", "name": "%s", "start": 0.1, "end": 0.3, "shift": "ENTERED"}],
				   "userStorylines": [{"head": 999999999, "start": 0.5, "end": null, "shift": "LEFT"}]}}"""
			.formatted(this.active.value(), this.storylineB, this.storylineA, this.storylineB,
					this.storylines.find(head).orElseThrow().state().name(), this.topic, this.topicName)));
	}

	@Test
	void aMonthlyReportFindsThePreviousMonthlyReportButDoesNotCarryItsValues() {
		ReportPeriod month = new ReportPeriod(ReportPeriodKind.MONTH, WEEK.start(), WEEK.end());
		ReportId previous = previousReport(USER, new ReportPeriod(ReportPeriodKind.MONTH, PREVIOUS.start(), PREVIOUS.end()), """
				{"version": 3, "tagSet": %d,
				 "period": {"kind": "MONTH", "start": "2026-10-28T15:00:00Z", "end": "2026-11-04T15:00:00Z"},
				 "storylines": {"basis": "PUBLISHED", "userStorylines": [{"head": %d, "tops": [%d], "articles": 5, "previous": null,
				   "trend": "NO_COMPARISON", "trackedInPeriod": false, "state": "ACTIVE"}]}}"""
			.formatted(this.active.value(), this.storylineA, this.storylineA));

		ReportInput input = collection(this.tagSets).collect(USER, month, List.of()).orElseThrow();

		// 직전 월간은 찾아 행에 남기고 그 글을 싣지만, 흐름의 직전 값은 잇지 않는다 — 판정은 비교 없음
		assertThat(input.previous()).isEqualTo(previous);
		assertThat(input.priors()).extracting(PriorReport::id).containsExactly(previous);
		assertThat(((StorylinesSection) input.sections().get(0)).userStorylines().getFirst().articles())
			.isEqualTo(new Count(2, null));
		assertThat(JSON.readTree(input.statsSnapshot()).get("storylines").get("userStorylines").get(0).get("trend").asString())
			.isEqualTo("NO_COMPARISON");
	}

	@Test
	void leavesTheComparisonEmptyWithoutAPreviousReport() {
		ReportInput input = collection(this.tagSets).collect(USER, WEEK, List.of()).orElseThrow();

		assertThat(((StorylinesSection) input.sections().get(0)).userStorylines().getFirst().articles()).isEqualTo(new Count(2, null));
		assertThat(input.priors()).isEmpty();
		assertThat(input.previous()).isNull();
	}

	@Test
	void carriesThePreviousReportEvenWhenItsSnapshotCannotBeRead() {
		ReportId previous = previousReport(USER, "{\"version\": 4}");

		ReportInput input = collection(this.tagSets).collect(USER, WEEK, List.of()).orElseThrow();

		assertThat(input.previous()).isEqualTo(previous);
		assertThat(((StorylinesSection) input.sections().get(0)).userStorylines().getFirst().articles()).isEqualTo(new Count(2, null));
	}

	@Test
	void takesOnlyTheReadyWeeklyReportsOfTheUser() {
		ReportId ready = previousReport(USER, "{}");
		ReportId others = previousReport(new UserId(8), "{}");
		ReportId scheduled = generation().schedule(USER, new ReportPeriod(ReportPeriodKind.WEEK,
				PREVIOUS.start().plus(Duration.ofDays(1)), PREVIOUS.end())).id();

		ReportInput input = collection(this.tagSets)
			.collect(USER, new ReportPeriod(ReportPeriodKind.MONTH, WEEK.start(), WEEK.end()), List.of(ready, others, scheduled))
			.orElseThrow();

		assertThat(input.priors()).extracting(PriorReport::id).containsExactly(ready);
	}

	@Test
	void hasNoSectionWithoutTrackedUserStorylinesAndInterestChangesEvenWithSubscribedTopicsAndNoInputWithoutAnAccount() {
		ReportMaterialCollection bare = new ReportMaterialCollection(this.tagSets,
				user -> user.equals(USER) ? Optional.of(interests(List.of())) : Optional.empty(),
				(user, from, to) -> List.of(), new Summaries(List.of()), new Changes(List.of()),
				this.storylines, this.events, this.articles, new History(quiet(WEEK.start()), quiet(WEEK.end())),
				this.views, this.reports);

		assertThat(bare.collect(USER, WEEK, List.of()).orElseThrow().sections()).isEmpty();
		assertThat(bare.collect(new UserId(99), WEEK, List.of())).isEmpty();
		// 구독 주제가 있어도 흐름 추적 · 관심 변화 · 구독 변경이 없으면 갈래가 없다 — 리포트는 EMPTY 다
		ReportMaterialCollection subscribedOnly = new ReportMaterialCollection(this.tagSets,
				user -> Optional.of(interests(List.of(new TopicSubscription(this.topic, Set.of(this.topic))))),
				(user, from, to) -> List.of(), new Summaries(List.of()), new Changes(List.of()),
				this.storylines, this.events, this.articles, new History(quiet(WEEK.start()), quiet(WEEK.end())),
				this.views, this.reports);
		assertThat(subscribedOnly.collect(USER, WEEK, List.of()).orElseThrow().sections()).isEmpty();
	}

	@Test
	void hasNoInterestSectionWhenInterestsOnlyHoldValuesWithoutAChange() {
		// 주제 관심 0.25 → 0.6, 사용자 스토리라인 관심 0.4 → 0.7 — 값은 있지만 새로 생기거나 사라진 것이 없다
		StorylineId head = new StorylineId(this.storylineB);
		InterestPoint start = new InterestPoint(WEEK.start(), Map.of(this.topic, 0.25), Set.of(), Set.of(), List.of(),
				Map.of(head, 0.4), Set.of(), Set.of());
		InterestPoint end = new InterestPoint(WEEK.end(), Map.of(this.topic, 0.6), Set.of(), Set.of(), List.of(),
				Map.of(head, 0.7), Set.of(), Set.of());
		ReportMaterialCollection steady = new ReportMaterialCollection(this.tagSets,
				user -> user.equals(USER) ? Optional.of(interests(List.of())) : Optional.empty(),
				(user, from, to) -> List.of(), new Summaries(List.of()), new Changes(List.of()),
				this.storylines, this.events, this.articles, new History(start, end), this.views, this.reports);

		assertThat(steady.collect(USER, WEEK, List.of()).orElseThrow().sections()).isEmpty();

		// 대조 leg — 같은 값에 주제가 새로 생기면 관심 갈래가 든다
		InterestPoint entered = new InterestPoint(WEEK.end(), Map.of(this.topic, 0.6), Set.of(this.topic), Set.of(),
				List.of(), Map.of(head, 0.7), Set.of(), Set.of());
		ReportMaterialCollection changed = new ReportMaterialCollection(this.tagSets,
				user -> user.equals(USER) ? Optional.of(interests(List.of())) : Optional.empty(),
				(user, from, to) -> List.of(), new Summaries(List.of()), new Changes(List.of()),
				this.storylines, this.events, this.articles, new History(start, entered), this.views, this.reports);

		assertThat(changed.collect(USER, WEEK, List.of()).orElseThrow().sections()).extracting(InputSection::kind)
			.containsExactly(ReportSectionKind.INTERESTS);
	}

	@Test
	void aMismatchedActiveVersionIsRetriedOnceAndThenRefused() {
		TagSetId elsewhere = new TagSetId(this.active.value() + 1_000);
		AtomicInteger skewed = new AtomicInteger(1);

		assertThat(collection(new Skewed(this.tagSets, skewed, elsewhere)).collect(USER, WEEK, List.of())).isPresent();
		assertThat(skewed).hasValue(0);

		AtomicInteger always = new AtomicInteger(Integer.MAX_VALUE);
		assertThatIllegalStateException()
			.isThrownBy(() -> collection(new Skewed(this.tagSets, always, elsewhere)).collect(USER, WEEK, List.of()))
			.withMessageContaining("2 번 어긋났다");
	}

	private ReportMaterialCollection collection(TagSetDirectory tagSets) {
		StorylineId head = new StorylineId(this.storylineB);
		Set<StorylineId> tops = Set.of(new StorylineId(this.storylineA), head);
		UserStorylineId id = new UserStorylineId(1);
		StorylineId untracked = new StorylineId(this.storylineC);
		SummaryUsage usage = new SummaryUsage("openai", "gpt-5.5-mini", 1, 1, 1, 1, 1);
		return new ReportMaterialCollection(tagSets,
				user -> user.equals(USER) ? Optional.of(interests(List.of(new TopicSubscription(this.topic,
						Set.of(this.topic))))) : Optional.empty(),
				(user, from, to) -> List.of(new UserStorylineView(id, head, tops, true),
						new UserStorylineView(new UserStorylineId(2), untracked, Set.of(untracked), false)),
				new Summaries(List.of(
						new UserStorylineSummaryView(id, head, "금리 흐름", "흐름 요약", "최근 전개", true, tops, List.of(), usage,
								SUMMARIZED, SUMMARIZED),
						new UserStorylineSummaryView(new UserStorylineId(3), SUMMARY_ONLY, "지난 흐름", "지난 요약", "지난 전개",
								false, Set.of(SUMMARY_ONLY), List.of(), usage, SUMMARIZED, SUMMARIZED))),
				new Changes(List.of(new StorylineSubscriptionChange(new StorylineId(this.storylineA),
						new StorylineId(this.storylineA), StorylineSubscriptionAction.ADD, StorylineSubscriptionCause.USER,
						Instant.parse("2026-11-06T00:00:00Z")))),
				this.storylines, this.events, this.articles,
				new History(
						new InterestPoint(WEEK.start(), Map.of(this.topic, 0.1), Set.of(), Set.of(), List.of(),
								Map.of(SUMMARY_ONLY, 0.5), Set.of(), Set.of()),
						new InterestPoint(WEEK.end(), Map.of(this.topic, 0.3), Set.of(this.topic), Set.of(), List.of(),
								Map.of(head, 0.6, untracked, 0.4), Set.of(), Set.of(SUMMARY_ONLY))),
				this.views, this.reports);
	}

	private DigestInterests interests(List<TopicSubscription> topics) {
		return new DigestInterests(this.active, topics, Set.of(), Set.of(), Set.of(), SEOUL, 20, 3,
				SummaryLength.NORMAL, ReasoningEffort.MEDIUM);
	}

	private static InterestPoint quiet(Instant at) {
		return new InterestPoint(at, Map.of(), Set.of(), Set.of(), List.of(), Map.of(), Set.of(), Set.of());
	}

	/** 직전 주간 리포트 — 로컬 대체물로 READY, 스냅숏은 손으로 쓴 문자열 */
	private ReportId previousReport(UserId user, String snapshot) {
		return previousReport(user, PREVIOUS, snapshot);
	}

	/** 직전 리포트 — 로컬 대체물로 READY, 스냅숏은 손으로 쓴 문자열 */
	private ReportId previousReport(UserId user, ReportPeriod period, String snapshot) {
		ReportGeneration generation = generation();
		ReportId id = generation.schedule(user, period).id();
		generation.run(id, ReportFixtures.MODEL, ReportFixtures.EFFORT, new ReportInput(user, period, SEOUL,
				List.of(new StorylinesSection(List.of(ReportFixtures.userStoryline(this.storylineA)))), List.of(), snapshot, null));
		return id;
	}

	private ReportGeneration generation() {
		return new ReportGeneration(this.reportRows, this.startRecords, this.sections, this.endings,
				new FakeReportGenerator(), this.transaction,
				TestClocks.of(() -> Instant.parse("2026-11-12T00:00:00Z")));
	}

	private long event(String title, String published, long criteria) {
		long article = EventArticles.insert(this.jdbc, title, null);
		long event = StorylineRows.event(this.jdbc, "OPEN", "model-a", "[1,0]", 1, published, published, Map.of());
		this.jdbc.sql("""
				insert into event_articles (article_id, event_id, published_at, score, decided_by, opened, criteria_id,
				                            assigned_at)
				values (:article, :event, :published, 0.9, 'FORMULA', false, :criteria, '2026-11-06T00:00:00Z')
				""")
			.param("article", article)
			.param("event", event)
			.param("published", Instant.parse(published).atOffset(ZoneOffset.UTC))
			.param("criteria", criteria)
			.update();
		return event;
	}

	private long storyline(String first, String last, long representative) {
		return this.jdbc.sql("""
				insert into storylines (model_version, centroid, article_count, first_article_at, last_article_at,
				                        representative_event_id, created_at, updated_at)
				values ('model-a', cast('[1,0]' as halfvec), 1, :first, :last, :representative, '2026-11-06T00:00:00Z',
				        '2026-11-06T00:00:00Z')
				returning id
				""")
			.param("first", Instant.parse(first).atOffset(ZoneOffset.UTC))
			.param("last", Instant.parse(last).atOffset(ZoneOffset.UTC))
			.param("representative", representative)
			.query(Long.class)
			.single();
	}

	private void member(long storyline, long event) {
		this.jdbc.sql("""
				insert into storyline_members (storyline_id, event_id, linked_by, linked_at)
				values (:storyline, :event, 'MERGE', '2026-11-06T00:00:00Z')
				""").param("storyline", storyline).param("event", event).update();
	}

	/** 정리 조회 대역 — 저장한 정리 목록을 그대로 낸다 */
	private record Summaries(List<UserStorylineSummaryView> shown) implements UserStorylineSummaries {

		@Override
		public List<UserStorylineSummaryView> shown(UserId user) {
			return this.shown;
		}

		@Override
		public Optional<UserStorylineSummaryView> find(UserId user, UserStorylineId id) {
			return this.shown.stream().filter(summary -> summary.id().equals(id)).findFirst();
		}

		@Override
		public Map<StorylineId, List<UserStorylineSummaryTop>> summariesOf(UserId user,
				java.util.Collection<StorylineId> storylines) {
			throw new UnsupportedOperationException("재료 조립은 스토리라인으로 정리를 찾지 않는다");
		}

		@Override
		public java.util.Set<StorylineId> summarizedMembers(UserId user) {
			throw new UnsupportedOperationException("재료 조립은 볼 수 있는 꼭대기를 읽지 않는다");
		}

	}

	/** 추적 이력 대역 — 기간 안 이력 행을 그대로 낸다 */
	private record Changes(List<StorylineSubscriptionChange> rows) implements StorylineSubscriptionDirectory {

		@Override
		public List<StorylineId> subscriptions(UserId user) {
			throw new UnsupportedOperationException("재료 조립은 추적 씨앗을 읽지 않는다");
		}

		@Override
		public List<StorylineSubscriptionChange> changes(UserId user, Instant from, Instant to) {
			return this.rows;
		}

	}

	/** 관심사 히스토리 대역 — at 의 둘째 · 셋째 기준 시각(시작 · 끝)의 점을 낸다 */
	private record History(InterestPoint start, InterestPoint end) implements InterestHistory {

		@Override
		public Optional<InterestTimeline> recent(UserId user, InterestHistorySpan span) {
			throw new UnsupportedOperationException("재료 조립은 최근 기간별 관심을 읽지 않는다");
		}

		@Override
		public Optional<List<InterestPoint>> at(UserId user, List<Instant> references) {
			if (!user.equals(USER)) {
				return Optional.empty();
			}
			assertThat(references).containsExactly(WEEK.start(), WEEK.start(), WEEK.end());
			return Optional.of(List.of(this.start, this.end));
		}

	}

	/** 활성 버전을 정해진 횟수만큼 다른 버전으로 내는 태그 체계 조회 */
	private record Skewed(TagSetDirectory delegate, AtomicInteger remaining, TagSetId elsewhere) implements TagSetDirectory {

		@Override
		public TagSetView activeTagSet() {
			TagSetView view = this.delegate.activeTagSet();
			if (this.remaining.get() > 0) {
				this.remaining.decrementAndGet();
				return new TagSetView(this.elsewhere, view.number(), view.topics(), view.regions(), view.format(),
						view.importance());
			}
			return view;
		}

		@Override
		public TagSetThresholds activeThresholds() {
			return this.delegate.activeThresholds();
		}

		@Override
		public TagSetView tagSet(TagSetId id) {
			return this.delegate.tagSet(id);
		}

		@Override
		public TagSetNames names(TagSetId id) {
			return this.delegate.names(id);
		}

	}

}
