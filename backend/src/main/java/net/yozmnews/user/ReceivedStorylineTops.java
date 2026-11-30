package net.yozmnews.user;

import net.yozmnews.platform.UserId;
import net.yozmnews.storyline.StorylineId;

/**
 * 사용자가 받은 다이제스트 항목의 흐름 — 이 모듈이 선언하고 {@code digest} 가 구현한다. 흐름 추적이 그 사용자에게 닿은 흐름인지 가릴 때
 * 부른다. docs/specs/user.md §3 · user-R145
 * <p>
 * 이 모듈은 다이제스트를 읽지 않고 {@code digest} 의 타입을 쓰지 않는다. 사용자를 인자로 받는다 — 화면 경로(추적 처리기)에서는 세션 사용자로만
 * 부른다. 쓰지 않는다.
 */
public interface ReceivedStorylineTops {

	/**
	 * @param top 스토리라인 포함 나무의 지금 꼭대기
	 * @return 그 사용자의 날짜별로 보이는 다이제스트 항목 가운데 항목을 묶은 스토리라인(생성 때 저장한 꼭대기를 지금 꼭대기로 푼 것)이 그
	 *         꼭대기인 것이 있는가
	 */
	boolean received(UserId user, StorylineId top);

}
