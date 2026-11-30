package net.yozmnews.clusterquality.common;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 시트에 싣는 기사 — 표본 기간의 사건에 든 기사 가운데 기간 안이고 기사 정보가 있는 것. 사건 묶기 · 스토리라인 {@code sheet}
 * 가 함께 쓴다.
 *
 * @param placed 기사 → 사건 · 그 사건의 기사(읽은 순서)
 * @param removed 기사 정보가 없어 뺀 기사 수
 * @param outside 기간 밖이라 뺀 기사 수 — 사건 목록은 기간 안 기사가 있는 사건이고, 그 사건의 기간 밖 기사도 응답에 있다
 */
public record PeriodArticles(Map<Long, Placement> placed, int removed, int outside) {

	/**
	 * 기사 하나가 든 사건.
	 *
	 * @param eventId 사건 ID
	 * @param article 그 사건의 기사
	 */
	public record Placement(long eventId, AdminApi.EventArticle article) {
	}

	/**
	 * 표본 기간의 사건 상세 — 합쳐진 사건(요청과 다른 ID 의 응답)이 이미 받은 사건이면 건너뛴다.
	 *
	 * @param api 운영자 API
	 * @param sample 표본
	 * @return 사건 ID → 상세(읽은 순서)
	 * @throws ApiError 읽지 못했다
	 */
	public static Map<Long, AdminApi.EventDetail> collect(AdminApi api, Sample sample) throws ApiError {
		Map<Long, AdminApi.EventDetail> details = new LinkedHashMap<>();
		for (long eventId : api.eventIds(sample.start(), sample.end(), sample.zone())) {
			AdminApi.EventDetail detail = api.eventArticles(eventId);
			details.putIfAbsent(detail.eventId(), detail);
		}
		return details;
	}

	/**
	 * 기사 → 사건 · 그 사건의 기사.
	 *
	 * @param details 사건 상세
	 * @return 읽은 순서의 배정
	 * @throws MeasureError 한 기사가 두 사건에 나온다
	 */
	public static Map<Long, Placement> assignments(Map<Long, AdminApi.EventDetail> details) throws MeasureError {
		Map<Long, Placement> placed = new LinkedHashMap<>();
		for (AdminApi.EventDetail detail : details.values()) {
			for (AdminApi.EventArticle article : detail.articles()) {
				Placement already = placed.get(article.articleId());
				if (already != null && already.eventId() != detail.eventId()) {
					throw new MeasureError("기사 " + article.articleId() + " 가 사건 " + already.eventId() + " · "
						+ detail.eventId() + " 에 함께 나왔다 — 사건 묶기가 도는 중이면 대기가 빈 뒤 다시 잰다");
				}
				placed.put(article.articleId(), new Placement(detail.eventId(), article));
			}
		}
		return placed;
	}

	/**
	 * 표본 기간의 사건에 든 기사에서 기간 밖 기사와 기사 정보가 없는 기사를 뺀다.
	 *
	 * @param api 운영자 API
	 * @param sample 표본
	 * @return 시트에 싣는 기사
	 * @throws ApiError 읽지 못했다
	 * @throws MeasureError 한 기사가 두 사건에 나온다
	 */
	public static PeriodArticles of(AdminApi api, Sample sample) throws ApiError, MeasureError {
		Set<LocalDate> days = new HashSet<>(sample.days());
		Map<Long, Placement> placed = new LinkedHashMap<>();
		int removed = 0;
		int outside = 0;
		for (Map.Entry<Long, Placement> entry : assignments(collect(api, sample)).entrySet()) {
			AdminApi.EventArticle article = entry.getValue().article();
			if (!days.contains(sample.dayOf(article.publishedAt()))) {
				outside++;
			}
			else if (article.title() == null) {
				removed++;
			}
			else {
				placed.put(entry.getKey(), entry.getValue());
			}
		}
		return new PeriodArticles(placed, removed, outside);
	}
}
