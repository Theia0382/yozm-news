package net.yozmnews.clusterquality.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * 평균 · 분위수 · 넷째 자리 출력 · Wilson 구간 — 오라클은 CPython 으로 셈한 값과 손 셈 리터럴이다.
 */
class NumbersTest {

	@Test
	void quantilesInclusiveMatchCpython() {
		// [0.1·i² mod 1.0 for i in 1..49], statistics.quantiles(n=40, method="inclusive")
		List<Double> values = new ArrayList<>();
		for (int i = 1; i < 50; i++) {
			values.add(0.1 * i * i % 1.0);
		}
		List<Double> cuts = Statistics.quantilesInclusive(values, 40);
		assertThat(cuts).hasSize(39);
		assertThat(cuts.getFirst()).isEqualTo(0.0);
		assertThat(cuts.getLast()).isEqualTo(0.9000000000000057);
		assertThat(cuts.get(19)).isEqualTo(0.5);
	}

	@Test
	void quantilesOfOneValueRepeatIt() {
		assertThat(Statistics.quantilesInclusive(List.of(0.7), 4)).containsExactly(0.7, 0.7, 0.7);
		assertThatThrownBy(() -> Statistics.quantilesInclusive(List.of(), 4)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void fmeanSumsExactly() {
		// 정확 합 — 차례로 더하면 1e16 에 0.1 · 0.2 · 0.3 이 먹혀 0.0 이 된다
		assertThat(Statistics.fmean(List.of(0.1, 0.2, 0.3, 1e16, -1e16))).isEqualTo(0.12);
		assertThat(Statistics.fmean(List.of(1.0 / 3, 2.0 / 3, 1.0 / 7))).isEqualTo(0.38095238095238093);
	}

	@Test
	void format4RoundsTheBinaryValueHalfEven() {
		assertThat(Decimals.format4(0.03125)).isEqualTo("0.0312");
		// 0.00015 의 이진 값은 0.000149999… — String.format 은 짧은 표기 0.00015 를 HALF_UP 으로 올려 0.0002 를 낸다
		assertThat(Decimals.format4(0.00015)).isEqualTo("0.0001");
		assertThat(String.format("%.4f", 0.00015)).isEqualTo("0.0002");
		// 대조 leg — 두 방식이 같은 값
		assertThat(Decimals.format4(0.03135)).isEqualTo("0.0314");
		assertThat(Decimals.format4(0.99995)).isEqualTo("1.0000");
		assertThat(Decimals.format4(1.0)).isEqualTo("1.0000");
		assertThat(Decimals.format4(0.123456)).isEqualTo("0.1235");
	}

	@Test
	void wilsonBounds() {
		double[] none = Wilson.interval(0, 5);
		assertThat(none[0]).isEqualTo(0.0);
		assertThat(none[1]).isCloseTo(0.434482, within(1e-6));
		double[] all = Wilson.interval(5, 5);
		assertThat(all[0]).isCloseTo(0.565518, within(1e-6));
		assertThat(all[1]).isEqualTo(1.0);
	}

	@Test
	void wilsonRejectsInvalidCounts() {
		for (long[] pair : new long[][] {{0, 0}, {3, 2}, {-1, 2}}) {
			assertThatThrownBy(() -> Wilson.interval(pair[0], pair[1])).isInstanceOf(IllegalArgumentException.class);
		}
	}
}
