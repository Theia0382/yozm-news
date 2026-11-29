package net.yozmnews.clusterquality.common;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * CPython {@code random.Random} 의 이식 — 같은 정수 씨앗이면 같은 수열을 낸다.
 *
 * <p>씨앗 뽑기(앞부분이 같은 늘리기) · 부트스트랩 · 검토 표본이 Python 판과 같은 수열에서 나와야 해서 둔다. 생성기는
 * MT19937 이고, 정수 씨앗은 절댓값의 32비트 조각(작은 쪽부터)으로 {@code init_by_array} 한다. {@code shuffle} ·
 * {@code choices}(무게 없음) · {@code sample} 은 CPython 3.11 이후의 알고리즘 그대로다.
 */
public final class PythonRandom {

	private static final int N = 624;
	private static final int M = 397;
	private static final int MATRIX_A = 0x9908b0df;
	private static final int UPPER_MASK = 0x80000000;
	private static final int LOWER_MASK = 0x7fffffff;

	private final int[] state = new int[N];
	private int index = N + 1;

	/**
	 * 정수 씨앗으로 만든다.
	 *
	 * @param seed 씨앗 — 음수는 절댓값과 같은 수열이다
	 */
	public PythonRandom(BigInteger seed) {
		BigInteger value = seed.abs();
		int words = value.signum() == 0 ? 1 : (value.bitLength() - 1) / 32 + 1;
		int[] key = new int[words];
		BigInteger mask = BigInteger.valueOf(0xffffffffL);
		for (int word = 0; word < words; word++) {
			key[word] = value.shiftRight(32 * word).and(mask).intValue();
		}
		initByArray(key);
	}

	/**
	 * {@code long} 씨앗으로 만든다.
	 *
	 * @param seed 씨앗
	 */
	public PythonRandom(long seed) {
		this(BigInteger.valueOf(seed));
	}

	private void initGenrand(int seed) {
		state[0] = seed;
		for (int i = 1; i < N; i++) {
			state[i] = 1812433253 * (state[i - 1] ^ (state[i - 1] >>> 30)) + i;
		}
		index = N;
	}

	private void initByArray(int[] key) {
		initGenrand(19650218);
		int i = 1;
		int j = 0;
		for (int k = Math.max(N, key.length); k > 0; k--) {
			state[i] = (state[i] ^ ((state[i - 1] ^ (state[i - 1] >>> 30)) * 1664525)) + key[j] + j;
			i++;
			j++;
			if (i >= N) {
				state[0] = state[N - 1];
				i = 1;
			}
			if (j >= key.length) {
				j = 0;
			}
		}
		for (int k = N - 1; k > 0; k--) {
			state[i] = (state[i] ^ ((state[i - 1] ^ (state[i - 1] >>> 30)) * 1566083941)) - i;
			i++;
			if (i >= N) {
				state[0] = state[N - 1];
				i = 1;
			}
		}
		state[0] = UPPER_MASK;
	}

	private int next32() {
		if (index >= N) {
			int k;
			for (k = 0; k < N - M; k++) {
				int y = (state[k] & UPPER_MASK) | (state[k + 1] & LOWER_MASK);
				state[k] = state[k + M] ^ (y >>> 1) ^ ((y & 1) == 0 ? 0 : MATRIX_A);
			}
			for (; k < N - 1; k++) {
				int y = (state[k] & UPPER_MASK) | (state[k + 1] & LOWER_MASK);
				state[k] = state[k + (M - N)] ^ (y >>> 1) ^ ((y & 1) == 0 ? 0 : MATRIX_A);
			}
			int y = (state[N - 1] & UPPER_MASK) | (state[0] & LOWER_MASK);
			state[N - 1] = state[M - 1] ^ (y >>> 1) ^ ((y & 1) == 0 ? 0 : MATRIX_A);
			index = 0;
		}
		int y = state[index++];
		y ^= y >>> 11;
		y ^= (y << 7) & 0x9d2c5680;
		y ^= (y << 15) & 0xefc60000;
		y ^= y >>> 18;
		return y;
	}

	/**
	 * {@code getrandbits(k)} — 32 이하의 비트 수만 받는다(도구가 쓰는 범위).
	 *
	 * @param bits 0 ~ 32
	 * @return 0 이상 {@code 2^bits} 미만
	 */
	public long getrandbits(int bits) {
		if (bits < 0 || bits > 32) {
			throw new IllegalArgumentException("비트 수는 0 ~ 32 다: " + bits);
		}
		if (bits == 0) {
			return 0;
		}
		return Integer.toUnsignedLong(next32()) >>> (32 - bits);
	}

	/**
	 * {@code random()} — 53비트 정밀도의 [0, 1) 실수.
	 *
	 * @return 0 이상 1 미만
	 */
	public double random() {
		long a = Integer.toUnsignedLong(next32()) >>> 5;
		long b = Integer.toUnsignedLong(next32()) >>> 6;
		return (a * 67108864.0 + b) * (1.0 / 9007199254740992.0);
	}

	/**
	 * {@code _randbelow(n)} — 비트 수만큼 뽑아 n 이상이면 다시 뽑는다.
	 *
	 * @param n 1 이상 {@code 2^32} 미만(비트 수가 32 이하)
	 * @return 0 이상 n 미만
	 */
	public long randbelow(long n) {
		if (n <= 0 || n >= (1L << 32)) {
			throw new IllegalArgumentException("범위 밖: " + n);
		}
		int bits = 64 - Long.numberOfLeadingZeros(n);
		long value = getrandbits(bits);
		while (value >= n) {
			value = getrandbits(bits);
		}
		return value;
	}

	/**
	 * {@code shuffle(x)} — 뒤에서부터 앞쪽 원소와 바꾼다.
	 *
	 * @param <T> 원소 꼴
	 * @param items 바꿀 수 있는 목록(그 자리에서 섞는다)
	 */
	public <T> void shuffle(List<T> items) {
		for (int i = items.size() - 1; i > 0; i--) {
			int j = (int) randbelow(i + 1L);
			T held = items.get(i);
			items.set(i, items.get(j));
			items.set(j, held);
		}
	}

	/**
	 * {@code choices(population, k=k)} — 무게 없이 복원 추출한다.
	 *
	 * @param <T> 원소 꼴
	 * @param population 모집단
	 * @param k 뽑을 수
	 * @return 뽑은 원소들
	 */
	public <T> List<T> choices(List<T> population, int k) {
		double n = population.size();
		List<T> picked = new ArrayList<>(k);
		for (int i = 0; i < k; i++) {
			picked.add(population.get((int) Math.floor(random() * n)));
		}
		return picked;
	}

	/**
	 * {@code sample(population, k)} — 비복원 추출. 모집단이 작으면 남은 원소 목록에서, 크면 뽑은 자리 집합으로 다시 뽑는다.
	 *
	 * @param <T> 원소 꼴
	 * @param population 모집단
	 * @param k 0 이상 모집단 크기 이하
	 * @return 뽑은 순서의 원소들
	 */
	public <T> List<T> sample(List<T> population, int k) {
		int n = population.size();
		if (k < 0 || k > n) {
			throw new IllegalArgumentException("모집단보다 크거나 음수인 표본: " + k);
		}
		long setSize = 21;
		if (k > 5) {
			setSize += (long) Math.pow(4, Math.ceil(Math.log(k * 3.0) / Math.log(4)));
		}
		List<T> result = new ArrayList<>(k);
		if (n <= setSize) {
			List<T> pool = new ArrayList<>(population);
			for (int i = 0; i < k; i++) {
				int j = (int) randbelow(n - i);
				result.add(pool.get(j));
				pool.set(j, pool.get(n - i - 1));
			}
		}
		else {
			Set<Integer> selected = new HashSet<>();
			for (int i = 0; i < k; i++) {
				int j = (int) randbelow(n);
				while (selected.contains(j)) {
					j = (int) randbelow(n);
				}
				selected.add(j);
				result.add(population.get(j));
			}
		}
		return result;
	}
}
