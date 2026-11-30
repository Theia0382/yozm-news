package net.yozmnews.digest.domain.interest;

import java.time.Instant;
import java.util.Objects;

import net.yozmnews.user.DigestExposure;

/**
 * 창 안에서 사건 하나의 노출 — 가장 늦은 노출의 시각과 몫. docs/specs/digest.md §5 · digest-R25
 *
 * @param at 가장 늦은 노출의 끝낸 시각
 * @param share 그 노출의 몫 — 0 보다 크고 1 이하
 */
public record Exposure(Instant at, double share) {

	public Exposure {
		Objects.requireNonNull(at, "at");
		DigestExposure.requireShare(share);
	}

}
