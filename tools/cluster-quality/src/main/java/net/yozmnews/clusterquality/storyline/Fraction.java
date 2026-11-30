package net.yozmnews.clusterquality.storyline;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;

/**
 * 정확한 분수 — 사건 가중 무게(기사마다 1 ÷ 사건 기사 수)를 반올림 없이 더하고 견준다. 수학적으로 같은 두 무게가 실수 합의
 * 순서 때문에 마지막 자리에서 갈리면 "같으면 표지 순으로 앞의 것"이 정의와 다른 쪽을 고른다 — 대응이 이 값으로 고른다.
 *
 * @param numerator 분자(기약)
 * @param denominator 분모(양수, 기약)
 */
record Fraction(BigInteger numerator, BigInteger denominator) implements Comparable<Fraction> {

	static final Fraction ZERO = new Fraction(BigInteger.ZERO, BigInteger.ONE);

	Fraction {
		if (denominator.signum() <= 0) {
			throw new IllegalArgumentException("분모는 양수다");
		}
		BigInteger gcd = numerator.gcd(denominator);
		if (!gcd.equals(BigInteger.ONE) && gcd.signum() != 0) {
			numerator = numerator.divide(gcd);
			denominator = denominator.divide(gcd);
		}
	}

	static Fraction of(long numerator, long denominator) {
		return new Fraction(BigInteger.valueOf(numerator), BigInteger.valueOf(denominator));
	}

	Fraction plus(Fraction other) {
		return new Fraction(numerator.multiply(other.denominator).add(other.numerator.multiply(denominator)),
			denominator.multiply(other.denominator));
	}

	Fraction dividedBy(Fraction other) {
		if (other.numerator.signum() == 0) {
			throw new ArithmeticException("0 으로 나눈다");
		}
		BigInteger sign = BigInteger.valueOf(other.numerator.signum());
		return new Fraction(numerator.multiply(other.denominator).multiply(sign), denominator.multiply(other.numerator.abs()));
	}

	boolean isZero() {
		return numerator.signum() == 0;
	}

	double toDouble() {
		return new BigDecimal(numerator).divide(new BigDecimal(denominator), MathContext.DECIMAL128).doubleValue();
	}

	@Override
	public int compareTo(Fraction other) {
		return numerator.multiply(other.denominator).compareTo(other.numerator.multiply(denominator));
	}
}
