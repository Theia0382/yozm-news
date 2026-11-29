package net.yozmnews.clusterquality;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.yozmnews.clusterquality.common.Sample;
import net.yozmnews.clusterquality.event.ArticleLabels;
import net.yozmnews.clusterquality.storyline.Labels;
import net.yozmnews.clusterquality.storyline.Result;
import net.yozmnews.clusterquality.storyline.Seeds;
import net.yozmnews.clusterquality.storyline.Sheet;
import net.yozmnews.clusterquality.storyline.StorylineSample;

/**
 * 그대로 읽는 파일 — Python 판(tools/event-eval)이 쓴 {@code sample.json} · {@code seeds.json} · 결과 파일을 시험 자원
 * {@code python-written/} 에 두고 Java 판이 읽는다. 자원은 Python 판의 {@code write_sample} · {@code write_storyline_sample} ·
 * {@code draw_seeds}(시트 사건 1 ~ 40, 씨앗 20261111, 셋) · {@code write_seeds} 와 내보내기 시험의 결과를 {@code json.dump}
 * 로 쓴 것이다(외부 기준 구현의 출력).
 */
class PythonWrittenFilesTest {

	@TempDir
	Path directory;

	void copy(String resource, String name) throws IOException {
		try (InputStream input = getClass().getResourceAsStream("/python-written/" + resource)) {
			Files.copy(input, directory.resolve(name));
		}
	}

	static Sheet sheetOf(int count) {
		List<Sheet.SheetArticle> articles = new ArrayList<>();
		for (long event = 1; event <= count; event++) {
			articles.add(new Sheet.SheetArticle(event, 100 + event, Instant.parse("2026-11-04T00:00:00Z"), List.of("동아"), "t"));
		}
		return new Sheet(articles);
	}

	@Test
	void eventSampleIsRead() throws Exception {
		copy("event/sample.json", "sample.json");
		assertThat(Sample.read(directory, ArticleLabels.LABEL_RULE_VERSION))
			.isEqualTo(new Sample(2, LocalDate.of(2026, 11, 4), LocalDate.of(2026, 11, 5), "Asia/Seoul"));
	}

	@Test
	void storylineSampleIsRead() throws Exception {
		copy("storyline/sample.json", "sample.json");
		StorylineSample sample = StorylineSample.read(directory);
		assertThat(sample.period()).isEqualTo(new Sample(1, LocalDate.of(2026, 11, 4), LocalDate.of(2026, 11, 5), "Asia/Seoul"));
		assertThat(sample.dump()).isEqualTo(new StorylineSample.Snapshot("fixed.dump", "f".repeat(64)));
		assertThat(sample.lineage()).isEqualTo(new StorylineSample.Snapshot("lineage.dump", "e".repeat(64)));
	}

	@Test
	void seedsWrittenByPythonGrowWithTheSamePrefix() throws Exception {
		copy("storyline/seeds.json", "seeds.json");
		Sheet sheet = sheetOf(40);
		Seeds existing = Seeds.read(directory, sheet);
		assertThat(existing).isEqualTo(new Seeds(BigInteger.valueOf(20261111), List.of(15L, 17L, 27L)));
		// 같은 씨앗 값으로 늘리면 앞부분이 같다 — CPython 의 draw_seeds(시트, 5, 20261111) 은 (15, 17, 27, 40, 35)
		Seeds grown = Seeds.draw(sheet, 5, existing.seed());
		assertThat(grown.events()).containsExactly(15L, 17L, 27L, 40L, 35L);
		grown.write(directory, existing);
		assertThat(Seeds.read(directory, sheet)).isEqualTo(grown);
		// 큰 정수 씨앗도 같은 수열 — CPython 의 draw_seeds(시트, 3, 2**40 + 7) 은 (22, 18, 7)
		assertThat(Seeds.draw(sheet, 3, BigInteger.TWO.pow(40).add(BigInteger.valueOf(7))).events()).containsExactly(22L, 18L, 7L);
		// 늘린 씨앗의 라벨 틀
		assertThat(Labels.writeTemplates(directory, grown)).isEqualTo(5);
	}

	@Test
	void resultWrittenByPythonIsRead() throws Exception {
		copy("storyline/result.json", "result.json");
		Result result = Result.read(directory.resolve("result.json"));
		assertThat(result.storylines().keySet()).containsExactly("20", "21");
		assertThat(result.storylines().get("21")).isEqualTo(Set.of(103L, 104L, 199L));
		assertThat(result.relations()).hasSize(1);
		assertThat(result.big()).containsExactly(new Labels.BigMark("20", LocalDate.of(2026, 11, 4)));
	}
}
