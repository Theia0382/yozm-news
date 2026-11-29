package net.yozmnews.clusterquality.common;

import static java.util.Map.entry;

import java.util.List;
import java.util.Map;

/**
 * 도구가 읽는 운영자 API 응답 필드 — 응답 계약의 정본은 저장소의 {@code api/openapi.json} 이다.
 *
 * <p>응답 필드는 {@link #field} 로만 읽는다. 그래서 이 목록이 실제로 읽는 필드 전부이고, 시험 {@code ContractTest} 가 이
 * 목록을 명세의 스키마와 대조한다.
 */
public final class UsedFields {

	/** 스키마 이름 → 도구가 읽는 필드. */
	public static final Map<String, List<String>> FIELDS = Map.ofEntries(
		entry("EventListResponse", List.of("events", "next")),
		entry("EventRowResponse", List.of("id")),
		entry("EventCursorResponse", List.of("lastArticleAt", "id")),
		entry("EventDetailResponse", List.of("id", "status", "articles")),
		entry("EventArticleResponse", List.of("articleId", "article", "publishedAt")),
		entry("ArticleSummaryResponse", List.of("title", "sources")),
		entry("EventJudgementListResponse", List.of("criteria", "judgements", "next")),
		entry("EventJudgementRowResponse", List.of("articleId", "modelVersion")),
		entry("JudgementCursorResponse", List.of("judgedAt", "id")),
		entry("AssignmentCriteriaResponse", List.of("windowSeconds", "upper", "lower", "store", "probability")),
		entry("StorylineListResponse", List.of("storylines", "next", "linkingCriteria", "relationCriteria")),
		entry("StorylineRowResponse", List.of("id")),
		entry("StorylineCursorResponse", List.of("lastArticleAt", "id")),
		entry("LinkingCriteriaResponse", List.of("windowSeconds", "lower", "upper", "probability")),
		entry("RelationCriteriaResponse", List.of("probability", "oneMatter", "minEvents", "candidateScore",
			"windowSeconds", "mergeProbability")),
		entry("StorylineDetailResponse", List.of("id", "events", "relations", "asked")),
		entry("StorylineEventResponse", List.of("id", "direct")),
		entry("StorylineRelationResponse", List.of("kind", "sourceId", "targetId", "judgement")),
		entry("StorylineAskedResponse", List.of("otherId", "smallerEvents", "outcome", "askedAt", "judgementId",
			"judgement")),
		entry("RelationJudgementResponse", List.of("id", "firstId", "secondId", "modelVersion", "reading", "none",
			"sameMatter", "secondPartOfFirst", "firstPartOfSecond", "firstLedToSecond", "secondLedToFirst",
			"firstOneMatter", "secondOneMatter")),
		entry("BigStorylineListResponse", List.of("storylines")),
		entry("BigStorylineRowResponse", List.of("id", "branches")));

	private UsedFields() {
	}

	/**
	 * 응답 객체의 필드 하나.
	 *
	 * @param value 응답 값
	 * @param schema 응답 스키마 이름
	 * @param name 필드 이름
	 * @return 필드 값({@code null} 일 수 있다)
	 * @throws IllegalStateException {@link #FIELDS} 에 없는 필드를 읽으려 했다 — 코드 결함
	 * @throws ApiError 응답이 객체가 아니거나 필드가 없다
	 */
	public static Object field(Object value, String schema, String name) throws ApiError {
		if (!FIELDS.getOrDefault(schema, List.of()).contains(name)) {
			throw new IllegalStateException(schema + "." + name + " 는 USED_FIELDS 에 없다");
		}
		Map<String, Object> object = Json.object(value);
		if (object == null || !object.containsKey(name)) {
			throw new ApiError(schema, null, "응답에 " + name + " 가 없다");
		}
		return object.get(name);
	}
}
