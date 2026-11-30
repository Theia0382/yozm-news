package net.yozmnews.clusterquality;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * 진입점 — 첫 낱말이 없거나 모르면 사용법과 함께 2, 도움말은 0.
 */
class MainTest {

	@Test
	void helpExitsZero() {
		Run run = run("--help");
		assertThat(run.code()).isZero();
		assertThat(run.out()).startsWith("사용법: cluster-quality");
	}

	@Test
	void missingOrUnknownGroupExitsTwo() {
		assertThat(run().code()).isEqualTo(2);
		Run unknown = run("nothing");
		assertThat(unknown.code()).isEqualTo(2);
		assertThat(unknown.err()).contains("모르는 명령 묶음: nothing");
	}

	record Run(int code, String out, String err) {
	}

	static Run run(String... args) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ByteArrayOutputStream err = new ByteArrayOutputStream();
		int code = Main.run(args, Map.of(), new PrintStream(out, true, StandardCharsets.UTF_8),
			new PrintStream(err, true, StandardCharsets.UTF_8), Clock.systemUTC());
		return new Run(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
	}
}
