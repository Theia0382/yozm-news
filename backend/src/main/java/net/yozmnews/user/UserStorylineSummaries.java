package net.yozmnews.user;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import net.yozmnews.platform.UserId;
import net.yozmnews.storyline.StorylineId;

/**
 * 사용자 스토리라인의 정리 조회 — 독자 화면({@code reader})이 정리된 사용자 스토리라인을 엮을 때, 변화 리포트의 재료 조립이 사용자 스토리라인의 글을 실을 때 읽는다.
 * docs/specs/user.md §3
 * <p>
 * 정리가 있는 사용자 스토리라인만 낸다 — 무엇을 정리하고 지울지는 정리 작업이 정하고 이 조회는 저장한 행만 읽는다. 사용자를 인자로 받는 조회다 —
 * 화면 경로에서는 세션 사용자로만 부른다. 쓰지 않고, 사용자 스토리라인을 맞추지 않는다.
 */
public interface UserStorylineSummaries {

	/** {@link #summariesOf} 한 번에 묻는 스토리라인 수의 상한 — 정본 */
	int MAX_STORYLINES = 100;

	/** 그 사용자의 정리된 사용자 스토리라인 — 마지막으로 정리한 시각 내림차순, 같으면 ID 순 */
	List<UserStorylineSummaryView> shown(UserId user);

	/** 그 사용자의 정리된 사용자 스토리라인 하나 — 다른 사용자의 것이거나 정리가 없으면 빈 값 */
	Optional<UserStorylineSummaryView> find(UserId user, UserStorylineId id);

	/**
	 * 스토리라인마다 그 스토리라인이 든 정리된 사용자 스토리라인과 그 꼭대기의 글 — 그 사용자가 그 스토리라인의 공용 타임라인을 볼 수 있는가의
	 * 정본이다(user-R143). 받은 스토리라인과 저장한 추적 대상을 모두 {@code storyline} 의 포함 나무 꼭대기로 풀어(합쳐졌으면 남는 쪽, 하위면 그
	 * 꼭대기) 꼭대기가 같은 것끼리 맞춘다 — 저장한 추적 대상이 그 뒤 합쳐졌거나 새 상위 아래로 들었어도 맞추기를 기다리지 않는다. 갈라지기 전
	 * 꼭대기는 그 뒤 갈래의 것 여럿이다.
	 * @param storylines 스토리라인 — 꼭대기가 아니어도 되고 합쳐진 옛 ID 여도 된다. {@link #MAX_STORYLINES} 개까지(같은 것은 하나로 센다)
	 * @return 받은 ID → 정리된 사용자 스토리라인과 그 꼭대기의 글(사용자 스토리라인 ID 순, 비지 않음) — 그런 것이 없거나 없는 스토리라인이면
	 *         빠진다. 빈 입력이면 빈 맵
	 * @throws IllegalArgumentException 서로 다른 스토리라인이 상한보다 많을 때
	 */
	Map<StorylineId, List<UserStorylineSummaryTop>> summariesOf(UserId user, Collection<StorylineId> storylines);

	/**
	 * 그 사용자가 공용 타임라인을 볼 수 있는 꼭대기의 저장 값 — 정리된 사용자 스토리라인들의 저장 추적 대상 전부(user-R146). {@code storyline} 이
	 * 지금 꼭대기로 풀면 {@link #summariesOf} 가 값을 내는 꼭대기 전부와 같다(user-R143). 풀지 않은 저장 값이다 — 합쳐진 옛 ID · 그새 하위가 된
	 * 것이 들 수 있다. 독자 화면이 공용 타임라인의 앞 · 이어진 흐름을 걸을 때 멈출 꼭대기로 넘긴다.
	 * @return 정리된 사용자 스토리라인이 없으면 빈 집합
	 */
	Set<StorylineId> summarizedMembers(UserId user);

}
