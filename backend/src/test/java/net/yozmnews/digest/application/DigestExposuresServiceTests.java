package net.yozmnews.digest.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import net.yozmnews.event.EventId;
import net.yozmnews.platform.UserId;
import net.yozmnews.user.DigestExposure;
import org.junit.jupiter.api.Test;

/**
 * {@code user} 의 공급 인터페이스 {@code DigestExposures} 의 구현 — 노출 저장소에 맡기고, 범위의 시작이 끝보다 늦으면 거부한다. 노출의 정의(섹션
 * 사건 SQL)는 {@code JdbcExposureRepositoryTests} 가 지킨다.
 * <p>
 * 지키는 규칙: digest-R24
 */
class DigestExposuresServiceTests {

	private static final UserId USER = new UserId(7);

	private static final Instant FROM = Instant.parse("2026-11-01T00:00:00Z");

	private static final Instant TO = Instant.parse("2026-11-08T00:00:00Z");

	private static final DigestExposure ROW = new DigestExposure(11, LocalDate.parse("2026-11-02"), new EventId(901),
			Instant.parse("2026-11-02T06:00:00Z"), 0.5);

	private final List<String> asked = new ArrayList<>();

	private final DigestExposuresService service = new DigestExposuresService((user, from, to) -> {
		this.asked.add(user.value() + " " + from + " " + to);
		return List.of(ROW);
	});

	@Test
	void theRowsOfTheRepositoryAreGivenAsTheyAre() {
		assertThat(this.service.of(USER, FROM, TO)).containsExactly(ROW);
		assertThat(this.asked).containsExactly("7 2026-11-01T00:00:00Z 2026-11-08T00:00:00Z");
	}

	@Test
	void aRangeStartingAfterItsEndIsRefusedWithoutAsking() {
		assertThatIllegalArgumentException().isThrownBy(() -> this.service.of(USER, TO, FROM));
		assertThat(this.asked).isEmpty();

		// 대조 — 시작과 끝이 같은 빈 범위는 묻는다
		assertThat(this.service.of(USER, FROM, FROM)).containsExactly(ROW);
	}

}
