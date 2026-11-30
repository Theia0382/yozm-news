package net.yozmnews.digest.domain.exposure;

import java.time.Instant;
import java.util.List;

import net.yozmnews.platform.UserId;
import net.yozmnews.user.DigestExposure;
import net.yozmnews.user.DigestExposures;

/**
 * 노출 기록 읽기 — {@code user} 가 선언한 {@link DigestExposures} 의 계약(노출의 정의 · 몫 · 행 순서)을 섹션 사건 행으로 답한다.
 * docs/specs/digest.md §4 · digest-R24
 */
public interface ExposureRepository {

	/**
	 * @return {@link DigestExposures#of} 의 계약대로 — 그 사용자의 {@code READY} 다이제스트 가운데 끝낸 시각이 {@code from} 이상 ·
	 *     {@code to} 미만인 것의 섹션 사건 행
	 */
	List<DigestExposure> exposures(UserId user, Instant from, Instant to);

}
