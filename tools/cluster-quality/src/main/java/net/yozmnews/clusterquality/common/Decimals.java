package net.yozmnews.clusterquality.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 표준 출력의 수 꼴.
 */
public final class Decimals {

	private Decimals() {
	}

	/**
	 * 소수 넷째 자리까지 — 이진 값 그대로를 반올림하고 정확한 동률은 짝수로 보낸다(Python {@code f"{x:.4f}"} 와 같다).
	 * {@link String#format} 은 가장 짧은 십진 표기를 다시 반올림해 0.03125 · 0.00015 에서 다른 값을 낸다.
	 *
	 * @param value 유한한 실수
	 * @return 예: 0.03125 → {@code 0.0312}
	 */
	public static String format4(double value) {
		return new BigDecimal(value).setScale(4, RoundingMode.HALF_EVEN).toPlainString();
	}
}
