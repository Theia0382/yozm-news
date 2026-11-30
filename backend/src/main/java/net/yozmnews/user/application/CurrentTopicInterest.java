package net.yozmnews.user.application;

import java.util.OptionalDouble;

import net.yozmnews.platform.UserId;
import net.yozmnews.tag.TagSetId;

/**
 * 사용자 하나 · 주제 중분류 하나의 지금 관심 — 구독 제안의 거절 처리기({@link TopicSuggestionDeclining})가 거절 때의 관심을 적으려고 부른다.
 * 구현은 {@link TopicSuggestionService} 이고, 시험이 대체물을 끼우는 자리다. docs/specs/user.md §4
 * <p>
 * 사용자를 인자로 받는다 — 화면 경로에서는 세션 사용자로만 부른다. 쓰지 않는다.
 */
interface CurrentTopicInterest {

	/**
	 * @param tagSet 키가 적힌 태그 체계 버전 — 구현이 읽은 활성 버전과 다르면 빈 값
	 * @param subtopic 그 버전의 주제 중분류 전체 키
	 * @return 지금을 기준 시각으로 둔 관심(−1 ~ 1 — 신호가 없으면 0). 버전이 어긋나거나 계정이 없으면 빈 값
	 */
	OptionalDouble levelOf(UserId user, TagSetId tagSet, String subtopic);

}
