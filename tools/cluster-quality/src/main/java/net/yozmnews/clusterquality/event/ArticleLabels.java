package net.yozmnews.clusterquality.event;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.yozmnews.clusterquality.common.DataFiles;
import net.yozmnews.clusterquality.common.Instants;
import net.yozmnews.clusterquality.common.Json;
import net.yozmnews.clusterquality.common.LabelError;
import net.yozmnews.clusterquality.common.Sample;

/**
 * 사건 묶기 표본의 라벨 파일 {@code articles.json} — 형식과 라벨 기준은 운영 안내가 설명한다. 이 파일은 인스턴스에 묶인
 * 데이터라 공개 저장소에 두지 않는다.
 *
 * <p>꼴은 {@code {"articles": [{"articleId", "publishedAt", "sources", "title", "event", "note"}]}} 이고 기사마다 한 줄이다.
 * {@code event} 는 정답 사건 표지 · {@value #EXCLUDED}(뺀 기사) · {@code null}(아직 붙이지 않음)이다.
 */
public final class ArticleLabels {

	/** 운영 안내 "라벨 기준"의 버전 — 운영 안내의 절 제목과 같아야 한다({@code LabelRuleTest} 가 대조한다). */
	public static final int LABEL_RULE_VERSION = 2;

	/** 라벨 파일 이름. */
	public static final String FILE = "articles.json";

	/** {@code event} 의 뺀 기사 표기. */
	public static final String EXCLUDED = "-";

	/** {@code note} 가 이 표시로 시작하면 애매한 기사다. */
	public static final String AMBIGUOUS_MARK = "?";

	private ArticleLabels() {
	}

	/**
	 * 라벨 시트에 쓸 기사 한 줄 — {@code event} 는 {@code null}, {@code note} 는 빈 문자열로 쓴다.
	 *
	 * @param articleId 기사 ID
	 * @param publishedAt 발행 시각(운영자 API 의 값 그대로)
	 * @param sources 출처들
	 * @param title 제목
	 */
	public record SheetRow(long articleId, Instant publishedAt, List<String> sources, String title) {
	}

	/**
	 * {@code articles.json} 의 기사 하나.
	 *
	 * @param articleId 기사 ID
	 * @param publishedAt 발행 시각
	 * @param sources 출처들
	 * @param event 정답 사건 표지 — 뺀 기사면 {@code null}
	 * @param ambiguous {@code note} 가 {@value #AMBIGUOUS_MARK} 로 시작한다
	 * @param title 제목(검토 화면만 읽는다)
	 * @param note 메모(앞뒤 공백을 뺀 것)
	 */
	public record ArticleLabel(long articleId, Instant publishedAt, List<String> sources, String event, boolean ambiguous,
		String title, String note) {
	}

	/**
	 * 라벨 시트를 쓴다.
	 *
	 * @param directory 표본 디렉터리
	 * @param rows 발행 시각 · 기사 ID 순의 기사
	 * @throws LabelError 이미 있다 — 라벨을 덮지 않는다
	 */
	public static void writeSheet(Path directory, List<SheetRow> rows) throws LabelError {
		List<Object> articles = new ArrayList<>();
		for (SheetRow row : rows) {
			Map<String, Object> article = new LinkedHashMap<>();
			article.put("articleId", row.articleId());
			article.put("publishedAt", Instants.format(row.publishedAt()));
			article.put("sources", row.sources());
			article.put("title", row.title());
			article.put("event", null);
			article.put("note", "");
			articles.add(article);
		}
		DataFiles.writeNew(directory.resolve(FILE), Json.writeRows(Map.of("articles", articles)));
	}

	/**
	 * {@code articles.json} 을 읽어 검증한다 — 꼴 · 기사 ID · 발행 시각 · 표본 날짜 · 빈 event · 겹치는 ID.
	 *
	 * @param directory 표본 디렉터리
	 * @param sample 표본
	 * @return 파일 순서의 기사
	 * @throws LabelError 어긋난 기사를 모두 담는다(위치는 {@code articles[번호]})
	 */
	public static List<ArticleLabel> read(Path directory, Sample sample) throws LabelError {
		Path path = directory.resolve(FILE);
		List<Object> rows = rows(path);
		List<String> problems = new ArrayList<>();
		List<ArticleLabel> labels = new ArrayList<>();
		Map<Long, Integer> seen = new HashMap<>();
		Set<LocalDate> days = new HashSet<>(sample.days());
		for (int index = 0; index < rows.size(); index++) {
			String where = FILE + ": articles[" + index + "]";
			Map<String, Object> row = Json.object(rows.get(index));
			if (row == null) {
				problems.add(where + ": 객체가 아니다");
				continue;
			}
			Long articleId = Json.integer(row.get("articleId"));
			if (articleId == null) {
				problems.add(where + ": 기사 ID 가 정수가 아니다 — " + row.get("articleId"));
				continue;
			}
			if (seen.containsKey(articleId)) {
				problems.add(where + ": 기사 " + articleId + " 가 articles[" + seen.get(articleId) + "] 에도 있다");
				continue;
			}
			seen.put(articleId, index);
			Instant publishedAt;
			try {
				publishedAt = Instants.parse((String) row.get("publishedAt"));
			}
			catch (ClassCastException | NullPointerException | DateTimeParseException error) {
				problems.add(where + ": 기사 " + articleId + " 의 발행 시각을 읽을 수 없다 — " + row.get("publishedAt"));
				continue;
			}
			LocalDate day = sample.dayOf(publishedAt);
			if (!days.contains(day)) {
				problems.add(where + ": 기사 " + articleId + " 의 발행일 " + day + " 이 표본 밖이다");
				continue;
			}
			Object rawEvent = row.get("event");
			if (rawEvent != null && !(rawEvent instanceof String)) {
				problems.add(where + ": 기사 " + articleId + " 의 event 가 문자열이 아니다");
				continue;
			}
			String event = rawEvent == null ? "" : ((String) rawEvent).strip();
			if (event.isEmpty()) {
				problems.add(where + ": 기사 " + articleId + " 의 event 가 비었다");
				continue;
			}
			List<String> sources = strings(row.get("sources"));
			if (sources == null) {
				problems.add(where + ": 기사 " + articleId + " 의 sources 가 문자열 배열이 아니다");
				continue;
			}
			Object rawNote = row.getOrDefault("note", "");
			Object rawTitle = row.getOrDefault("title", "");
			if (!(rawNote instanceof String note) || !(rawTitle instanceof String title)) {
				problems.add(where + ": 기사 " + articleId + " 의 title · note 가 문자열이 아니다");
				continue;
			}
			labels.add(new ArticleLabel(articleId, publishedAt, sources, event.equals(EXCLUDED) ? null : event,
				note.strip().startsWith(AMBIGUOUS_MARK), title, note.strip()));
		}
		if (!problems.isEmpty()) {
			throw new LabelError(problems);
		}
		if (labels.isEmpty()) {
			throw new LabelError(FILE + ": 기사가 없다");
		}
		return labels;
	}

	private static List<Object> rows(Path path) throws LabelError {
		if (!Files.isRegularFile(path)) {
			throw new LabelError(path + " 가 없다");
		}
		Map<String, Object> raw;
		try {
			raw = Json.object(Json.read(path));
		}
		catch (IOException | Json.MalformedException error) {
			throw new LabelError(FILE + ": 읽을 수 없다 — " + error.getMessage());
		}
		List<Object> rows = raw == null ? null : Json.array(raw.get("articles"));
		if (rows == null) {
			throw new LabelError(FILE + ": articles 가 배열이 아니다");
		}
		return rows;
	}

	/**
	 * 문자열 배열의 원소를 앞뒤 공백을 빼고 빈 것을 버린다.
	 *
	 * @param value 읽은 값
	 * @return 문자열 목록 — 문자열 배열이 아니면 {@code null}
	 */
	static List<String> strings(Object value) {
		List<Object> items = Json.array(value);
		if (items == null) {
			return null;
		}
		List<String> strings = new ArrayList<>();
		for (Object item : items) {
			if (!(item instanceof String text)) {
				return null;
			}
			if (!text.strip().isEmpty()) {
				strings.add(text.strip());
			}
		}
		return List.copyOf(strings);
	}
}
