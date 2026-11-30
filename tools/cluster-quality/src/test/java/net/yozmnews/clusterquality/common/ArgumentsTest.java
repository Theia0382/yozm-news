package net.yozmnews.clusterquality.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigInteger;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * 명령 인자 — 전체 이름만 받고, 틀린 인자는 {@link Arguments.UsageError} 다.
 */
class ArgumentsTest {

	private static final Arguments.Option FROM = new Arguments.Option("--from", Arguments.Kind.DATE, true, false, "시작일");
	private static final Arguments.Option COUNT = new Arguments.Option("--count", Arguments.Kind.COUNT, false, false, "수");
	private static final Arguments.Option SEED = new Arguments.Option("--seed", Arguments.Kind.INTEGER, false, false, "씨앗");
	private static final Arguments.Option FLAG = new Arguments.Option("--big-branches", Arguments.Kind.FLAG, false, false,
		"표시");
	private static final Arguments.Command COMMAND = new Arguments.Command("seeds", "시험 명령",
		List.of(Arguments.DATA, FROM, COUNT, SEED, FLAG, Arguments.NOTE));

	@Test
	void readsDeclaredOptions() throws Exception {
		Arguments.Parsed parsed = Arguments.parse(COMMAND, List.of("--data", "/tmp/x", "--from=2026-11-04", "--count",
			"3", "--seed", "-12345678901234567890", "--big-branches", "--note", "a=1", "--note", "b=x=y"));
		assertThat((Path) parsed.get(Arguments.DATA)).isEqualTo(Path.of("/tmp/x"));
		assertThat((LocalDate) parsed.get(FROM)).isEqualTo(LocalDate.of(2026, 11, 4));
		assertThat((Integer) parsed.get(COUNT)).isEqualTo(3);
		assertThat((BigInteger) parsed.get(SEED)).isEqualTo(new BigInteger("-12345678901234567890"));
		assertThat(parsed.flag(FLAG)).isTrue();
		assertThat(parsed.<Map.Entry<String, String>>all(Arguments.NOTE)).containsExactly(Map.entry("a", "1"),
			Map.entry("b", "x=y"));
	}

	@Test
	void rejectsWrongOptions() {
		List<List<String>> wrong = List.of(
			List.of("--from", "2026-11-04"),
			List.of("--data", "x", "--from", "11/04"),
			List.of("--data", "x", "--from", "2026-11-04", "--count", "-1"),
			List.of("--data", "x", "--from", "2026-11-04", "--count", "a"),
			List.of("--data", "x", "--from", "2026-11-04", "--note", "novalue"),
			List.of("--data", "x", "--from", "2026-11-04", "--unknown", "1"),
			// 앞부분 약어는 받지 않는다
			List.of("--dat", "x", "--from", "2026-11-04"),
			List.of("--data", "x", "--data", "y", "--from", "2026-11-04"),
			List.of("--data"));
		for (List<String> args : wrong) {
			assertThatThrownBy(() -> Arguments.parse(COMMAND, args)).as(args.toString())
				.isInstanceOf(Arguments.UsageError.class);
		}
	}

	@Test
	void helpIsRecognised() throws Exception {
		assertThat(Arguments.parse(COMMAND, List.of("--help")).help()).isTrue();
		assertThat(Arguments.usage("cluster-quality storyline seeds", COMMAND)).startsWith(
			"사용법: cluster-quality storyline seeds --data 값 --from 값 [--count 값]");
	}
}
