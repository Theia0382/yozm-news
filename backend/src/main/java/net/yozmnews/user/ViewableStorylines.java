package net.yozmnews.user;

import java.util.Collection;
import java.util.Set;

import net.yozmnews.platform.UserId;
import net.yozmnews.storyline.StorylineId;

/**
 * 볼 수 있는 스토리라인 — 독자 화면({@code reader})의 스토리라인 카드가 그 사용자에게 낼 카드를 가릴 때 읽는다. docs/specs/user.md §3 · user-R144
 * <p>
 * 사용자를 인자로 받는 조회다 — 화면 경로에서는 세션 사용자로만 부른다. 쓰지 않고, 사용자 스토리라인을 맞추지 않는다. 공용 타임라인을 볼 수
 * 있는가는 {@link UserStorylineSummaries#summariesOf} 가 정한다.
 */
public interface ViewableStorylines {

	/**
	 * 받은 스토리라인 가운데 그 사용자가 카드를 볼 수 있는 것 — {@link UserStorylineSummaries#summariesOf} 에 나오거나, 남는 스토리라인이 그
	 * 사용자의 추적 중인 사용자 스토리라인의 저장한 헤드이거나, 그 사용자가 직접 한 구독 이력 행의 스토리라인을 지금 푼 것과 같은 것.
	 * @param storylines 스토리라인 — 합쳐진 옛 ID 여도 된다. {@link UserStorylineSummaries#MAX_STORYLINES} 개까지(같은 것은 하나로 센다)
	 * @return 받은 ID 가운데 카드를 볼 수 있는 것. 없는 스토리라인은 들지 않는다. 빈 입력이면 빈 집합
	 * @throws IllegalArgumentException 서로 다른 스토리라인이 상한보다 많을 때
	 */
	Set<StorylineId> cardable(UserId user, Collection<StorylineId> storylines);

}
