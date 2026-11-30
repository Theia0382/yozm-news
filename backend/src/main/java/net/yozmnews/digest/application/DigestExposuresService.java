package net.yozmnews.digest.application;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import net.yozmnews.digest.domain.exposure.ExposureRepository;
import net.yozmnews.platform.UserId;
import net.yozmnews.user.DigestExposure;
import net.yozmnews.user.DigestExposures;
import org.springframework.stereotype.Service;

/**
 * {@code user} 가 선언한 공급 인터페이스 {@link DigestExposures} 의 구현 — 노출 저장소에 맡긴다. 트랜잭션 · 역할 애너테이션이 없다.
 * docs/specs/digest.md §4 · digest-R24
 */
@Service
class DigestExposuresService implements DigestExposures {

	private final ExposureRepository exposures;

	DigestExposuresService(ExposureRepository exposures) {
		this.exposures = Objects.requireNonNull(exposures, "exposures");
	}

	@Override
	public List<DigestExposure> of(UserId user, Instant from, Instant to) {
		Objects.requireNonNull(user, "user");
		Objects.requireNonNull(from, "from");
		Objects.requireNonNull(to, "to");
		if (from.isAfter(to)) {
			throw new IllegalArgumentException("범위의 시작이 끝보다 늦다: " + from + " · " + to);
		}
		return this.exposures.exposures(user, from, to);
	}

}
