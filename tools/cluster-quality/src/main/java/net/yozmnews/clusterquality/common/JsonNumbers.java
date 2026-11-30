package net.yozmnews.clusterquality.common;

import java.math.BigDecimal;
import java.math.BigInteger;

/**
 * 운영자 API 응답의 수를 기록 · 결과 파일에 다시 쓸 꼴로 — 정수로 온 값은 정수, 소수로 온 값은 실수.
 */
public final class JsonNumbers {

	private JsonNumbers() {
	}

	/**
	 * 응답의 수 하나.
	 *
	 * @param value {@link Json#parse} 가 낸 수
	 * @return 정수(소수점 없는 표기의 정수 값)는 {@link Long} · {@link BigInteger}, 그 밖은 {@link Double}
	 * @throws IllegalArgumentException 수가 아니다 — 응답 계약 위반이라 크게 실패한다
	 */
	public static Object of(Object value) {
		if (value instanceof Long || value instanceof BigInteger) {
			return value;
		}
		if (value instanceof BigDecimal number) {
			boolean integral = number.signum() == 0 || number.stripTrailingZeros().scale() <= 0;
			if (integral && !number.toString().contains(".")) {
				BigInteger whole = number.toBigIntegerExact();
				return whole.bitLength() < Long.SIZE ? (Object) whole.longValue() : whole;
			}
			return number.doubleValue();
		}
		throw new IllegalArgumentException("수가 아니다: " + value);
	}

	/**
	 * {@code null} 일 수 있는 응답의 수 — {@code null} 은 그대로, 수는 {@link #of}.
	 *
	 * @param value 응답의 값
	 * @return {@code null} 또는 {@link #of} 의 값
	 */
	public static Object optional(Object value) {
		return value == null ? null : of(value);
	}

	/**
	 * 응답의 수를 자릿수 그대로의 십진수로.
	 *
	 * @param value {@link Json#parse} 가 낸 수
	 * @return 같은 값의 {@link BigDecimal}
	 * @throws IllegalArgumentException 수가 아니다
	 */
	public static BigDecimal decimal(Object value) {
		return switch (value) {
			case BigDecimal number -> number;
			case Long number -> BigDecimal.valueOf(number);
			case BigInteger number -> new BigDecimal(number);
			case null, default -> throw new IllegalArgumentException("수가 아니다: " + value);
		};
	}
}
