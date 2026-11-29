package net.yozmnews.clusterquality.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

/**
 * CPython {@code random.Random} 이식 — 오라클은 CPython 3.15.2 로 뽑은 수열 리터럴이다(외부 기준 구현).
 */
class PythonRandomTest {

	@Test
	void getrandbitsAndRandomMatchCpython() {
		assertSequence(new PythonRandom(0), new long[] {3626764237L, 1654615998L, 3255389356L}, 0.890243920837131,
			0.04048437818077755);
		assertSequence(new PythonRandom(1), new long[] {577090037L, 2444712010L, 3639700191L}, 0.8022650611681835,
			0.06310682188770933);
		assertSequence(new PythonRandom(20261111), new long[] {1908776287L, 3796174271L, 4159992305L},
			0.2678736250505246, 0.15654788507725348);
		// 2^70 + 12345 — 32비트 조각 셋으로 씨앗을 넣는다
		assertSequence(new PythonRandom(BigInteger.TWO.pow(70).add(BigInteger.valueOf(12345))),
			new long[] {4124372728L, 1880144277L, 4058479540L}, 0.8844941788743469, 0.7125976734356133);
	}

	@Test
	void negativeSeedUsesItsAbsoluteValue() {
		long[] bits = {2675342405L, 1097127993L, 3185950873L};
		assertSequence(new PythonRandom(-5), bits, 0.35853551175589526, 0.6904468457583358);
		// 대조 leg — 양수 5 도 같은 수열
		assertSequence(new PythonRandom(5), bits, 0.35853551175589526, 0.6904468457583358);
	}

	@Test
	void randbelowMatchesCpython() {
		PythonRandom random = new PythonRandom(3);
		assertThat(List.of(random.randbelow(1), random.randbelow(2), random.randbelow(3), random.randbelow(1000),
			random.randbelow(1000000))).containsExactly(0L, 0L, 1L, 937L, 633256L);
	}

	@Test
	void shuffleMatchesCpython() {
		List<Integer> items = new ArrayList<>(IntStream.range(0, 10).boxed().toList());
		new PythonRandom(7).shuffle(items);
		assertThat(items).containsExactly(8, 3, 1, 4, 7, 0, 9, 6, 2, 5);
	}

	@Test
	void choicesMatchCpython() {
		List<Integer> population = IntStream.range(0, 10).boxed().toList();
		assertThat(new PythonRandom(20261111).choices(population, 8)).containsExactly(4, 9, 3, 4, 8, 8, 1, 7);
	}

	@Test
	void sampleMatchesCpythonOnBothBranches() {
		// 모집단이 작으면 남은 원소 목록(10 · 4 와 50 · 10), 크면 뽑은 자리 집합(30 · 4 와 100 · 10)
		assertThat(sample(10, 4)).containsExactly(1, 0, 4, 9);
		assertThat(sample(30, 4)).containsExactly(20, 3, 0, 23);
		assertThat(sample(50, 10)).containsExactly(40, 7, 1, 17, 15, 14, 8, 6, 34, 5);
		assertThat(sample(100, 10)).containsExactly(81, 14, 3, 94, 35, 31, 28, 17, 13, 86);
	}

	private static List<Integer> sample(int n, int k) {
		return new PythonRandom(42).sample(IntStream.range(0, n).boxed().toList(), k);
	}

	private static void assertSequence(PythonRandom random, long[] bits, double first, double second) {
		assertThat(new long[] {random.getrandbits(32), random.getrandbits(32), random.getrandbits(32)})
			.containsExactly(bits);
		assertThat(random.random()).isEqualTo(first);
		assertThat(random.random()).isEqualTo(second);
	}
}
