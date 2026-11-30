package net.yozmnews.clusterquality.common;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 평균 · 분위수 — Python {@code statistics.fmean} · {@code statistics.quantiles(method="inclusive")} 와 같은 산식.
 */
public final class Statistics {

	private Statistics() {
	}

	/**
	 * 산술 평균 — 합은 정확히 더한 뒤 한 번만 반올림하고(Python {@code math.fsum}), 그 값을 수로 나눈다.
	 *
	 * @param values 하나 이상의 유한한 실수
	 * @return 평균
	 * @throws IllegalArgumentException 값이 없다
	 */
	public static double fmean(List<Double> values) {
		if (values.isEmpty()) {
			throw new IllegalArgumentException("평균을 낼 값이 없다");
		}
		BigDecimal sum = BigDecimal.ZERO;
		for (double value : values) {
			sum = sum.add(new BigDecimal(value));
		}
		return sum.doubleValue() / values.size();
	}

	/**
	 * 모집단으로 본 분위수 — 최솟값이 0 분위, 최댓값이 100 분위이고 그 사이는 선형 보간한다.
	 *
	 * @param values 하나 이상의 실수
	 * @param n 나눌 구간 수(1 이상)
	 * @return 자르는 점 {@code n - 1} 개
	 * @throws IllegalArgumentException 값이 없거나 n 이 1 보다 작다
	 */
	public static List<Double> quantilesInclusive(List<Double> values, int n) {
		if (n < 1) {
			throw new IllegalArgumentException("n 은 1 이상이다");
		}
		List<Double> data = new ArrayList<>(values);
		Collections.sort(data);
		int size = data.size();
		if (size < 2) {
			if (size == 1) {
				return Collections.nCopies(n - 1, data.getFirst());
			}
			throw new IllegalArgumentException("값이 하나 이상 있어야 한다");
		}
		int m = size - 1;
		List<Double> result = new ArrayList<>(n - 1);
		for (int i = 1; i < n; i++) {
			long scaled = (long) i * m;
			int j = (int) (scaled / n);
			long delta = scaled % n;
			result.add((data.get(j) * (n - delta) + data.get(j + 1) * delta) / n);
		}
		return result;
	}
}
