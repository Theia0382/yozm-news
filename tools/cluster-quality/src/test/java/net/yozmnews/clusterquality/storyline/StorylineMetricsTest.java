package net.yozmnews.clusterquality.storyline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import net.yozmnews.clusterquality.storyline.Labels.BigMark;
import net.yozmnews.clusterquality.storyline.Sheet.SheetArticle;
import net.yozmnews.clusterquality.storyline.StorylineMetrics.BCubedEstimate;
import net.yozmnews.clusterquality.storyline.StorylineMetrics.BigScore;
import net.yozmnews.clusterquality.storyline.StorylineMetrics.MatchSummary;
import net.yozmnews.clusterquality.storyline.StorylineMetrics.Rate;
import net.yozmnews.clusterquality.storyline.StorylineMetrics.RelationScores;
import net.yozmnews.clusterquality.storyline.StorylineMetrics.View;
import net.yozmnews.clusterquality.storyline.Universe.Weighting;

/**
 * 스토리라인 품질 지표. 기대값은 고정물에서 손으로 셈한 리터럴이다 — 프로덕션 산식을 다시 부르지 않는다.
 *
 * <p>공통 고정물(원장): 사건 e1(기사 a1 · a2), e2(a3), e3(a4). 정답 G = {e1, e2}, e3 는 없음. 씨앗 e1 · e3. 시스템 S = {a1, a2,
 * a4}. 사건 가중 w: a1 · a2 = 0.5, a3 · a4 = 1.
 * <ul>
 * <li>a1: 정밀도 = (0.5·1 + 0.5·1 + 1·0) ÷ 2 = 0.5, 재현율 = (0.5 + 0.5 + 0) ÷ 2 = 0.5(a3 은 시스템 없음 군집)</li>
 * <li>a4: 정밀도 = (0 + 0 + 1·1) ÷ 2 = 0.5, 재현율 = 1</li>
 * <li>전체(사건 가중): P = (0.5·0.5 + 0.5·0.5 + 1·0.5) ÷ 2 = 0.5, R = (0.25 + 0.25 + 1) ÷ 2 = 0.75, F1 = 0.6</li>
 * </ul>
 * 기사 가중(w = 1): a1 · a2 정밀도 2/3 · 재현율 2/3, a4 정밀도 1/3 · 재현율 1 — P = 5/9, R = 7/9, F1 = 35/54.
 */
class StorylineMetricsTest {

	static final Instant START = Instant.parse("2026-11-01T00:00:00Z");

	/** 사건 → (기사, 시작 뒤 시간). */
	static Sheet sheetOf(Map<Long, List<Object[]>> events) {
		List<SheetArticle> articles = new ArrayList<>();
		events.forEach((event, members) -> members.forEach(member -> articles.add(new SheetArticle(event, (Long) member[0],
			START.plus((Duration) member[1]), List.of("동아"), "t"))));
		return new Sheet(articles);
	}

	static Object[] at(long article) {
		return new Object[] {article, Duration.ZERO};
	}

	static Object[] at(long article, Duration offset) {
		return new Object[] {article, offset};
	}

	static Labels labelsOf(Map<Long, Set<String>> written, Set<Relation> relations) {
		Set<String> names = new HashSet<>();
		written.values().forEach(names::addAll);
		relations.forEach(relation -> {
			names.add(relation.source());
			names.add(relation.target());
		});
		Map<String, String> named = new LinkedHashMap<>();
		names.forEach(name -> named.put(name, ""));
		return new Labels(written, Map.of(), named, relations, Set.of());
	}

	static final Universe LEDGER = Universe.of(sheetOf(new LinkedHashMap<>(Map.of(1L, List.of(at(11), at(12)),
		2L, List.<Object[]>of(at(13)), 3L, List.<Object[]>of(at(14))))));
	static final Map<Long, Set<String>> LEDGER_GOLD = Map.of(1L, Set.of("G"), 2L, Set.of("G"), 3L, Set.of());
	static final Map<String, Set<Long>> LEDGER_SYSTEM = Map.of("S", Set.of(11L, 12L, 14L));

	/** A ⊃ B. e1 · e2 는 B, e3 은 A 에 직접, e4 는 C, e5 · e6 은 없음. 기사는 사건마다 하나(10 + 사건). */
	static final Labels LAYERED;
	static final Universe LAYERED_UNIVERSE;

	static {
		Map<Long, Set<String>> written = new LinkedHashMap<>();
		written.put(1L, Set.of("B"));
		written.put(2L, Set.of("B"));
		written.put(3L, Set.of("A"));
		written.put(4L, Set.of("C"));
		written.put(5L, Set.of());
		written.put(6L, Set.of());
		LAYERED = labelsOf(written, Set.of(new Relation("A", "B", Relation.Kind.CONTAINS)));
		Map<Long, List<Object[]>> events = new LinkedHashMap<>();
		for (long event = 1; event <= 6; event++) {
			events.put(event, List.<Object[]>of(at(10 + event)));
		}
		LAYERED_UNIVERSE = Universe.of(sheetOf(events));
	}

	static final List<Long> SEEDS = List.of(1L, 3L);

	@Test
	void ledgerEventWeighting() {
		BCubedEstimate estimate = StorylineMetrics.extendedBCubed(LEDGER, LEDGER_GOLD, LEDGER_SYSTEM, SEEDS, Weighting.EVENT);
		assertThat(estimate.precision()).isCloseTo(0.5, within(1e-12));
		assertThat(estimate.recall()).isCloseTo(0.75, within(1e-12));
		assertThat(estimate.f1()).isCloseTo(0.6, within(1e-12));
	}

	@Test
	void ledgerArticleWeighting() {
		BCubedEstimate estimate = StorylineMetrics.extendedBCubed(LEDGER, LEDGER_GOLD, LEDGER_SYSTEM, SEEDS, Weighting.ARTICLE);
		assertThat(estimate.precision()).isCloseTo(5.0 / 9, within(1e-12));
		assertThat(estimate.recall()).isCloseTo(7.0 / 9, within(1e-12));
		assertThat(estimate.f1()).isCloseTo(35.0 / 54, within(1e-12));
	}

	@Test
	void unlabeledEventIsItsOwnNoneCluster() {
		// e3 의 줄이 없어도(라벨 파일에 없는 사건) 없음과 같다 — 대조: 결과가 위 원장과 같다
		BCubedEstimate estimate = StorylineMetrics.extendedBCubed(LEDGER, Map.of(1L, Set.of("G"), 2L, Set.of("G")),
			LEDGER_SYSTEM, SEEDS, Weighting.EVENT);
		assertThat(estimate.precision()).isCloseTo(0.5, within(1e-12));
		assertThat(estimate.recall()).isCloseTo(0.75, within(1e-12));
	}

	@Test
	void overlappingMembership() {
		// e1(a1) 은 G · H 둘, e2(a2) 는 G, e3(a3) 은 H. 씨앗 e1. 시스템 S1 = {a1, a2}, S2 = {a3}
		// a1 정밀도: a1 → min(1, 2) ÷ 1 = 1, a2 → min(1, 1) ÷ 1 = 1 — 1
		// a1 재현율: a1 → min(1, 2) ÷ 2 = 0.5, a2 → min(1, 1) ÷ 1 = 1, a3 → min(0, 1) ÷ 1 = 0 — 1.5 ÷ 3 = 0.5
		Universe universe = Universe.of(sheetOf(Map.of(1L, List.<Object[]>of(at(1)), 2L, List.<Object[]>of(at(2)),
			3L, List.<Object[]>of(at(3)))));
		BCubedEstimate estimate = StorylineMetrics.extendedBCubed(universe,
			Map.of(1L, Set.of("G", "H"), 2L, Set.of("G"), 3L, Set.of("H")),
			Map.of("S1", Set.of(1L, 2L), "S2", Set.of(3L)), List.of(1L), Weighting.EVENT);
		assertThat(estimate.precision()).isCloseTo(1.0, within(1e-12));
		assertThat(estimate.recall()).isCloseTo(0.5, within(1e-12));
		assertThat(estimate.f1()).isCloseTo(2.0 / 3, within(1e-12));
	}

	@Test
	void bootstrapIsReproducibleAndCollapsesOnOneSeed() {
		BCubedEstimate first = StorylineMetrics.extendedBCubed(LEDGER, LEDGER_GOLD, LEDGER_SYSTEM, SEEDS, Weighting.EVENT);
		assertThat(first).isEqualTo(StorylineMetrics.extendedBCubed(LEDGER, LEDGER_GOLD, LEDGER_SYSTEM, SEEDS, Weighting.EVENT));
		// 씨앗 둘의 재현율이 0.5 · 1 로 달라 구간이 벌어진다 — 아래 단언의 대조 leg
		assertThat(first.recallInterval().low()).isLessThan(first.recallInterval().high());
		// 씨앗 둘(재현율 0.5 · 1)을 복원 추출하면 표본 재현율은 0.5 · 0.75 · 1(확률 1/4 · 1/2 · 1/4) — 양 끝 2.5% 는 두 끝값
		assertThat(first.recallInterval()).isEqualTo(new StorylineMetrics.Interval(0.5, 1.0));
		BCubedEstimate single = StorylineMetrics.extendedBCubed(LEDGER, LEDGER_GOLD, LEDGER_SYSTEM, List.of(3L), Weighting.EVENT);
		assertThat(List.of(single.precision(), single.recall())).containsExactly(0.5, 1.0);
		assertThat(single.precisionInterval()).isEqualTo(new StorylineMetrics.Interval(0.5, 0.5));
		assertThat(single.recallInterval()).isEqualTo(new StorylineMetrics.Interval(1.0, 1.0));
	}

	@Test
	void intervalIsThe2And97Percentiles() {
		// 0 ~ 40 의 선형 보간 백분위: 2.5% → 40 × 0.025 = 1, 97.5% → 40 × 0.975 = 39
		List<Double> values = new ArrayList<>();
		for (int value = 0; value <= 40; value++) {
			values.add((double) value);
		}
		assertThat(StorylineMetrics.interval(values)).isEqualTo(new StorylineMetrics.Interval(1.0, 39.0));
	}

	@Test
	void threeViews() {
		assertThat(StorylineMetrics.goldView(LAYERED, View.ALL)).isEqualTo(Map.of(1L, Set.of("A", "B"), 2L, Set.of("A", "B"),
			3L, Set.of("A"), 4L, Set.of("C"), 5L, Set.of(), 6L, Set.of()));
		assertThat(StorylineMetrics.goldView(LAYERED, View.TOP)).isEqualTo(Map.of(1L, Set.of("A"), 2L, Set.of("A"),
			3L, Set.of("A"), 4L, Set.of("C"), 5L, Set.of(), 6L, Set.of()));
		// 상위에만 직접 든 e3 은 그 상위가 말단 소속이다
		assertThat(StorylineMetrics.goldView(LAYERED, View.LEAF)).isEqualTo(Map.of(1L, Set.of("B"), 2L, Set.of("B"),
			3L, Set.of("A"), 4L, Set.of("C"), 5L, Set.of(), 6L, Set.of()));
	}

	/** P ⊃ Q ⊃ R, P ⊃ T. 직접 가진 기사: P = {1}, Q = {2}, R = {3}, T = {4, 2}(기사 2 는 Q 와 T 에 직접), U = {5}. */
	static final Map<String, Set<Long>> DIRECT = Map.of("P", Set.of(1L), "Q", Set.of(2L), "R", Set.of(3L), "T", Set.of(4L, 2L),
		"U", Set.of(5L));
	static final List<Relation> CONTAINS = List.of(new Relation("P", "Q", Relation.Kind.CONTAINS),
		new Relation("Q", "R", Relation.Kind.CONTAINS), new Relation("P", "T", Relation.Kind.CONTAINS),
		new Relation("U", "P", Relation.Kind.FOLLOWS));

	@Test
	void aChildsArticlesAreInEveryAncestor() {
		assertThat(StorylineMetrics.systemView(DIRECT, CONTAINS, View.ALL)).isEqualTo(Map.of("P", Set.of(1L, 2L, 3L, 4L),
			"Q", Set.of(2L, 3L), "R", Set.of(3L), "T", Set.of(4L, 2L), "U", Set.of(5L)));
	}

	@Test
	void topKeepsOnlyTheStorylinesWithoutAParent() {
		// 하위는 기사가 남지 않아 빠진다. 이어짐(U → P)은 닫지 않는다
		assertThat(StorylineMetrics.systemView(DIRECT, CONTAINS, View.TOP)).isEqualTo(Map.of("P", Set.of(1L, 2L, 3L, 4L),
			"U", Set.of(5L)));
	}

	@Test
	void leafKeepsEachArticleInItsNarrowestStorylines() {
		// 기사 1 은 P 에만 직접이라 P 가 말단 소속이다. 기사 2 는 Q · T 둘이 말단이다
		assertThat(StorylineMetrics.systemView(DIRECT, CONTAINS, View.LEAF)).isEqualTo(Map.of("P", Set.of(1L), "Q", Set.of(2L),
			"R", Set.of(3L), "T", Set.of(4L, 2L), "U", Set.of(5L)));
	}

	@Test
	void aChildWithTwoParentsIsInBoth() {
		assertThat(StorylineMetrics.systemView(Map.of("A", Set.of(1L), "B", Set.of(2L), "C", Set.of(3L)),
			List.of(new Relation("A", "C", Relation.Kind.CONTAINS), new Relation("B", "C", Relation.Kind.CONTAINS)), View.ALL))
			.isEqualTo(Map.of("A", Set.of(1L, 3L), "B", Set.of(2L, 3L), "C", Set.of(3L)));
	}

	@Test
	void aResultWithoutContainmentIsTheSameInEveryView() {
		Map<String, Set<Long>> direct = Map.of("S", Set.of(11L, 12L), "T", Set.of(12L, 14L));
		for (View view : View.values()) {
			assertThat(StorylineMetrics.systemView(direct, List.of(new Relation("S", "T", Relation.Kind.FOLLOWS)), view))
				.as(view.name()).isEqualTo(direct);
		}
	}

	String match(long... articles) {
		Set<Long> system = new HashSet<>();
		for (long article : articles) {
			system.add(article);
		}
		return StorylineMetrics.matchSystem(LAYERED_UNIVERSE, StorylineMetrics.goldView(LAYERED, View.ALL),
			Map.of("S", system)).get("S");
	}

	@Test
	void jaccardPrefersTheNarrowerStoryline() {
		// S = {e1, e2}: B 자카드 2/2 = 1, A 자카드 2/3 — B. 겹침만 보면 A · B 가 같다
		assertThat(match(11, 12)).isEqualTo("B");
	}

	@Test
	void floorIsInclusive() {
		// S = {e3, e4}: A 자카드 1/4, C 자카드 1/2 — C, 겹침 ÷ S = 1/2 = 하한
		assertThat(match(13, 14)).isEqualTo("C");
		// S = {e4, e5, e6}: C 자카드 1/3, 겹침 ÷ S = 1/3 < 하한 — 대응 없음
		assertThat(match(14, 15, 16)).isNull();
	}

	@Test
	void matchesCountOnlySeedStorylines() {
		// 씨앗 e1 — 모든 층 보기의 씨앗 스토리라인은 A · B. C 는 정의돼 있어도 씨앗 스토리라인이 아니다
		// B: S1 = {e1, e2} 겹침 2 — P 1 · R 1. A({e1, e2, e3}): S1 겹침 2 — P 1 · R 2/3 · F1 0.8
		MatchSummary summary = StorylineMetrics.storylineMatches(LAYERED_UNIVERSE, StorylineMetrics.goldView(LAYERED, View.ALL),
			Map.of("S1", Set.of(11L, 12L), "S2", Set.of(14L)), List.of(1L), Weighting.EVENT);
		assertThat(summary.scores().stream().map(score -> score.storyline() + ":" + score.system()))
			.containsExactly("A:S1", "B:S1");
		double[] mean = summary.mean();
		assertThat(mean[0]).isCloseTo(1.0, within(1e-12));
		assertThat(mean[1]).isCloseTo(5.0 / 6, within(1e-12));
		assertThat(mean[2]).isCloseTo(0.9, within(1e-12));
		assertThat(summary.minimum()[2]).isCloseTo(0.8, within(1e-12));
	}

	@Test
	void storylineWithoutOverlapScoresZero() {
		MatchSummary summary = StorylineMetrics.storylineMatches(LAYERED_UNIVERSE, StorylineMetrics.goldView(LAYERED, View.ALL),
			Map.of("S", Set.of(15L)), List.of(4L), Weighting.EVENT);
		assertThat(summary.scores()).containsExactly(new StorylineMetrics.MatchScore("C", null, 0.0, 0.0, 0.0));
	}

	@Test
	void exactTiesPickTheEarlierLabel() {
		// 정답 X = 사건 1 · 2 · 3(사건 기사 수 2 · 3 · 6), Y = 사건 4 · 5(기사 수 2 · 2)와 사건 6(기사 하나). 두 정답의 무게는 모두 3 이다
		// 시스템 S 는 사건 1 ~ 5 의 첫 기사만 갖는다 — S 무게 = 1/2 + 1/3 + 1/6 + 1/2 + 1/2 = 2
		// 겹침 X = 1/2 + 1/3 + 1/6 = 1, 겹침 Y = 1/2 + 1/2 = 1 이고 합집합은 둘 다 2 + 3 - 1 = 4 라 자카드가 1/4 로 같다 — 표지 순 앞 X
		// double 로는 1/2 + 1/3 + 1/6 을 이 순서로 더하면 0.9999999999999999 라 두 자카드가 갈려 Y 를 고를 수 있다
		assertThat(0.5 + 1.0 / 3 + 1.0 / 6).isEqualTo(0.9999999999999999);
		assertThat(0.5 + 0.5).isEqualTo(1.0);
		Map<Long, List<Object[]>> events = new LinkedHashMap<>();
		events.put(1L, List.of(at(101), at(201)));
		events.put(2L, List.of(at(102), at(202), at(302)));
		events.put(3L, List.of(at(103), at(203), at(303), at(403), at(503), at(603)));
		events.put(4L, List.of(at(104), at(204)));
		events.put(5L, List.of(at(105), at(205)));
		events.put(6L, List.<Object[]>of(at(106)));
		Universe universe = Universe.of(sheetOf(events));
		Map<Long, Set<String>> gold = Map.of(1L, Set.of("X"), 2L, Set.of("X"), 3L, Set.of("X"), 4L, Set.of("Y"),
			5L, Set.of("Y"), 6L, Set.of("Y"));
		Map<String, Set<Long>> system = Map.of("S", Set.of(101L, 102L, 103L, 104L, 105L));
		// 겹침 ÷ S 무게 = 1/2 — 하한(포함)에 걸려 대응한다
		assertThat(StorylineMetrics.matchSystem(universe, gold, system)).containsExactly(Map.entry("S", "X"));
		// 정답 스토리라인별 대응도 같다 — 겹침이 같은 두 시스템이면 표지 순 앞
		MatchSummary summary = StorylineMetrics.storylineMatches(universe, gold, Map.of("A", Set.of(101L, 102L, 103L),
			"B", Set.of(104L, 105L, 106L)), List.of(1L), Weighting.EVENT);
		// X 의 대응은 A(겹침 1, B 는 0) — 대조 leg
		assertThat(summary.scores().stream().map(StorylineMetrics.MatchScore::system)).containsExactly("A");
		MatchSummary tied = StorylineMetrics.storylineMatches(universe, Map.of(1L, Set.of("Z"), 2L, Set.of("Z"), 3L, Set.of("Z"),
			4L, Set.of("Z"), 5L, Set.of("Z")), Map.of("A", Set.of(101L, 102L, 103L), "B", Set.of(104L, 105L)), List.of(1L),
			Weighting.EVENT);
		// Z 와 A 의 겹침은 1/2 + 1/3 + 1/6, B 의 겹침은 1/2 + 1/2 — 같으니 표지 순 앞 A
		assertThat(tied.scores().stream().map(StorylineMetrics.MatchScore::system)).containsExactly("A");
	}

	@Test
	void farPairsAreBetweenEvents() {
		// 모두 G. f1 = b1(0일) · b5(6일), f2 = b2(5일), f3 = b3(4일 23시간), f4 = b4(10일). 씨앗 f1. 시스템 S = {b1, b5, b2}
		// 쌍: b1–b2(5일 — 포함, 함께) · b1–b4(10일, 따로). b1–b3 은 5일 미만, b1–b5 는 같은 사건, b5 의 쌍은 모두 5일 미만
		// 사건 가중: b1 0.5, b2 · b4 1 — 0.5 ÷ (0.5 + 0.5) = 0.5
		Map<Long, List<Object[]>> events = new LinkedHashMap<>();
		events.put(1L, List.of(at(1, Duration.ZERO), at(5, Duration.ofDays(6))));
		events.put(2L, List.<Object[]>of(at(2, Duration.ofDays(5))));
		events.put(3L, List.<Object[]>of(at(3, Duration.ofDays(4).plusHours(23))));
		events.put(4L, List.<Object[]>of(at(4, Duration.ofDays(10))));
		Universe universe = Universe.of(sheetOf(events));
		Map<Long, Set<String>> gold = Map.of(1L, Set.of("G"), 2L, Set.of("G"), 3L, Set.of("G"), 4L, Set.of("G"));
		Rate rate = StorylineMetrics.farPairRecall(universe, gold, Map.of("S", Set.of(1L, 5L, 2L)), List.of(1L), Weighting.EVENT);
		assertThat(rate.pairs()).isEqualTo(2);
		assertThat(rate.rate()).isCloseTo(0.5, within(1e-12));
	}

	@Test
	void noFarPair() {
		Rate rate = StorylineMetrics.farPairRecall(LEDGER, LEDGER_GOLD, LEDGER_SYSTEM, SEEDS, Weighting.EVENT);
		assertThat(rate).isEqualTo(new Rate(null, 0));
	}

	static final Map<String, String> MAPPING = Map.of("S1", "B", "S2", "C", "S3", "A");
	static final Set<Relation> GOLD_RELATIONS = Set.of(new Relation("A", "B", Relation.Kind.CONTAINS),
		new Relation("B", "C", Relation.Kind.FOLLOWS));

	static Map<String, String> mappingWithS4() {
		Map<String, String> mapping = new LinkedHashMap<>(MAPPING);
		mapping.put("S4", "B");
		return mapping;
	}

	@Test
	void relations() {
		RelationScores scores = StorylineMetrics.relationScores(GOLD_RELATIONS, List.of(
			new Relation("S3", "S1", Relation.Kind.CONTAINS),   // 맞음
			new Relation("S1", "S2", Relation.Kind.CONTAINS),   // 종류가 틀림
			new Relation("S1", "S9", Relation.Kind.FOLLOWS)),   // S9 대응 없음 — 뺀다
			MAPPING);
		assertThat(List.<Object>of(scores.judged(), scores.correct(), scores.unmapped(), scores.precision()))
			.containsExactly(2, 1, 1, 0.5);
		assertThat(List.<Object>of(scores.gold(), scores.found(), scores.recall())).containsExactly(2, 1, 0.5);
	}

	@Test
	void relationBetweenTwoPartsOfOneGoldStorylineIsLeftOut() {
		// S1 · S4 가 모두 정답 B 에 대응된다 — 그 사이의 포함은 맞는지 가를 정답이 없어 판정에서 뺀다
		RelationScores scores = StorylineMetrics.relationScores(GOLD_RELATIONS, List.of(
			new Relation("S1", "S4", Relation.Kind.CONTAINS),   // 같은 정답 — 뺀다
			new Relation("S3", "S4", Relation.Kind.CONTAINS)),  // A ⊃ B — 맞음
			mappingWithS4());
		assertThat(List.<Object>of(scores.judged(), scores.correct(), scores.precision())).containsExactly(1, 1, 1.0);
		assertThat(List.<Object>of(scores.gold(), scores.found(), scores.recall())).containsExactly(2, 1, 0.5);
	}

	@Test
	void relationsLeftOutAreCounted() {
		RelationScores scores = StorylineMetrics.relationScores(GOLD_RELATIONS, List.of(
			new Relation("S1", "S4", Relation.Kind.CONTAINS), new Relation("S4", "S1", Relation.Kind.FOLLOWS),
			new Relation("S1", "S9", Relation.Kind.FOLLOWS)), mappingWithS4());
		assertThat(List.of(scores.sameGold(), scores.unmapped(), scores.judged())).containsExactly(2, 1, 0);
		assertThat(scores.precision()).isNull();
	}

	@Test
	void resultWithoutRelations() {
		RelationScores scores = StorylineMetrics.relationScores(GOLD_RELATIONS, List.of(), MAPPING);
		assertThat(scores.judged()).isZero();
		assertThat(scores.precision()).isNull();
		assertThat(scores.recall()).isEqualTo(0.0);
	}

	static final LocalDate FOURTH = LocalDate.of(2026, 11, 4);
	static final LocalDate FIFTH = LocalDate.of(2026, 11, 5);

	@Test
	void bigPrecision() {
		BigScore score = StorylineMetrics.bigPrecision(List.of(FOURTH, FIFTH), Set.of(new BigMark("A", FOURTH)), List.of(
			new BigMark("S3", FOURTH),                       // A — 맞음
			new BigMark("S1", FOURTH),                       // B — 틀림
			new BigMark("S9", FIFTH),                        // 대응 없음 — 틀림
			new BigMark("S3", LocalDate.of(2026, 11, 6))),   // 표본 밖 — 뺀다
			MAPPING);
		assertThat(List.of(score.judged(), score.correct(), score.outside())).containsExactly(3, 1, 1);
		assertThat(score.precision()).isCloseTo(1.0 / 3, within(1e-12));
		// 95% Wilson 구간 1/3 — 산식을 따로 셈한 값
		assertThat(score.low()).isCloseTo(0.061492, within(1e-6));
		assertThat(score.high()).isCloseTo(0.79234, within(1e-6));
	}

	@Test
	void bigRecallCountsEachGoldMarkOnce() {
		Set<BigMark> gold = Set.of(new BigMark("A", FOURTH), new BigMark("A", FIFTH), new BigMark("B", FOURTH),
			new BigMark("C", FIFTH));
		BigScore score = StorylineMetrics.bigPrecision(List.of(FOURTH, FIFTH), gold, List.of(
			new BigMark("S1", FOURTH),    // A — 맞음
			new BigMark("S2", FOURTH),    // A — 맞음, 같은 정답 큰 표시라 찾은 수는 그대로
			new BigMark("S3", FOURTH)),   // 대응 없음 — 틀림
			Map.of("S1", "A", "S2", "A"));
		assertThat(List.of(score.judged(), score.correct(), score.found(), score.gold())).containsExactly(3, 2, 1, 4);
		assertThat(score.recall()).isEqualTo(0.25);
		assertThat(score.byDay().get(FOURTH)).containsExactly(3, 2);
		assertThat(score.byDay().get(FIFTH)).containsExactly(0, 2);
	}

	@Test
	void bigRecallWithoutSystemMarksInTheSampleIsZero() {
		BigScore score = StorylineMetrics.bigPrecision(List.of(FOURTH), Set.of(new BigMark("A", FOURTH)),
			List.of(new BigMark("S3", LocalDate.of(2026, 11, 6))), MAPPING);
		assertThat(List.of(score.judged(), score.outside())).containsExactly(0, 1);
		assertThat(score.precision()).isNull();
		assertThat(List.of(score.found(), score.gold())).containsExactly(0, 1);
		assertThat(score.recall()).isEqualTo(0.0);
		assertThat(score.byDay().get(FOURTH)).containsExactly(0, 1);
	}

	@Test
	void bigWithoutGoldMarksIsNotMeasured() {
		assertThat(StorylineMetrics.bigPrecision(List.of(FOURTH), Set.of(), List.of(new BigMark("S3", FOURTH)), MAPPING)).isNull();
	}

	@Test
	void articlesOutsideTheSheetAreDroppedAndCounted() {
		StorylineMetrics.OnSheet onSheet = StorylineMetrics.systemOnSheet(LEDGER, Map.of("S", Set.of(11L, 99L),
			"T", Set.of(98L, 99L)));
		assertThat(onSheet.storylines()).isEqualTo(Map.of("S", Set.of(11L)));
		assertThat(onSheet.outside()).isEqualTo(2);
	}

	@Test
	void sameDumpResultEqualsEventLevelCount() {
		// 같은 덤프 결과(사건 e1 · e3 을 기사로 펼친 S)는 원장의 사건 단위 셈과 같은 값 — 원장 대조 줄
		StorylineMetrics.OnSheet onSheet = StorylineMetrics.systemOnSheet(LEDGER, Map.of("S", Set.of(11L, 12L, 14L)));
		BCubedEstimate estimate = StorylineMetrics.extendedBCubed(LEDGER, LEDGER_GOLD, onSheet.storylines(), SEEDS,
			Weighting.EVENT);
		assertThat(estimate.precision()).isCloseTo((0.5 + 0.5) / 2, within(1e-12));
		assertThat(estimate.recall()).isCloseTo((0.5 + 1.0) / 2, within(1e-12));
	}
}
