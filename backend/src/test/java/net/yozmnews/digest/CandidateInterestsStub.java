package net.yozmnews.digest;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import net.yozmnews.digest.domain.interest.CandidateInterests;
import net.yozmnews.storyline.StorylineId;

/**
 * 후보 선별 시험의 관심 대체물 — 산식을 갖지 않는다. 가중치는 (주제 집합, 꼭대기 목록) → 손으로 셈한 리터럴 표에서 찾고 없으면
 * {@link CandidateInterests#NEUTRAL_WEIGHT}, 주제 거름은 거를 주제 집합 목록, 거른 꼭대기 · 관심 스토리라인은 리터럴 집합이다. 산식과 후보 선별의
 * 실제 결합은 {@code CandidateSelectionTests}(실제 관심도)와 {@code CandidateInterestLevelsTests} 가 지킨다.
 */
public final class CandidateInterestsStub implements CandidateInterests {

	private final Map<Key, Double> weights = new HashMap<>();

	private final Set<Set<String>> excludedTopics = new HashSet<>();

	private final Set<StorylineId> excludedTops = new HashSet<>();

	private final Set<StorylineId> followedTops = new HashSet<>();

	private CandidateInterestsStub() {
	}

	/** 모든 가중치가 중립이고 거름 · 관심 스토리라인이 없는 대체물 — 아래 메서드로 리터럴을 얹는다 */
	public static CandidateInterestsStub neutral() {
		return new CandidateInterestsStub();
	}

	/** 주제 집합 · 꼭대기 목록이 정확히 이것인 사건의 가중치 */
	public CandidateInterestsStub weight(Set<String> subtopics, List<StorylineId> tops, double weight) {
		this.weights.put(new Key(Set.copyOf(subtopics), List.copyOf(tops)), weight);
		return this;
	}

	/** 주제 중분류 하나 · 꼭대기 없는 사건의 가중치 */
	public CandidateInterestsStub weight(String subtopic, double weight) {
		return weight(Set.of(subtopic), List.of(), weight);
	}

	/** 주제 집합이 정확히 이것인 사건을 큰 슬롯 주제 거름으로 거른다 */
	public CandidateInterestsStub excludeTopics(String... subtopics) {
		this.excludedTopics.add(Set.of(subtopics));
		return this;
	}

	public CandidateInterestsStub excludedTops(StorylineId... tops) {
		this.excludedTops.addAll(List.of(tops));
		return this;
	}

	public CandidateInterestsStub followedTops(StorylineId... tops) {
		this.followedTops.addAll(List.of(tops));
		return this;
	}

	@Override
	public double weightOf(Set<String> subtopics, List<StorylineId> tops) {
		return this.weights.getOrDefault(new Key(Set.copyOf(subtopics), List.copyOf(tops)), NEUTRAL_WEIGHT);
	}

	@Override
	public boolean topicExcluded(Set<String> subtopics) {
		return this.excludedTopics.contains(Set.copyOf(subtopics));
	}

	@Override
	public Set<StorylineId> excludedTops() {
		return Set.copyOf(this.excludedTops);
	}

	@Override
	public Set<StorylineId> followedTops() {
		return Set.copyOf(this.followedTops);
	}

	private record Key(Set<String> subtopics, List<StorylineId> tops) {

		private Key {
			Objects.requireNonNull(subtopics, "subtopics");
			Objects.requireNonNull(tops, "tops");
		}

	}

}
