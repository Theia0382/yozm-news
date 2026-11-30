package net.yozmnews.user;

import java.time.Instant;
import java.util.List;

import net.yozmnews.platform.UserId;

/**
 * 노출 — 이 모듈이 선언하고 {@code digest} 가 구현하는 공급 인터페이스다. 관심도가 노출을 읽을 때 부른다. 노출의 정의는 이 계약이고, 기록은
 * {@code digest} 의 섹션 사건이다. docs/specs/user.md §3 · digest-R154 · digest-R155
 * <p>
 * 계약:
 * <ul>
 * <li>그 사용자의 {@code READY} 다이제스트 가운데 끝낸 시각이 {@code from} 이상 · {@code to} 미만인 것의 섹션 사건 행이다. 같은 날짜의 가려진
 * 다이제스트도 센다 — 반응을 받는 범위와 같다. 날짜별로 보이는 다이제스트만 세는 받은 소식과 다른 정의다</li>
 * <li>행마다 몫은 1 ÷ 그 섹션의 사건 행 수다 — 생성 때 항목에 든 사건 행 수라 그 뒤 지운 사건도 센다</li>
 * <li>행은 끝낸 시각 · 다이제스트 · 사건 순이고, 사건은 섹션에 쓴 ID 그대로다. 지금 사건으로 푸는 일은 부르는 쪽이 한다</li>
 * <li>{@code from} 이 {@code to} 보다 늦으면 {@link IllegalArgumentException} 이다</li>
 * <li>사용자를 인자로 받는다 — 화면 경로에서는 세션 사용자로만 부른다. 쓰지 않는다</li>
 * </ul>
 */
public interface DigestExposures {

	List<DigestExposure> of(UserId user, Instant from, Instant to);

}
