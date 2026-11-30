package net.yozmnews.user;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

import net.yozmnews.event.EventId;

/**
 * 노출 행 하나 — 그 사용자의 다이제스트 하나의 항목 하나가 사건 하나를 보였다. 같은 사건이 여러 다이제스트 · 항목에 있으면 여러 행이다.
 * {@link DigestExposures} 가 낸다. docs/specs/user.md §3 · digest-R24
 *
 * @param digestId 그 다이제스트
 * @param digestDate 그 다이제스트의 날짜(사용자 시간대의 날 — {@code digests.digest_date}) — 스토리라인 반복 판정의 날짜
 * @param event 보인 사건 — {@link DigestExposures} 가 낸 행은 섹션에 쓴 사건, 관심도 재료의 행은 지금 사건으로 푼 것
 * @param exposedAt 그 다이제스트를 끝낸 시각
 * @param share 항목 무게 1 을 그 항목의 사건 행 수 n 으로 나눈 몫 1/n — 0 보다 크고 1 이하
 */
public record DigestExposure(long digestId, LocalDate digestDate, EventId event, Instant exposedAt, double share) {

	public DigestExposure {
		Objects.requireNonNull(digestDate, "digestDate");
		Objects.requireNonNull(event, "event");
		Objects.requireNonNull(exposedAt, "exposedAt");
		requireShare(share);
	}

	/** 같은 다이제스트 · 시각 · 몫으로 사건만 바꾼 행 */
	public DigestExposure withEvent(EventId current) {
		return new DigestExposure(this.digestId, this.digestDate, current, this.exposedAt, this.share);
	}

	/**
	 * 노출의 몫이 0 보다 크고 1 이하인지 확인한다 — 노출 행 · 창의 노출 · 노출 사건이 함께 쓰는 정본.
	 * @throws IllegalArgumentException 범위 밖일 때
	 */
	public static double requireShare(double share) {
		if (!(share > 0.0 && share <= 1.0)) {
			throw new IllegalArgumentException("몫은 0 보다 크고 1 이하다: " + share);
		}
		return share;
	}

}
