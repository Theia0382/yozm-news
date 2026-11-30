package net.yozmnews.user;

import java.time.Instant;
import java.util.Optional;

import net.yozmnews.platform.UserId;
import net.yozmnews.tag.TagSetId;

/**
 * 후보 선별이 받는 관심의 공개 조회 — 다이제스트 기간 끝을 기준 시각으로 둔 관심 판정을 낸다. docs/specs/user.md §3 · digest-R25
 * <p>
 * 계약: 재료는 관심 창 [창 시작(기준 시각), 창 끝)에서 읽고, 창 끝이 창 시작보다 앞이면 빈 범위다. 기준 시각 뒤 창 끝까지의 노출 · 반응 · 구독
 * 변경은 무게 1 로 센다. 재료의 키를 푼 활성 버전이 {@code version} 과 다르면 빈 값이고 다시 하지 않는다 — 부르는 쪽이 처음부터 다시 한다. 사용자를
 * 인자로 받고 쓰지 않는다.
 */
public interface CandidateInterestsDirectory {

	/**
	 * @param version 맞출 태그 체계 활성 버전 — 관심 설정의 키 버전
	 * @param reference 기준 시각 — 다이제스트 기간 끝
	 * @param windowEnd 창 끝 — 부르는 시각
	 */
	Optional<CandidateInterests> of(UserId user, TagSetId version, Instant reference, Instant windowEnd);

}
