package net.yozmnews.clusterquality.event;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.yozmnews.clusterquality.common.FakeServer;

/**
 * 가짜 운영자 API — 사건 목록 · 사건 상세 · 판정 기록 가운데 도구가 부르는 경로만 흉내 낸다. 사건 묶기 · 스토리라인 명령 시험이
 * 함께 쓰고, 스토리라인 내보내기 시험은 스토리라인 경로를 더한다({@link #serve} 를 덮는다).
 */
public class FakeAdmin {

	/** 운영자 토큰. */
	public static final String TOKEN = "test-token-6b1f0e";

	/** 기사 → 발행 시각 · 출처 · 제목. 107 은 그새 지운 기사(기사 정보 없음), 199 는 11-03 23:59 KST 라 표본 밖. */
	public final Map<Long, Object[]> articles = new HashMap<>(Map.of(
		101L, new Object[] {"2026-11-04T01:00:00Z", List.of("동아"), "첫 사건 기사 하나"},
		102L, new Object[] {"2026-11-04T02:00:00Z", List.of("경향"), "첫 사건 기사 둘"},
		103L, new Object[] {"2026-11-04T03:00:00Z", List.of("SBS"), "첫 사건 기사 셋"},
		104L, new Object[] {"2026-11-05T01:00:00Z", List.of("JTBC"), "둘째 사건 기사"},
		105L, new Object[] {"2026-11-05T02:00:00Z", List.of("동아"), "오늘의 주요 뉴스"},
		106L, new Object[] {"2026-11-05T03:00:00Z", List.of("SBS"), "라벨 밖 기사"},
		107L, new Object[] {"2026-11-05T04:00:00Z", null, null},
		199L, new Object[] {"2026-11-03T14:59:00Z", List.of("SBS"), "표본 앞날 기사"}));

	/** 사건 ID → 상태 · 기사. 13 은 10 에 합쳐졌다({@link #merged}). */
	public final Map<Long, Object[]> events = new HashMap<>(Map.of(10L, new Object[] {"OPEN", List.of(101L, 102L)},
		11L, new Object[] {"CLOSED", List.of(103L, 104L, 199L)}, 12L, new Object[] {"OPEN", List.of(105L, 106L, 107L)}));

	/** 합쳐진 사건 → 남는 사건. */
	public final Map<Long, Long> merged = Map.of(13L, 10L);

	/** 설정하면 모든 요청을 이 주소로 리디렉션한다. */
	public String redirectTo;

	/**
	 * 요청 하나에 응답한다.
	 *
	 * @param request 받은 요청
	 * @return 응답
	 */
	public FakeServer.Response serve(FakeServer.Request request) {
		if (redirectTo != null) {
			return new FakeServer.Response(302, Map.of("Location", redirectTo + request.path()), new byte[0], -1);
		}
		if (!("Bearer " + TOKEN).equals(request.authorization())) {
			return json(401, "application/json", "{\"title\": \"Unauthorized\"}");
		}
		Map<String, String> query = request.query();
		if ("2026-10-01".equals(query.get("from"))) {
			return json(400, "application/problem+json", "{\"title\": \"Bad Request\", \"detail\": \"기간은 31일까지다\"}");
		}
		String path = request.path();
		if (path.equals("/api/admin/events")) {
			Map<String, Object> page = new LinkedHashMap<>();
			if (!query.containsKey("afterId")) {
				page.put("events", List.of(Map.of("id", 12L), Map.of("id", 11L)));
				page.put("next", Map.of("lastArticleAt", "2026-11-05T04:00:00Z", "id", 11L));
			}
			else {
				page.put("events", List.of(Map.of("id", 10L), Map.of("id", 13L)));
				page.put("next", null);
			}
			return FakeServer.Response.json(page);
		}
		if (path.startsWith("/api/admin/events/")) {
			long requested = Long.parseLong(path.substring(path.lastIndexOf('/') + 1));
			long eventId = merged.getOrDefault(requested, requested);
			Object[] event = events.get(eventId);
			List<Object> rows = new ArrayList<>();
			for (Object member : (List<?>) event[1]) {
				Object[] article = articles.get((Long) member);
				Map<String, Object> row = new LinkedHashMap<>();
				row.put("articleId", member);
				row.put("publishedAt", article[0]);
				row.put("article", article[2] == null ? null : Map.of("title", article[2], "sources", article[1]));
				rows.add(row);
			}
			return FakeServer.Response.json(Map.of("id", eventId, "status", event[0], "articles", rows));
		}
		if (path.equals("/api/admin/event-judgements")) {
			Map<String, Object> criteria = Map.of("windowSeconds", 259200L, "upper", 0.80, "lower", 0.55, "store", 0.40,
				"probability", 0.50);
			Map<String, List<List<Object[]>>> days = Map.of(
				"2026-11-04", List.of(List.<Object[]>of(new Object[] {101L, "jev-a"})),
				"2026-11-05", List.of(List.<Object[]>of(new Object[] {999L, "jev-other"})),
				"2026-11-06", List.of(List.<Object[]>of(new Object[] {999L, "jev-other"}),
					List.<Object[]>of(new Object[] {104L, "jev-b"})),
				"2026-11-07", List.of(List.of()));
			List<List<Object[]>> pages = days.get(query.get("from"));
			int index = query.containsKey("afterId") ? 1 : 0;
			Map<String, Object> page = new LinkedHashMap<>();
			page.put("criteria", criteria);
			page.put("next", index + 1 < pages.size() ? Map.of("judgedAt", "2026-11-06T05:00:00Z", "id", 77L) : null);
			page.put("judgements", pages.get(index).stream()
				.map(row -> Map.of("articleId", row[0], "modelVersion", row[1])).toList());
			return FakeServer.Response.json(page);
		}
		return json(404, "application/json", "{\"title\": \"Not Found\"}");
	}

	/**
	 * JSON 글 응답.
	 *
	 * @param status 상태 코드
	 * @param contentType 형식
	 * @param body 본문
	 * @return 응답
	 */
	protected static FakeServer.Response json(int status, String contentType, String body) {
		return FakeServer.Response.of(status, contentType, body.getBytes(StandardCharsets.UTF_8));
	}
}
