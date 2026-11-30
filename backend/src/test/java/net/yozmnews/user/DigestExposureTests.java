package net.yozmnews.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Instant;
import java.time.LocalDate;

import net.yozmnews.event.EventId;
import org.junit.jupiter.api.Test;

/**
 * 노출 행의 몫 — 0 보다 크고 1 이하. 노출 행 · 창의 노출 · 노출 사건이 함께 쓰는 정본 {@link DigestExposure#requireShare}.
 * <p>
 * 지키는 규칙: digest-R155
 */
class DigestExposureTests {

	@Test
	void aShareAboveZeroUpToOneIsAccepted() {
		assertThat(DigestExposure.requireShare(1.0)).isEqualTo(1.0);
		assertThat(DigestExposure.requireShare(0.25)).isEqualTo(0.25);
		assertThat(row(1.0 / 3).share()).isEqualTo(1.0 / 3);
	}

	@Test
	void zeroNegativeAndAboveOneAreRefused() {
		assertThatIllegalArgumentException().isThrownBy(() -> DigestExposure.requireShare(0.0));
		assertThatIllegalArgumentException().isThrownBy(() -> DigestExposure.requireShare(-0.5));
		assertThatIllegalArgumentException().isThrownBy(() -> DigestExposure.requireShare(1.0000001));
		assertThatIllegalArgumentException().isThrownBy(() -> row(0.0));
	}

	@Test
	void withEventKeepsTheDigestTimeAndShare() {
		DigestExposure moved = row(0.5).withEvent(new EventId(902));

		assertThat(moved).isEqualTo(new DigestExposure(11, LocalDate.parse("2026-11-02"), new EventId(902),
				Instant.parse("2026-11-02T06:00:00Z"), 0.5));
	}

	private static DigestExposure row(double share) {
		return new DigestExposure(11, LocalDate.parse("2026-11-02"), new EventId(901),
				Instant.parse("2026-11-02T06:00:00Z"), share);
	}

}
