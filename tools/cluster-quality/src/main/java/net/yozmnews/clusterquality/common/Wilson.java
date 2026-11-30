package net.yozmnews.clusterquality.common;

/**
 * 비율의 95% Wilson 점수 구간.
 */
public final class Wilson {

	/** 95% 구간의 표준 정규 분위수. */
	public static final double Z = 1.959963984540054;

	private Wilson() {
	}

	/**
	 * 구간의 아래 · 위 끝.
	 *
	 * @param successes 맞은 수
	 * @param total 전체 수
	 * @return {@code [아래, 위]}, 0 과 1 사이로 자른다
	 * @throws IllegalArgumentException 전체가 0 이하이거나 맞은 수가 범위 밖이다
	 */
	public static double[] interval(long successes, long total) {
		if (total <= 0 || successes < 0 || successes > total) {
			throw new IllegalArgumentException("구간을 셀 수 없다 — " + successes + "/" + total);
		}
		double z2 = Z * Z;
		double rate = (double) successes / total;
		double denominator = 1 + z2 / total;
		double center = (rate + z2 / (2 * total)) / denominator;
		double half = Z * Math.sqrt(rate * (1 - rate) / total + z2 / (double) (4L * total * total)) / denominator;
		return new double[] {Math.max(0.0, center - half), Math.min(1.0, center + half)};
	}
}
