package net.yozmnews.clusterquality.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.yozmnews.clusterquality.common.LabelError;
import net.yozmnews.clusterquality.common.Sample;
import net.yozmnews.clusterquality.event.ArticleLabels.ArticleLabel;

/**
 * {@code articles.json} 의 형식과 검증.
 */
class ArticleLabelsTest {

	static final Sample SAMPLE = new Sample(2, LocalDate.of(2026, 11, 4), LocalDate.of(2026, 11, 5), "Asia/Seoul");

	@TempDir
	Path directory;

	void write(String rows) throws Exception {
		Files.writeString(directory.resolve("articles.json"), "{\"articles\": [\n" + rows + "\n]}\n");
	}

	@Test
	void validSheet() throws Exception {
		write("""
			{"articleId": 1, "publishedAt": "2026-11-03T15:00:00Z", "sources": ["동아", " SBS ", ""], "title": "제목 하나", "event": " a ", "note": ""},
			{"articleId": 2, "publishedAt": "2026-11-05T14:59:59Z", "sources": ["경향"], "title": "제목 둘", "event": "-", "note": " ? 묶음 기사"}""");
		assertThat(ArticleLabels.read(directory, SAMPLE)).containsExactly(
			new ArticleLabel(1, Instant.parse("2026-11-03T15:00:00Z"), List.of("동아", "SBS"), "a", false, "제목 하나", ""),
			new ArticleLabel(2, Instant.parse("2026-11-05T14:59:59Z"), List.of("경향"), null, true, "제목 둘", "? 묶음 기사"));
	}

	@Test
	void dayBoundaryInSampleZone() throws Exception {
		// 11-03 23:59 KST = 11-03 14:59Z 는 표본(11-04 ~ 05 KST) 밖, 11-04 00:00 KST = 11-03 15:00Z 는 안
		write("{\"articleId\": 1, \"publishedAt\": \"2026-11-03T14:59:00Z\", \"sources\": [\"동아\"], \"title\": \"t\", \"event\": \"a\", \"note\": \"\"}");
		assertThatThrownBy(() -> ArticleLabels.read(directory, SAMPLE)).isInstanceOf(LabelError.class)
			.hasMessageContaining("articles.json: articles[0]: 기사 1 의 발행일 2026-11-03 이 표본 밖이다");
		write("{\"articleId\": 1, \"publishedAt\": \"2026-11-03T15:00:00Z\", \"sources\": [\"동아\"], \"title\": \"t\", \"event\": \"a\", \"note\": \"\"}");
		assertThat(ArticleLabels.read(directory, SAMPLE)).hasSize(1);
	}

	@Test
	void problemsAreReportedWithPositions() throws Exception {
		write("""
			{"articleId": 1, "publishedAt": "2026-11-04T01:00:00Z", "sources": ["동아"], "title": "t", "event": null, "note": ""},
			{"articleId": 2, "publishedAt": "2026-11-04T01:00:00Z", "sources": ["동아"], "title": "t", "event": "a", "note": ""},
			{"articleId": 2, "publishedAt": "2026-11-04T01:00:00Z", "sources": ["동아"], "title": "t", "event": "a", "note": ""},
			{"articleId": "x", "publishedAt": "2026-11-04T01:00:00Z", "sources": ["동아"], "title": "t", "event": "a", "note": ""},
			{"articleId": 3, "publishedAt": "2026-11-04T01:00:00", "sources": ["동아"], "title": "t", "event": "a", "note": ""},
			{"articleId": 4, "publishedAt": "2026-11-04T01:00:00Z", "sources": "동아", "title": "t", "event": "a", "note": ""},
			{"articleId": 5, "publishedAt": "2026-11-04T01:00:00Z", "sources": ["동아"], "title": "t", "event": " ", "note": ""},
			7""");
		assertThatThrownBy(() -> ArticleLabels.read(directory, SAMPLE)).isInstanceOf(LabelError.class)
			.extracting(error -> ((LabelError) error).problems()).isEqualTo(List.of(
				"articles.json: articles[0]: 기사 1 의 event 가 비었다",
				"articles.json: articles[2]: 기사 2 가 articles[1] 에도 있다",
				"articles.json: articles[3]: 기사 ID 가 정수가 아니다 — x",
				"articles.json: articles[4]: 기사 3 의 발행 시각을 읽을 수 없다 — 2026-11-04T01:00:00",
				"articles.json: articles[5]: 기사 4 의 sources 가 문자열 배열이 아니다",
				"articles.json: articles[6]: 기사 5 의 event 가 비었다",
				"articles.json: articles[7]: 객체가 아니다"));
	}

	@Test
	void wrongShapeOrMissingFile() throws Exception {
		assertThatThrownBy(() -> ArticleLabels.read(directory, SAMPLE)).isInstanceOf(LabelError.class)
			.hasMessageContaining("가 없다");
		Files.writeString(directory.resolve("articles.json"), "{\"rows\": []}");
		assertThatThrownBy(() -> ArticleLabels.read(directory, SAMPLE)).isInstanceOf(LabelError.class)
			.hasMessage("articles.json: articles 가 배열이 아니다");
		Files.writeString(directory.resolve("articles.json"), "{\"articles\": [");
		assertThatThrownBy(() -> ArticleLabels.read(directory, SAMPLE)).isInstanceOf(LabelError.class)
			.hasMessageStartingWith("articles.json: 읽을 수 없다");
		Files.writeString(directory.resolve("articles.json"), "{\"articles\": []}");
		assertThatThrownBy(() -> ArticleLabels.read(directory, SAMPLE)).isInstanceOf(LabelError.class)
			.hasMessage("articles.json: 기사가 없다");
	}
}
