package net.yozmnews.clusterquality.storyline;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import net.yozmnews.clusterquality.common.CodePoints;
import net.yozmnews.clusterquality.common.PythonRandom;
import net.yozmnews.clusterquality.common.Statistics;
import net.yozmnews.clusterquality.common.Wilson;
import net.yozmnews.clusterquality.storyline.Universe.Weighting;

/**
 * 스토리라인 품질 지표 — 겹치는 군집(확장 B-cubed · 정답 스토리라인별 대응 · 먼 쌍 재현율), 관계, 큰 판정 정밀도 · 재현율.
 *
 * <p>정의의 정본은 이 클래스다(운영 안내가 문장으로 설명한다). 항목은 시트의 기사이고, 정답은 고정 덤프의 사건에 붙인 라벨을
 * 그 사건의 시트 기사로 펼친 것이다. 시스템 결과는 결과 파일로 받기만 한다 — 잇기 규칙을 계산하지 않는다. 결과 파일의
 * 스토리라인은 직접 가진 기사이고, 정답과 같은 규칙으로 CONTAINS 를 따라 위로 닫아 보기마다 좁힌다.
 *
 * <p>대응을 고르는 무게 비교(가장 큰 겹침 · 자카드 · 대응 하한)는 정확한 분수로 하고, 그 밖의 합은 기사 ID 순으로 돌아
 * 결과가 집합을 도는 순서에 기대지 않게 한다.
 */
public final class StorylineMetrics {

	/** 먼 쌍의 발행 시각 차 하한(일, 포함) — 측정 전 목표. */
	public static final int FAR_PAIR_DAYS = 5;

	/** 대응의 하한 — 시스템 스토리라인 무게 가운데 정답과 겹치는 몫(포함). 측정 전 목표. */
	static final Fraction MATCH_FLOOR = Fraction.of(1, 2);

	/** 부트스트랩 횟수. */
	public static final int BOOTSTRAP_ROUNDS = 1000;

	/** 씨앗 사건 단위 부트스트랩의 씨앗 — 고정해 다시 돌려도 같은 구간이 나온다. */
	public static final long BOOTSTRAP_SEED = 20261111;

	private StorylineMetrics() {
	}

	/** 층 보기. */
	public enum View {
		/** 적은 표지와 CONTAINS 상위 전부(위로 닫힘). */
		ALL,
		/** 위로 닫은 집합에서 상위가 그 집합에 없는 표지. */
		TOP,
		/** 위로 닫은 집합에서 하위가 그 집합에 없는 표지 — 사건마다 가장 좁은 소속. */
		LEAF
	}

	/**
	 * 대응의 하한을 기록에 남기는 값.
	 *
	 * @return 0.5
	 */
	public static double matchFloor() {
		return MATCH_FLOOR.toDouble();
	}

	/**
	 * 결과의 스토리라인을 시트 기사로 좁힌 것과 시트 밖 기사 수.
	 *
	 * @param storylines 좁힌 스토리라인(남는 기사가 없는 것은 뺀다)
	 * @param outside 시트 밖 기사(기간 밖 · 배정 안 됨) 수
	 */
	public record OnSheet(Map<String, Set<Long>> storylines, int outside) {
	}

	/**
	 * 결과의 스토리라인을 시트 기사로 좁힌다.
	 *
	 * @param universe 계산 범위
	 * @param storylines 스토리라인 → 기사
	 * @return 좁힌 스토리라인과 시트 밖 기사 수
	 */
	public static OnSheet systemOnSheet(Universe universe, Map<String, Set<Long>> storylines) {
		Map<String, Set<Long>> narrowed = new LinkedHashMap<>();
		Set<Long> outside = new HashSet<>();
		storylines.forEach((storyline, articles) -> {
			Set<Long> kept = new HashSet<>();
			for (long article : articles) {
				if (universe.eventOf().containsKey(article)) {
					kept.add(article);
				}
				else {
					outside.add(article);
				}
			}
			if (!kept.isEmpty()) {
				narrowed.put(storyline, Set.copyOf(kept));
			}
		});
		return new OnSheet(narrowed, outside.size());
	}

	/**
	 * 사건 → 그 보기의 정답 표지. 라벨 파일에 줄이 있는 사건만(없음이면 빈 집합).
	 *
	 * @param labels 라벨
	 * @param view 보기
	 * @return 사건 → 표지
	 */
	public static Map<Long, Set<String>> goldView(Labels labels, View view) {
		return viewOf(labels.written(), labels.relations(), view);
	}

	/**
	 * 결과의 스토리라인(직접 가진 기사)을 그 보기의 스토리라인 → 기사로. 기사가 직접 든 스토리라인을 CONTAINS 를 따라 위로
	 * 닫고 정답과 같은 규칙으로 좁힌다 — 하위의 기사는 상위에도 든다. 그 보기에서 기사가 남지 않는 스토리라인은 뺀다.
	 *
	 * @param storylines 스토리라인 → 직접 가진 기사
	 * @param relations 결과의 관계
	 * @param view 보기
	 * @return 스토리라인 → 기사(입력 순서)
	 */
	public static Map<String, Set<Long>> systemView(Map<String, Set<Long>> storylines, Collection<Relation> relations,
		View view) {
		Map<Long, Set<String>> direct = new LinkedHashMap<>();
		storylines.forEach((storyline, articles) -> articles.forEach(
			article -> direct.computeIfAbsent(article, key -> new HashSet<>()).add(storyline)));
		Map<String, Set<Long>> members = new HashMap<>();
		viewOf(direct, relations, view).forEach((article, chosen) -> chosen.forEach(
			storyline -> members.computeIfAbsent(storyline, key -> new HashSet<>()).add(article)));
		Map<String, Set<Long>> result = new LinkedHashMap<>();
		for (String storyline : storylines.keySet()) {
			Set<Long> found = members.get(storyline);
			if (found != null && !found.isEmpty()) {
				result.put(storyline, Set.copyOf(found));
			}
		}
		return result;
	}

	/**
	 * 항목 → 그 보기의 표지 — 정답(사건 → 정답 표지)과 시스템(기사 → 스토리라인)이 함께 쓰는 정본.
	 *
	 * @param <K> 항목 꼴
	 * @param written 항목 → 적은 표지
	 * @param relations 관계
	 * @param view 보기
	 * @return 항목 → 표지(입력 순서)
	 */
	static <K> Map<K, Set<String>> viewOf(Map<K, ? extends Collection<String>> written, Collection<Relation> relations,
		View view) {
		Map<String, Set<String>> parents = Relation.parents(relations);
		Map<String, Set<String>> children = new HashMap<>();
		parents.forEach((label, above) -> above.forEach(
			parent -> children.computeIfAbsent(parent, key -> new HashSet<>()).add(label)));
		Map<K, Set<String>> result = new LinkedHashMap<>();
		written.forEach((item, labels) -> {
			Set<String> closed = Relation.closeUpward(labels, parents);
			Set<String> chosen = switch (view) {
				case ALL -> closed;
				case TOP -> filter(closed, label -> disjoint(parents.get(label), closed));
				case LEAF -> filter(closed, label -> disjoint(children.get(label), closed));
			};
			result.put(item, chosen);
		});
		return result;
	}

	private static Set<String> filter(Set<String> labels, java.util.function.Predicate<String> keep) {
		Set<String> kept = new HashSet<>();
		labels.stream().filter(keep).forEach(kept::add);
		return Set.copyOf(kept);
	}

	private static boolean disjoint(Set<String> some, Set<String> closed) {
		return some == null || some.stream().noneMatch(closed::contains);
	}

	/**
	 * 정밀도 · 재현율 · F1 과 그 구간.
	 *
	 * @param low 2.5 백분위
	 * @param high 97.5 백분위
	 */
	public record Interval(double low, double high) {
	}

	/**
	 * 확장 B-cubed — 씨앗 사건의 기사 평균. 구간은 씨앗 사건 단위 부트스트랩의 2.5 · 97.5 백분위.
	 *
	 * @param precision 정밀도
	 * @param recall 재현율
	 * @param f1 F1
	 * @param precisionInterval 정밀도 구간
	 * @param recallInterval 재현율 구간
	 * @param f1Interval F1 구간
	 */
	public record BCubedEstimate(double precision, double recall, double f1, Interval precisionInterval,
		Interval recallInterval, Interval f1Interval) {
	}

	/**
	 * Amigó 외(2009)의 확장 B-cubed. 정답 · 시스템 표지가 없는 기사는 그 덤프 사건 하나의 "없음" 군집에 든다.
	 *
	 * @param universe 계산 범위
	 * @param gold 사건 → 정답 표지
	 * @param system 스토리라인 → 기사
	 * @param seeds 씨앗 사건(겹치면 앞의 것만)
	 * @param weighting 무게
	 * @return 지표와 구간
	 * @throws IllegalArgumentException 씨앗 사건이 없다
	 */
	public static BCubedEstimate extendedBCubed(Universe universe, Map<Long, Set<String>> gold,
		Map<String, Set<Long>> system, Collection<Long> seeds, Weighting weighting) {
		Map<Long, Set<String>> labelsOf = goldTokens(universe, gold);
		Map<Long, Set<String>> clustersOf = systemTokens(universe, system);
		Map<String, Set<Long>> goldMembers = members(labelsOf);
		Map<String, Set<Long>> systemMembers = members(clustersOf);
		Map<Long, double[]> sums = new LinkedHashMap<>();
		for (long event : new LinkedHashSet<>(seeds)) {
			double precisionSum = 0.0;
			double recallSum = 0.0;
			double weightSum = 0.0;
			for (long article : universe.articlesOf().get(event)) {
				double weight = universe.weight(article, weighting);
				double precision = itemScore(article, clustersOf, labelsOf, systemMembers, universe, weighting);
				double recall = itemScore(article, labelsOf, clustersOf, goldMembers, universe, weighting);
				precisionSum += weight * precision;
				recallSum += weight * recall;
				weightSum += weight;
			}
			sums.put(event, new double[] {precisionSum, recallSum, weightSum});
		}
		if (sums.isEmpty()) {
			throw new IllegalArgumentException("씨앗 사건이 없다");
		}
		double[] whole = ratio(sums.values());
		List<Long> events = new ArrayList<>(sums.keySet());
		PythonRandom random = new PythonRandom(BOOTSTRAP_SEED);
		List<Double> precisions = new ArrayList<>(BOOTSTRAP_ROUNDS);
		List<Double> recalls = new ArrayList<>(BOOTSTRAP_ROUNDS);
		List<Double> f1s = new ArrayList<>(BOOTSTRAP_ROUNDS);
		for (int round = 0; round < BOOTSTRAP_ROUNDS; round++) {
			List<double[]> drawn = new ArrayList<>(events.size());
			random.choices(events, events.size()).forEach(event -> drawn.add(sums.get(event)));
			double[] value = ratio(drawn);
			precisions.add(value[0]);
			recalls.add(value[1]);
			f1s.add(f1(value[0], value[1]));
		}
		return new BCubedEstimate(whole[0], whole[1], f1(whole[0], whole[1]), interval(precisions), interval(recalls),
			interval(f1s));
	}

	/**
	 * 정답 스토리라인 하나의 대응.
	 *
	 * @param storyline 정답 표지
	 * @param system 겹침이 가장 큰 시스템 스토리라인 — 없으면 {@code null}
	 * @param precision 정밀도
	 * @param recall 재현율
	 * @param f1 F1
	 */
	public record MatchScore(String storyline, String system, double precision, double recall, double f1) {
	}

	/**
	 * 정답 스토리라인별 대응 — 대상은 씨앗 스토리라인(그 보기에서 씨앗 사건의 정답 표지).
	 *
	 * @param scores 표지 순의 대응
	 */
	public record MatchSummary(List<MatchScore> scores) {

		/**
		 * 흐름마다 같은 무게의 평균.
		 *
		 * @return {@code [정밀도, 재현율, F1]} — 대상이 없으면 {@code null}
		 */
		public double[] mean() {
			if (scores.isEmpty()) {
				return null;
			}
			return new double[] {Statistics.fmean(scores.stream().map(MatchScore::precision).toList()),
				Statistics.fmean(scores.stream().map(MatchScore::recall).toList()),
				Statistics.fmean(scores.stream().map(MatchScore::f1).toList())};
		}

		/**
		 * 가장 낮은 값.
		 *
		 * @return {@code [정밀도, 재현율, F1]} — 대상이 없으면 {@code null}
		 */
		public double[] minimum() {
			if (scores.isEmpty()) {
				return null;
			}
			return new double[] {scores.stream().mapToDouble(MatchScore::precision).min().orElseThrow(),
				scores.stream().mapToDouble(MatchScore::recall).min().orElseThrow(),
				scores.stream().mapToDouble(MatchScore::f1).min().orElseThrow()};
		}
	}

	/**
	 * 씨앗 스토리라인 — 그 보기에서 씨앗 사건의 정답 표지(없음 제외), 표지 순.
	 *
	 * @param gold 사건 → 정답 표지
	 * @param seeds 씨앗 사건
	 * @return 표지들
	 */
	public static List<String> seedStorylines(Map<Long, Set<String>> gold, Collection<Long> seeds) {
		Set<String> labels = new TreeSet<>(CodePoints.ORDER);
		seeds.forEach(event -> labels.addAll(gold.getOrDefault(event, Set.of())));
		return List.copyOf(labels);
	}

	/**
	 * 씨앗 스토리라인 G 마다 무게 |S∩G| 가 가장 큰 시스템 S(같으면 표지 순 앞)로 정밀도 |S∩G| ÷ |S| · 재현율 |S∩G| ÷ |G|.
	 * 겹치는 S 가 없으면 셋 다 0.
	 *
	 * @param universe 계산 범위
	 * @param gold 사건 → 정답 표지
	 * @param system 스토리라인 → 기사
	 * @param seeds 씨앗 사건
	 * @param weighting 무게
	 * @return 대응
	 */
	public static MatchSummary storylineMatches(Universe universe, Map<Long, Set<String>> gold,
		Map<String, Set<Long>> system, Collection<Long> seeds, Weighting weighting) {
		Map<String, Set<Long>> members = goldArticles(universe, gold);
		List<String> candidates = system.keySet().stream().sorted(CodePoints.ORDER).toList();
		List<MatchScore> scores = new ArrayList<>();
		for (String storyline : seedStorylines(gold, seeds)) {
			Set<Long> target = members.get(storyline);
			String best = null;
			Fraction overlap = Fraction.ZERO;
			for (String candidate : candidates) {
				Fraction common = universe.exactWeight(intersection(system.get(candidate), target), weighting);
				if (common.compareTo(overlap) > 0) {
					best = candidate;
					overlap = common;
				}
			}
			if (best == null) {
				scores.add(new MatchScore(storyline, null, 0.0, 0.0, 0.0));
				continue;
			}
			double precision = overlap.dividedBy(universe.exactWeight(system.get(best), weighting)).toDouble();
			double recall = overlap.dividedBy(universe.exactWeight(target, weighting)).toDouble();
			scores.add(new MatchScore(storyline, best, precision, recall, f1(precision, recall)));
		}
		return new MatchSummary(List.copyOf(scores));
	}

	/**
	 * 쌍 비율.
	 *
	 * @param rate 비율 — 쌍이 없으면 {@code null}
	 * @param pairs 쌍 수
	 */
	public record Rate(Double rate, int pairs) {
	}

	/**
	 * 씨앗 기사 a 와 정답 표지를 함께하는 다른 덤프 사건의 기사 a′ 가운데 발행 시각 차가 {@value #FAR_PAIR_DAYS}일 이상인
	 * 쌍에서, 시스템이 함께 둔(스토리라인을 함께하는) 쌍의 비율(w(a)·w(a′) 가중).
	 *
	 * @param universe 계산 범위
	 * @param gold 사건 → 정답 표지
	 * @param system 스토리라인 → 기사
	 * @param seeds 씨앗 사건
	 * @param weighting 무게
	 * @return 비율과 쌍 수
	 */
	public static Rate farPairRecall(Universe universe, Map<Long, Set<String>> gold, Map<String, Set<Long>> system,
		Collection<Long> seeds, Weighting weighting) {
		Map<Long, Set<String>> labelsOf = goldTokens(universe, gold);
		Map<Long, Set<String>> clustersOf = systemTokens(universe, system);
		Map<String, Set<Long>> goldMembers = members(labelsOf);
		Duration gap = Duration.ofDays(FAR_PAIR_DAYS);
		double together = 0.0;
		double total = 0.0;
		int pairs = 0;
		for (long event : new LinkedHashSet<>(seeds)) {
			for (long article : universe.articlesOf().get(event)) {
				for (long other : partners(article, labelsOf, goldMembers)) {
					if (universe.eventOf().get(other) == event) {
						continue;
					}
					if (Duration.between(universe.published().get(article), universe.published().get(other)).abs()
						.compareTo(gap) < 0) {
						continue;
					}
					double weight = universe.weight(article, weighting) * universe.weight(other, weighting);
					pairs++;
					total += weight;
					if (!disjointTokens(clustersOf.get(article), clustersOf.get(other))) {
						together += weight;
					}
				}
			}
		}
		return new Rate(pairs > 0 ? together / total : null, pairs);
	}

	/**
	 * 시스템 스토리라인 → 정답 스토리라인(대응된 것만). 정답은 모든 층 보기의 정의된 스토리라인 전부. 사건 가중 자카드가 가장
	 * 큰 정답(같으면 표지 순 앞)이고, 겹침 ÷ 시스템 무게가 대응 하한 이상일 때만 대응한다. 관계 · 큰 판정 · 대조 검토가 이 대응
	 * 하나를 쓴다.
	 *
	 * @param universe 계산 범위
	 * @param gold 사건 → 정답 표지(모든 층 보기)
	 * @param system 스토리라인 → 기사(모든 층 보기)
	 * @return 대응(시스템 표지 순)
	 */
	public static Map<String, String> matchSystem(Universe universe, Map<Long, Set<String>> gold,
		Map<String, Set<Long>> system) {
		Map<String, Set<Long>> members = goldArticles(universe, gold);
		List<String> golds = members.keySet().stream().sorted(CodePoints.ORDER).toList();
		Map<String, String> mapping = new LinkedHashMap<>();
		for (String candidate : system.keySet().stream().sorted(CodePoints.ORDER).toList()) {
			Set<Long> articles = system.get(candidate);
			String best = null;
			Fraction bestJaccard = Fraction.ZERO;
			Fraction bestOverlap = Fraction.ZERO;
			for (String storyline : golds) {
				Fraction overlap = universe.exactWeight(intersection(articles, members.get(storyline)), Weighting.EVENT);
				if (overlap.isZero()) {
					continue;
				}
				Set<Long> union = new HashSet<>(articles);
				union.addAll(members.get(storyline));
				Fraction jaccard = overlap.dividedBy(universe.exactWeight(union, Weighting.EVENT));
				if (jaccard.compareTo(bestJaccard) > 0) {
					best = storyline;
					bestJaccard = jaccard;
					bestOverlap = overlap;
				}
			}
			if (best != null
				&& bestOverlap.dividedBy(universe.exactWeight(articles, Weighting.EVENT)).compareTo(MATCH_FLOOR) >= 0) {
				mapping.put(candidate, best);
			}
		}
		return mapping;
	}

	/**
	 * 관계 정밀도 · 재현율.
	 *
	 * @param judged 양 끝이 서로 다른 정답 스토리라인에 대응된 시스템 관계 수
	 * @param correct 그 가운데 맞은 수
	 * @param unmapped 끝이 대응되지 않아 분모에서 뺀 시스템 관계 수
	 * @param sameGold 양 끝이 같은 정답 스토리라인에 대응돼 분모에서 뺀 시스템 관계 수 — 정답 하나를 나눠 이은 것이라 정답
	 *     라벨로는 맞는지 가르지 못한다
	 * @param precision 정밀도 — 판정한 관계가 없으면 {@code null}
	 * @param gold 정답 관계 수
	 * @param found 찾은 정답 관계 수
	 * @param recall 재현율 — 정답 관계가 없으면 {@code null}
	 */
	public record RelationScores(int judged, int correct, int unmapped, int sameGold, Double precision, int gold,
		int found, Double recall) {
	}

	/**
	 * 양 끝이 모두 대응된 시스템 관계가 대응한 정답 스토리라인 사이에 같은 종류 · 방향으로 있으면 맞음.
	 *
	 * @param goldRelations 정답 관계
	 * @param systemRelations 시스템 관계
	 * @param mapping 대응
	 * @return 관계 점수
	 */
	public static RelationScores relationScores(Collection<Relation> goldRelations,
		Collection<Relation> systemRelations, Map<String, String> mapping) {
		Set<Relation> gold = new HashSet<>(goldRelations);
		List<Relation> translated = new ArrayList<>();
		int unmapped = 0;
		int sameGold = 0;
		for (Relation relation : systemRelations) {
			String source = mapping.get(relation.source());
			String target = mapping.get(relation.target());
			if (source == null || target == null) {
				unmapped++;
			}
			else if (source.equals(target)) {
				sameGold++;
			}
			else {
				translated.add(new Relation(source, target, relation.kind()));
			}
		}
		int correct = (int) translated.stream().filter(gold::contains).count();
		Set<Relation> found = new HashSet<>(translated);
		found.retainAll(gold);
		return new RelationScores(translated.size(), correct, unmapped, sameGold,
			translated.isEmpty() ? null : (double) correct / translated.size(), gold.size(), found.size(),
			gold.isEmpty() ? null : (double) found.size() / gold.size());
	}

	/**
	 * 큰 화제 정밀도 · 재현율.
	 *
	 * @param judged 표본 안 시스템 큰 표시 수
	 * @param correct 맞은 수
	 * @param outside 표본 밖 날짜라 뺀 시스템 큰 표시 수
	 * @param precision 정밀도 — 판정한 표시가 없으면 {@code null}
	 * @param low Wilson 구간 아래 — 판정한 표시가 없으면 {@code null}
	 * @param high Wilson 구간 위 — 판정한 표시가 없으면 {@code null}
	 * @param found 시스템 큰 표시가 찾은 정답 큰 표시 수 — 서로 다른 (정답, 날짜)
	 * @param gold 정답 큰 표시 수
	 * @param recall 재현율
	 * @param byDay 표본의 날마다 (시스템 큰 표시 수, 정답 큰 표시 수) — 표시가 없는 날은 0
	 */
	public record BigScore(int judged, int correct, int outside, Double precision, Double low, Double high, int found,
		int gold, double recall, Map<LocalDate, int[]> byDay) {
	}

	/**
	 * 시스템 큰 표시 (S, d) 마다 S 가 대응되고 (대응, d) 가 정답 큰 표시면 맞음, 그 밖은 틀림(정답 큰 표시는 날마다 전수).
	 * 재현율은 맞은 시스템 표시가 가리킨 서로 다른 정답 큰 표시 수 ÷ 정답 큰 표시 수 — 표본 안 시스템 표시가 없으면 0 이다.
	 *
	 * @param days 표본의 날짜들
	 * @param goldBig 정답 큰 표시
	 * @param systemBig 시스템 큰 표시
	 * @param mapping 대응
	 * @return 점수 — 정답 큰 표시가 없으면 {@code null}(재지 않는다)
	 */
	public static BigScore bigPrecision(List<LocalDate> days, Collection<Labels.BigMark> goldBig,
		Collection<Labels.BigMark> systemBig, Map<String, String> mapping) {
		Set<Labels.BigMark> gold = new HashSet<>(goldBig);
		if (gold.isEmpty()) {
			return null;
		}
		Map<LocalDate, Integer> systemByDay = new LinkedHashMap<>();
		Map<LocalDate, Integer> goldByDay = new LinkedHashMap<>();
		days.forEach(day -> {
			systemByDay.put(day, 0);
			goldByDay.put(day, 0);
		});
		gold.forEach(mark -> goldByDay.merge(mark.day(), 1, Integer::sum));
		Set<Labels.BigMark> found = new HashSet<>();
		int judged = 0;
		int correct = 0;
		int outside = 0;
		for (Labels.BigMark mark : systemBig) {
			if (!systemByDay.containsKey(mark.day())) {
				outside++;
				continue;
			}
			judged++;
			systemByDay.merge(mark.day(), 1, Integer::sum);
			String matched = mapping.get(mark.storyline());
			if (matched != null && gold.contains(new Labels.BigMark(matched, mark.day()))) {
				correct++;
				found.add(new Labels.BigMark(matched, mark.day()));
			}
		}
		Map<LocalDate, int[]> byDay = new LinkedHashMap<>();
		systemByDay.forEach((day, number) -> byDay.put(day, new int[] {number, goldByDay.get(day)}));
		double recall = (double) found.size() / gold.size();
		if (judged == 0) {
			return new BigScore(0, 0, outside, null, null, null, 0, gold.size(), recall, byDay);
		}
		double[] bounds = Wilson.interval(correct, judged);
		return new BigScore(judged, correct, outside, (double) correct / judged, bounds[0], bounds[1], found.size(),
			gold.size(), recall, byDay);
	}

	private static Map<Long, Set<String>> goldTokens(Universe universe, Map<Long, Set<String>> gold) {
		Map<Long, Set<String>> tokens = new HashMap<>();
		universe.eventOf().forEach((article, event) -> {
			Set<String> labels = gold.getOrDefault(event, Set.of());
			Set<String> found = new HashSet<>();
			if (labels.isEmpty()) {
				found.add("none:" + event);
			}
			else {
				labels.forEach(label -> found.add("gold:" + label));
			}
			tokens.put(article, found);
		});
		return tokens;
	}

	private static Map<Long, Set<String>> systemTokens(Universe universe, Map<String, Set<Long>> system) {
		Map<Long, Set<String>> found = new HashMap<>();
		system.forEach((storyline, articles) -> articles.forEach(
			article -> found.computeIfAbsent(article, key -> new HashSet<>()).add("system:" + storyline)));
		Map<Long, Set<String>> tokens = new HashMap<>();
		universe.eventOf().forEach((article, event) -> tokens.put(article,
			found.containsKey(article) ? found.get(article) : Set.of("none:" + event)));
		return tokens;
	}

	private static Map<String, Set<Long>> members(Map<Long, Set<String>> tokens) {
		Map<String, Set<Long>> members = new HashMap<>();
		tokens.forEach((article, labels) -> labels.forEach(
			label -> members.computeIfAbsent(label, key -> new HashSet<>()).add(article)));
		return members;
	}

	/** own 쪽 군집을 함께하는 동반 항목 — 기사 ID 순. */
	private static Set<Long> partners(long article, Map<Long, Set<String>> own, Map<String, Set<Long>> ownMembers) {
		Set<Long> partners = new TreeSet<>();
		own.get(article).forEach(label -> partners.addAll(ownMembers.get(label)));
		return partners;
	}

	/**
	 * own 쪽 군집을 함께하는 동반 항목 a′ 의 min(|own∩own′|, |other∩other′|) ÷ |own∩own′| 무게 평균 — own 이 시스템이면
	 * 정밀도, 정답이면 재현율.
	 */
	private static double itemScore(long article, Map<Long, Set<String>> own, Map<Long, Set<String>> other,
		Map<String, Set<Long>> ownMembers, Universe universe, Weighting weighting) {
		double total = 0.0;
		double weightSum = 0.0;
		for (long partner : partners(article, own, ownMembers)) {
			int shared = sharedCount(own.get(article), own.get(partner));
			double weight = universe.weight(partner, weighting);
			total += weight * Math.min(shared, sharedCount(other.get(article), other.get(partner))) / shared;
			weightSum += weight;
		}
		return total / weightSum;
	}

	private static int sharedCount(Set<String> left, Set<String> right) {
		int count = 0;
		for (String label : left) {
			if (right.contains(label)) {
				count++;
			}
		}
		return count;
	}

	private static boolean disjointTokens(Set<String> left, Set<String> right) {
		return sharedCount(left, right) == 0;
	}

	private static Map<String, Set<Long>> goldArticles(Universe universe, Map<Long, Set<String>> gold) {
		Map<String, Set<Long>> members = new HashMap<>();
		gold.forEach((event, labels) -> labels.forEach(
			label -> members.computeIfAbsent(label, key -> new HashSet<>()).addAll(universe.articlesOf().get(event))));
		return members;
	}

	private static Set<Long> intersection(Set<Long> left, Set<Long> right) {
		Set<Long> common = new HashSet<>(left);
		common.retainAll(right);
		return common;
	}

	private static double[] ratio(Collection<double[]> sums) {
		double precision = 0.0;
		double recall = 0.0;
		double weight = 0.0;
		for (double[] sum : sums) {
			precision += sum[0];
			recall += sum[1];
			weight += sum[2];
		}
		return new double[] {precision / weight, recall / weight};
	}

	static double f1(double precision, double recall) {
		return precision + recall == 0 ? 0.0 : 2 * precision * recall / (precision + recall);
	}

	static Interval interval(List<Double> values) {
		List<Double> cuts = Statistics.quantilesInclusive(values, 40);
		return new Interval(cuts.getFirst(), cuts.getLast());
	}
}
