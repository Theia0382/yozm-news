package net.yozmnews.clusterquality.storyline;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 계산 범위 — 시트의 기사와 그 기사가 든 덤프 사건.
 *
 * @param eventOf 기사 → 사건
 * @param published 기사 → 발행 시각
 * @param articlesOf 사건 → 기사들(사건 ID 순, 사건 안은 발행 시각 · 기사 ID 순)
 */
public record Universe(Map<Long, Long> eventOf, Map<Long, Instant> published, Map<Long, List<Long>> articlesOf) {

	/** 기사의 무게. */
	public enum Weighting {
		/** 기사마다 1 ÷ 그 사건의 시트 기사 수 — 사건 하나가 한 무게(주 지표). */
		EVENT,
		/** 기사마다 1(보조). */
		ARTICLE
	}

	/**
	 * 시트의 계산 범위.
	 *
	 * @param sheet 시트
	 * @return 계산 범위
	 */
	public static Universe of(Sheet sheet) {
		Map<Long, Long> eventOf = new TreeMap<>();
		Map<Long, Instant> published = new HashMap<>();
		Map<Long, List<Long>> articlesOf = new LinkedHashMap<>();
		sheet.events().forEach((eventId, members) -> {
			List<Long> ids = new ArrayList<>();
			for (Sheet.SheetArticle article : members) {
				eventOf.put(article.articleId(), eventId);
				published.put(article.articleId(), article.publishedAt());
				ids.add(article.articleId());
			}
			articlesOf.put(eventId, List.copyOf(ids));
		});
		return new Universe(eventOf, published, articlesOf);
	}

	/**
	 * 기사의 실수 무게.
	 *
	 * @param article 기사
	 * @param weighting 무게
	 * @return 1 또는 1 ÷ 사건 기사 수
	 */
	public double weight(long article, Weighting weighting) {
		return weighting == Weighting.ARTICLE ? 1.0 : 1.0 / articlesOf.get(eventOf.get(article)).size();
	}

	/**
	 * 기사들의 정확한 무게 합.
	 *
	 * @param articles 기사들
	 * @param weighting 무게
	 * @return 사건 가중이면 Σ(사건마다 든 기사 수 ÷ 사건 기사 수), 기사 가중이면 기사 수
	 */
	Fraction exactWeight(Iterable<Long> articles, Weighting weighting) {
		Map<Long, Long> perEvent = new HashMap<>();
		long count = 0;
		for (long article : articles) {
			perEvent.merge(eventOf.get(article), 1L, Long::sum);
			count++;
		}
		if (weighting == Weighting.ARTICLE) {
			return Fraction.of(count, 1);
		}
		Fraction total = Fraction.ZERO;
		for (Map.Entry<Long, Long> entry : perEvent.entrySet()) {
			total = total.plus(Fraction.of(entry.getValue(), articlesOf.get(entry.getKey()).size()));
		}
		return total;
	}
}
