package net.yozmnews.clusterquality.storyline;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import net.yozmnews.clusterquality.common.CodePoints;
import net.yozmnews.clusterquality.common.DataFiles;
import net.yozmnews.clusterquality.common.Instants;
import net.yozmnews.clusterquality.common.Json;
import net.yozmnews.clusterquality.common.LabelError;

/**
 * 스토리라인 시트 {@code sheet.json} — 고정 덤프의 사건과 그 사건의 기간 안 기사. 기사가 없는 사건은 없다.
 *
 * <p>꼴은 {@code {"events": [{"eventId", "firstPublishedAt", "lastPublishedAt", "sources", "title", "articles": [...]}]}}
 * 이고 사건마다 한 줄이다. 사건은 첫 기사 시각 순, 사건 안의 기사는 발행 시각 순이다.
 *
 * @param articles 시트의 기사 전부
 */
public record Sheet(List<SheetArticle> articles) {

	/** 시트 파일 이름. */
	public static final String FILE = "sheet.json";

	/**
	 * 시트의 기사 한 줄 — 고정 덤프에서 그 기사가 든 사건.
	 *
	 * @param eventId 사건 ID
	 * @param articleId 기사 ID
	 * @param publishedAt 발행 시각
	 * @param sources 출처들
	 * @param title 제목
	 */
	public record SheetArticle(long eventId, long articleId, Instant publishedAt, List<String> sources, String title) {
	}

	private static final Comparator<SheetArticle> BY_TIME = Comparator.comparing(SheetArticle::publishedAt)
		.thenComparingLong(SheetArticle::articleId);

	/**
	 * 사건 ID 순, 사건 안의 기사는 발행 시각 · 기사 ID 순.
	 *
	 * @return 사건 → 기사들
	 */
	public Map<Long, List<SheetArticle>> events() {
		Map<Long, List<SheetArticle>> grouped = new TreeMap<>();
		for (SheetArticle article : articles) {
			grouped.computeIfAbsent(article.eventId(), key -> new ArrayList<>()).add(article);
		}
		Map<Long, List<SheetArticle>> events = new LinkedHashMap<>();
		grouped.forEach((eventId, members) -> {
			List<SheetArticle> sorted = new ArrayList<>(members);
			sorted.sort(BY_TIME);
			events.put(eventId, List.copyOf(sorted));
		});
		return events;
	}

	/**
	 * 시트를 쓴다 — 사건마다 한 줄, 첫 기사 시각 순.
	 *
	 * @param directory 표본 디렉터리
	 * @throws LabelError 이미 있다 — 덮지 않는다
	 */
	public void write(Path directory) throws LabelError {
		Map<Long, List<SheetArticle>> events = events();
		List<Long> order = new ArrayList<>(events.keySet());
		order.sort(Comparator.<Long, Instant>comparing(eventId -> events.get(eventId).getFirst().publishedAt())
			.thenComparing(Comparator.naturalOrder()));
		List<Object> rows = new ArrayList<>();
		for (long eventId : order) {
			List<SheetArticle> members = events.get(eventId);
			Set<String> sources = new TreeSet<>(CodePoints.ORDER);
			members.forEach(article -> sources.addAll(article.sources()));
			List<Object> articleRows = new ArrayList<>();
			for (SheetArticle article : members) {
				Map<String, Object> row = new LinkedHashMap<>();
				row.put("articleId", article.articleId());
				row.put("publishedAt", Instants.format(article.publishedAt()));
				row.put("sources", article.sources());
				row.put("title", article.title());
				articleRows.add(row);
			}
			Map<String, Object> row = new LinkedHashMap<>();
			row.put("eventId", eventId);
			row.put("firstPublishedAt", Instants.format(members.getFirst().publishedAt()));
			row.put("lastPublishedAt", Instants.format(members.getLast().publishedAt()));
			row.put("sources", List.copyOf(sources));
			row.put("title", members.getFirst().title());
			row.put("articles", articleRows);
			rows.add(row);
		}
		DataFiles.writeNew(directory.resolve(FILE), Json.writeRows(Map.of("events", rows)));
	}

	/**
	 * 시트를 읽어 검증한다 — 꼴 · 정수 · 시각 · 표본 날짜 · 기사 · 사건 중복 · 기사 없는 사건.
	 *
	 * @param directory 표본 디렉터리
	 * @param sample 표본
	 * @return 시트
	 * @throws LabelError 어긋난 곳을 모두 담는다(위치는 {@code events[번호]})
	 */
	public static Sheet read(Path directory, StorylineSample sample) throws LabelError {
		Path path = directory.resolve(FILE);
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
		List<Object> rows = raw == null ? null : Json.array(raw.get("events"));
		if (rows == null) {
			throw new LabelError(FILE + ": events 가 배열이 아니다");
		}
		List<String> problems = new ArrayList<>();
		List<SheetArticle> articles = new ArrayList<>();
		Map<Long, String> seenArticles = new HashMap<>();
		Set<Long> seenEvents = new HashSet<>();
		Set<LocalDate> days = new HashSet<>(sample.period().days());
		for (int index = 0; index < rows.size(); index++) {
			String where = FILE + ": events[" + index + "]";
			Map<String, Object> row = Json.object(rows.get(index));
			Long eventId = row == null ? null : Json.integer(row.get("eventId"));
			List<Object> members = row == null ? null : Json.array(row.get("articles"));
			if (eventId == null || members == null) {
				problems.add(where + ": eventId(정수) · articles(배열)가 아니다");
				continue;
			}
			if (!seenEvents.add(eventId)) {
				problems.add(where + ": 사건 " + eventId + " 줄이 둘이다");
				continue;
			}
			if (members.isEmpty()) {
				problems.add(where + ": 사건 " + eventId + " 에 기사가 없다");
				continue;
			}
			for (int item = 0; item < members.size(); item++) {
				String at = where + ".articles[" + item + "]";
				Map<String, Object> member = Json.object(members.get(item));
				Long articleId = member == null ? null : Json.integer(member.get("articleId"));
				if (articleId == null) {
					problems.add(at + ": 기사 ID 가 정수가 아니다");
					continue;
				}
				if (seenArticles.containsKey(articleId)) {
					problems.add(at + ": 기사 " + articleId + " 가 " + seenArticles.get(articleId) + " 에도 있다");
					continue;
				}
				seenArticles.put(articleId, at.substring(FILE.length() + 2));
				Instant publishedAt;
				try {
					publishedAt = Instants.parse((String) member.get("publishedAt"));
				}
				catch (ClassCastException | NullPointerException | DateTimeParseException error) {
					problems.add(at + ": 기사 " + articleId + " 의 발행 시각을 읽을 수 없다 — " + member.get("publishedAt"));
					continue;
				}
				LocalDate day = sample.period().dayOf(publishedAt);
				if (!days.contains(day)) {
					problems.add(at + ": 기사 " + articleId + " 의 발행일 " + day + " 이 표본 밖이다");
					continue;
				}
				List<String> sources = Json.strings(member.get("sources"));
				if (sources == null || !(member.getOrDefault("title", "") instanceof String title)) {
					problems.add(at + ": 기사 " + articleId + " 의 sources · title 꼴이 맞지 않다");
					continue;
				}
				articles.add(new SheetArticle(eventId, articleId, publishedAt, sources, title));
			}
		}
		if (!problems.isEmpty()) {
			throw new LabelError(problems);
		}
		if (articles.isEmpty()) {
			throw new LabelError(FILE + ": 기사가 없다");
		}
		return new Sheet(List.copyOf(articles));
	}
}
