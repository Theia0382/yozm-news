package net.yozmnews.clusterquality.common;

import static net.yozmnews.clusterquality.common.UsedFields.field;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.ConnectException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;

/**
 * 운영자 API 읽기 — 사건 · 판정 기록 · 스토리라인 · 큰 스토리라인.
 *
 * <p>스크립트용 운영자 토큰(Bearer)으로 읽는다. 리디렉션을 따르지 않는다 — 따르면 토큰이 리디렉션 대상(다른 호스트 포함)에
 * 실린다. 응답 필드는 {@link UsedFields#field} 로만 읽는다. 읽기가 어떻게 실패해도 {@link ApiError} 로 멈추고, 오류에 토큰
 * · 응답 본문을 싣지 않는다.
 */
public final class AdminApi {

	/** 운영자 토큰을 받는 환경 변수 — 배포 구성이 앱에 넘기는 이름과 같다. */
	public static final String TOKEN_ENV = "YOZMNEWS_ADMIN_TOKEN";

	/** 관계 판정의 답 — 응답 칸 이름, 이 순서로 확률을 싣는다. 같은 사안의 조각(sameMatter)은 그 답이 없는 문구 버전의 원본이면 없다. */
	public static final List<String> ANSWERS = List.of("none", "sameMatter", "secondPartOfFirst", "firstPartOfSecond",
		"firstLedToSecond", "secondLedToFirst");

	/** 판정 원본을 읽었다는 {@code reading} 값. */
	public static final String READ = "READ";

	private static final String EVENTS = "/api/admin/events";
	private static final String JUDGEMENTS = "/api/admin/event-judgements";
	private static final String STORYLINES = "/api/admin/storylines";
	private static final String BIG_STORYLINES = "/api/admin/big-storylines";

	private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(30);

	private static final Map<Integer, String> REASONS = Map.ofEntries(Map.entry(400, "Bad Request"),
		Map.entry(404, "Not Found"), Map.entry(405, "Method Not Allowed"), Map.entry(409, "Conflict"),
		Map.entry(422, "Unprocessable Content"), Map.entry(429, "Too Many Requests"),
		Map.entry(500, "Internal Server Error"), Map.entry(502, "Bad Gateway"), Map.entry(503, "Service Unavailable"),
		Map.entry(504, "Gateway Timeout"));

	private final String base;
	private final String token;
	private final Duration timeout;
	private final HttpClient client;

	/**
	 * 응답 대기 30초로 만든다.
	 *
	 * @param baseUrl 운영자 API 의 주소
	 * @param token 운영자 토큰
	 */
	public AdminApi(String baseUrl, String token) {
		this(baseUrl, token, DEFAULT_TIMEOUT);
	}

	/**
	 * 응답 대기를 정해 만든다.
	 *
	 * @param baseUrl 운영자 API 의 주소(끝의 {@code /} 는 뺀다)
	 * @param token 운영자 토큰
	 * @param timeout 요청 하나의 응답 대기
	 * @throws IllegalArgumentException 토큰이 비었다
	 */
	public AdminApi(String baseUrl, String token, Duration timeout) {
		if (token == null || token.isEmpty()) {
			throw new IllegalArgumentException("운영자 토큰이 비었다");
		}
		this.base = baseUrl.replaceAll("/+$", "");
		this.token = token;
		this.timeout = timeout;
		this.client = HttpClient.newBuilder()
			.followRedirects(HttpClient.Redirect.NEVER)
			.version(HttpClient.Version.HTTP_1_1)
			.connectTimeout(timeout)
			.build();
	}

	/**
	 * 사건에 배정된 기사 하나.
	 *
	 * @param articleId 기사 ID
	 * @param publishedAt 발행 시각
	 * @param title 제목 — 기사 정보가 없으면(그새 지운 기사) {@code null}
	 * @param sources 출처들 — 기사 정보가 없으면 빈 목록
	 */
	public record EventArticle(long articleId, Instant publishedAt, String title, List<String> sources) {
	}

	/**
	 * 사건 하나의 배정 기사.
	 *
	 * @param eventId 사건 ID — 합쳐진 사건이면 남는 사건
	 * @param status 사건 상태
	 * @param articles 배정 기사들
	 */
	public record EventDetail(long eventId, String status, List<EventArticle> articles) {
	}

	/**
	 * 지금 앱의 사건 배정 기준.
	 *
	 * @param windowSeconds 시간 창
	 * @param upper 위 기준
	 * @param lower 아래 기준
	 * @param store 저장 기준
	 * @param probability 확률 기준
	 */
	public record AssignmentCriteria(long windowSeconds, BigDecimal upper, BigDecimal lower, BigDecimal store,
		BigDecimal probability) {
	}

	/**
	 * 기간의 스토리라인 ID(목록 순서)와 지금 잇기 · 관계 기준(응답 그대로 — 결과 파일 {@code meta.linking}).
	 *
	 * @param ids 스토리라인 ID
	 * @param linking 잇기 기준
	 * @param relation 관계 기준
	 */
	public record StorylineList(List<Long> ids, Map<String, Object> linking, Map<String, Object> relation) {
	}

	/**
	 * 관계 판정 원본 — 확률의 방향은 first · second 기준. 읽지 못했으면({@code reading} 이 READ 가 아님) 확률이 {@code null}.
	 *
	 * @param judgementId 원본 ID
	 * @param first 첫째 스토리라인
	 * @param second 둘째 스토리라인
	 * @param modelVersion 판정 모델 버전
	 * @param reading 다시 읽은 결과
	 * @param probabilities {@link #ANSWERS} 순서의 답마다 확률(그 원본의 문구 버전에 없는 답은 {@code null}) — 읽지 못했으면 {@code null}
	 * @param firstOneMatter 첫째가 한 사안일 확률
	 * @param secondOneMatter 둘째가 한 사안일 확률
	 */
	public record RelationJudgement(long judgementId, long first, long second, String modelVersion, String reading,
		List<BigDecimal> probabilities, BigDecimal firstOneMatter, BigDecimal secondOneMatter) {
	}

	/**
	 * 스토리라인 관계.
	 *
	 * @param kind 종류
	 * @param source 앞 스토리라인
	 * @param target 뒤 스토리라인
	 * @param judgement 판정 원본 — 없으면 {@code null}
	 */
	public record StorylineRelation(String kind, long source, long target, RelationJudgement judgement) {
	}

	/**
	 * 물은 쌍 하나 — 상대와 마지막으로 물은 결말. 원본 ID 가 없으면 원본을 남기지 않는 결말, 있는데 원본이 없으면 지워진 원본.
	 *
	 * @param other 상대 스토리라인
	 * @param smallerEvents 작은 쪽의 사건 수
	 * @param outcome 결말
	 * @param askedAt 물은 시각
	 * @param judgementId 원본 ID 또는 {@code null}
	 * @param judgement 원본 또는 {@code null}
	 */
	public record AskedPair(long other, long smallerEvents, String outcome, Instant askedAt, Long judgementId,
		RelationJudgement judgement) {
	}

	/**
	 * 스토리라인 하나 — 남는 스토리라인 ID, 직접 가진 사건, 관계, 물은 쌍.
	 *
	 * @param storylineId 스토리라인 ID — 합쳐진 스토리라인이면 남는 쪽
	 * @param directEvents 직접 가진 사건
	 * @param relations 관계
	 * @param asked 물은 쌍
	 */
	public record StorylineDetail(long storylineId, List<Long> directEvents, List<StorylineRelation> relations,
		List<AskedPair> asked) {
	}

	/**
	 * 기간 안 기사가 있는 사건 ID — 목록을 커서로 끝까지 읽는다.
	 *
	 * @param start 시작일
	 * @param end 종료일
	 * @param zone 시간대
	 * @return 목록 순서의 사건 ID
	 * @throws ApiError 읽지 못했거나 같은 ID 가 두 번 왔다
	 */
	public List<Long> eventIds(LocalDate start, LocalDate end, String zone) throws ApiError {
		List<Long> ids = new ArrayList<>();
		Set<Long> seen = new HashSet<>();
		Map<String, String> cursor = Map.of();
		while (true) {
			Object page = get(EVENTS, period(start, end, zone, cursor));
			for (Object row : list(field(page, "EventListResponse", "events"), "EventListResponse", "events")) {
				long eventId = number(field(row, "EventRowResponse", "id"), "EventRowResponse", "id");
				if (!seen.add(eventId)) {
					throw new ApiError(EVENTS, null, "사건 " + eventId + " 가 목록에 두 번 나왔다 — 사건 묶기가 도는 중이면 끝난 뒤 다시 잰다");
				}
				ids.add(eventId);
			}
			Object following = field(page, "EventListResponse", "next");
			if (following == null) {
				return ids;
			}
			cursor = afterCursor(text(field(following, "EventCursorResponse", "lastArticleAt")),
				text(field(following, "EventCursorResponse", "id")));
		}
	}

	/**
	 * 사건 하나의 배정 기사. 합쳐진 사건이면 응답은 남는 사건이다(ID 가 요청과 다르다).
	 *
	 * @param eventId 사건 ID
	 * @return 사건 상세
	 * @throws ApiError 읽지 못했다
	 */
	public EventDetail eventArticles(long eventId) throws ApiError {
		Object detail = get(EVENTS + "/" + eventId, Map.of());
		List<EventArticle> articles = new ArrayList<>();
		for (Object row : list(field(detail, "EventDetailResponse", "articles"), "EventDetailResponse", "articles")) {
			Object summary = field(row, "EventArticleResponse", "article");
			List<String> sources = new ArrayList<>();
			if (summary != null) {
				for (Object source : list(field(summary, "ArticleSummaryResponse", "sources"), "ArticleSummaryResponse",
					"sources")) {
					sources.add(text(source));
				}
			}
			articles.add(new EventArticle(
				number(field(row, "EventArticleResponse", "articleId"), "EventArticleResponse", "articleId"),
				instant(field(row, "EventArticleResponse", "publishedAt"), "EventArticleResponse", "publishedAt"),
				summary == null ? null : text(field(summary, "ArticleSummaryResponse", "title")),
				List.copyOf(sources)));
		}
		return new EventDetail(number(field(detail, "EventDetailResponse", "id"), "EventDetailResponse", "id"),
			text(field(detail, "EventDetailResponse", "status")), List.copyOf(articles));
	}

	/**
	 * 지금 앱의 사건 배정 기준 — 판정 기록 응답이 함께 낸다(기간과 무관한 지금 값).
	 *
	 * @param day 조회할 날
	 * @param zone 시간대
	 * @return 배정 기준
	 * @throws ApiError 읽지 못했다
	 */
	public AssignmentCriteria assignmentCriteria(LocalDate day, String zone) throws ApiError {
		Object page = get(JUDGEMENTS, period(day, day, zone, Map.of()));
		Object criteria = field(page, "EventJudgementListResponse", "criteria");
		String schema = "AssignmentCriteriaResponse";
		return new AssignmentCriteria(number(field(criteria, schema, "windowSeconds"), schema, "windowSeconds"),
			decimal(field(criteria, schema, "upper"), schema, "upper"),
			decimal(field(criteria, schema, "lower"), schema, "lower"),
			decimal(field(criteria, schema, "store"), schema, "store"),
			decimal(field(criteria, schema, "probability"), schema, "probability"));
	}

	/**
	 * start ~ end 를 하루씩(판정 시각 기준 — 기간 상한에 걸리지 않게) 판정 기록을 끝까지 읽어, 주어진 기사의 행에 적힌 판정
	 * 모델 버전을 모은다.
	 *
	 * @param articleIds 모을 기사
	 * @param start 시작일
	 * @param end 종료일
	 * @param zone 시간대
	 * @return 모델 버전들
	 * @throws ApiError 읽지 못했거나 다음 쪽 커서가 나아가지 않는다
	 */
	public Set<String> judgementModels(Set<Long> articleIds, LocalDate start, LocalDate end, String zone)
		throws ApiError {
		Set<String> models = new HashSet<>();
		for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
			Map<String, String> cursor = Map.of();
			Set<List<String>> passed = new HashSet<>();
			while (true) {
				Object page = get(JUDGEMENTS, period(day, day, zone, cursor));
				for (Object row : list(field(page, "EventJudgementListResponse", "judgements"),
					"EventJudgementListResponse", "judgements")) {
					long articleId = number(field(row, "EventJudgementRowResponse", "articleId"),
						"EventJudgementRowResponse", "articleId");
					if (articleIds.contains(articleId)) {
						models.add(text(field(row, "EventJudgementRowResponse", "modelVersion")));
					}
				}
				Object following = field(page, "EventJudgementListResponse", "next");
				if (following == null) {
					break;
				}
				String judgedAt = text(field(following, "JudgementCursorResponse", "judgedAt"));
				String id = text(field(following, "JudgementCursorResponse", "id"));
				cursor = new LinkedHashMap<>();
				cursor.put("afterJudgedAt", judgedAt);
				cursor.put("afterId", id);
				if (!passed.add(List.of(judgedAt, id))) {
					throw new ApiError(JUDGEMENTS, null, day + " 판정 기록의 다음 쪽 커서가 나아가지 않는다");
				}
			}
		}
		return models;
	}

	/**
	 * 기간의 스토리라인 — 목록을 커서로 끝까지 읽는다. 기준은 첫 쪽의 값이다.
	 *
	 * @param start 시작일
	 * @param end 종료일
	 * @param zone 시간대
	 * @return ID 와 기준
	 * @throws ApiError 읽지 못했거나 같은 ID 가 두 번 왔다
	 */
	public StorylineList storylines(LocalDate start, LocalDate end, String zone) throws ApiError {
		List<Long> ids = new ArrayList<>();
		Set<Long> seen = new HashSet<>();
		Map<String, String> cursor = Map.of();
		Object first = null;
		while (true) {
			Object page = get(STORYLINES, period(start, end, zone, cursor));
			first = first == null ? page : first;
			for (Object row : list(field(page, "StorylineListResponse", "storylines"), "StorylineListResponse",
				"storylines")) {
				long storylineId = number(field(row, "StorylineRowResponse", "id"), "StorylineRowResponse", "id");
				if (!seen.add(storylineId)) {
					throw new ApiError(STORYLINES, null,
						"흐름 " + storylineId + " 가 목록에 두 번 나왔다 — 잇기가 도는 중이면 끝난 뒤 다시 낸다");
				}
				ids.add(storylineId);
			}
			Object following = field(page, "StorylineListResponse", "next");
			if (following == null) {
				break;
			}
			cursor = afterCursor(text(field(following, "StorylineCursorResponse", "lastArticleAt")),
				text(field(following, "StorylineCursorResponse", "id")));
		}
		Object linking = field(first, "StorylineListResponse", "linkingCriteria");
		Object relation = field(first, "StorylineListResponse", "relationCriteria");
		Map<String, Object> linkingJson = new LinkedHashMap<>();
		for (String name : UsedFields.FIELDS.get("LinkingCriteriaResponse")) {
			// 확률 기준만 null 일 수 있다 — 창 · 두 기준이 null 이면 크게 실패한다
			Object value = field(linking, "LinkingCriteriaResponse", name);
			linkingJson.put(name, name.equals("probability") ? JsonNumbers.optional(value) : JsonNumbers.of(value));
		}
		Map<String, Object> relationJson = new LinkedHashMap<>();
		for (String name : UsedFields.FIELDS.get("RelationCriteriaResponse")) {
			relationJson.put(name, JsonNumbers.of(field(relation, "RelationCriteriaResponse", name)));
		}
		return new StorylineList(List.copyOf(ids), linkingJson, relationJson);
	}

	/**
	 * 스토리라인 하나 — 합쳐진 스토리라인이면 응답은 남는 스토리라인이다(ID 가 요청과 다르다).
	 *
	 * @param storylineId 스토리라인 ID
	 * @return 스토리라인 상세
	 * @throws ApiError 읽지 못했다
	 */
	public StorylineDetail storylineDetail(long storylineId) throws ApiError {
		Object detail = get(STORYLINES + "/" + storylineId, Map.of());
		String schema = "StorylineDetailResponse";
		List<Long> direct = new ArrayList<>();
		for (Object event : list(field(detail, schema, "events"), schema, "events")) {
			if (Boolean.TRUE.equals(field(event, "StorylineEventResponse", "direct"))) {
				direct.add(number(field(event, "StorylineEventResponse", "id"), "StorylineEventResponse", "id"));
			}
		}
		List<StorylineRelation> relations = new ArrayList<>();
		for (Object relation : list(field(detail, schema, "relations"), schema, "relations")) {
			String relationSchema = "StorylineRelationResponse";
			relations.add(new StorylineRelation(text(field(relation, relationSchema, "kind")),
				number(field(relation, relationSchema, "sourceId"), relationSchema, "sourceId"),
				number(field(relation, relationSchema, "targetId"), relationSchema, "targetId"),
				judgement(field(relation, relationSchema, "judgement"))));
		}
		List<AskedPair> asked = new ArrayList<>();
		for (Object pair : list(field(detail, schema, "asked"), schema, "asked")) {
			String pairSchema = "StorylineAskedResponse";
			Object judgementId = field(pair, pairSchema, "judgementId");
			asked.add(new AskedPair(number(field(pair, pairSchema, "otherId"), pairSchema, "otherId"),
				number(field(pair, pairSchema, "smallerEvents"), pairSchema, "smallerEvents"),
				text(field(pair, pairSchema, "outcome")),
				instant(field(pair, pairSchema, "askedAt"), pairSchema, "askedAt"),
				judgementId == null ? null : number(judgementId, pairSchema, "judgementId"),
				judgement(field(pair, pairSchema, "judgement"))));
		}
		return new StorylineDetail(number(field(detail, schema, "id"), schema, "id"), List.copyOf(direct),
			List.copyOf(relations), List.copyOf(asked));
	}

	/**
	 * 그날 하루의 큰 스토리라인 ID — 지금 큰 판정 기준. 목록은 포함 나무마다 한 행이다.
	 *
	 * @param day 날
	 * @param zone 시간대
	 * @param branches 참이면 행 아래에 실린 큰 스토리라인도 행 바로 뒤에 넣는다
	 * @return 큰 스토리라인 ID
	 * @throws ApiError 읽지 못했거나 {@code branches} 가 목록이 아니다
	 */
	public List<Long> bigStorylines(LocalDate day, String zone, boolean branches) throws ApiError {
		Object page = get(BIG_STORYLINES, period(day, day, zone, Map.of()));
		List<Long> ids = new ArrayList<>();
		for (Object row : list(field(page, "BigStorylineListResponse", "storylines"), "BigStorylineListResponse",
			"storylines")) {
			ids.add(number(field(row, "BigStorylineRowResponse", "id"), "BigStorylineRowResponse", "id"));
			Object below = field(row, "BigStorylineRowResponse", "branches");
			if (branches) {
				List<Object> branchRows = Json.array(below);
				if (branchRows == null) {
					throw new ApiError("BigStorylineRowResponse", null, "branches 가 목록이 아니다");
				}
				for (Object branch : branchRows) {
					ids.add(number(field(branch, "BigStorylineRowResponse", "id"), "BigStorylineRowResponse", "id"));
				}
			}
		}
		return ids;
	}

	private static Map<String, String> period(LocalDate start, LocalDate end, String zone, Map<String, String> cursor) {
		Map<String, String> query = new LinkedHashMap<>();
		query.put("from", start.toString());
		query.put("to", end.toString());
		query.put("zone", zone);
		query.putAll(cursor);
		return query;
	}

	private static Map<String, String> afterCursor(String lastArticleAt, String id) {
		Map<String, String> cursor = new LinkedHashMap<>();
		cursor.put("afterLastArticleAt", lastArticleAt);
		cursor.put("afterId", id);
		return cursor;
	}

	private RelationJudgement judgement(Object value) throws ApiError {
		if (value == null) {
			return null;
		}
		String schema = "RelationJudgementResponse";
		String reading = text(field(value, schema, "reading"));
		List<BigDecimal> probabilities = null;
		if (reading.equals(READ)) {
			probabilities = new ArrayList<>();
			for (String answer : ANSWERS) {
				probabilities.add(optionalDecimal(field(value, schema, answer), schema, answer));
			}
			probabilities = java.util.Collections.unmodifiableList(probabilities);
		}
		return new RelationJudgement(number(field(value, schema, "id"), schema, "id"),
			number(field(value, schema, "firstId"), schema, "firstId"),
			number(field(value, schema, "secondId"), schema, "secondId"),
			text(field(value, schema, "modelVersion")), reading, probabilities,
			optionalDecimal(field(value, schema, "firstOneMatter"), schema, "firstOneMatter"),
			optionalDecimal(field(value, schema, "secondOneMatter"), schema, "secondOneMatter"));
	}

	private Object get(String path, Map<String, String> query) throws ApiError {
		StringJoiner joined = new StringJoiner("&");
		query.forEach((name, value) -> joined.add(URLEncoder.encode(name, StandardCharsets.UTF_8) + "="
			+ URLEncoder.encode(value, StandardCharsets.UTF_8)));
		String url = base + path + (query.isEmpty() ? "" : "?" + joined);
		HttpRequest request;
		try {
			request = HttpRequest.newBuilder(URI.create(url))
				.timeout(timeout)
				.header("Authorization", "Bearer " + token)
				.header("Accept", "application/json")
				.GET()
				.build();
		}
		catch (IllegalArgumentException error) {
			throw new ApiError(path, null, "연결 실패 — 주소를 읽을 수 없다");
		}
		return send(path, request);
	}

	private Object send(String path, HttpRequest request) throws ApiError {
		HttpResponse<byte[]> response;
		try {
			response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
		}
		catch (HttpConnectTimeoutException | ConnectException error) {
			throw new ApiError(path, null, "연결 실패 — " + error.getClass().getSimpleName());
		}
		catch (IOException error) {
			throw new ApiError(path, null, "응답을 끝까지 받지 못했다 — " + error.getClass().getSimpleName());
		}
		catch (InterruptedException error) {
			Thread.currentThread().interrupt();
			throw new ApiError(path, null, "응답을 기다리다 멈췄다");
		}
		int status = response.statusCode();
		if (status < 200 || status >= 300) {
			throw new ApiError(path, status, problemDetail(response));
		}
		try {
			return Json.parse(utf8(response.body()));
		}
		catch (CharacterCodingException | Json.MalformedException error) {
			throw new ApiError(path, null, "JSON 이 아닌 응답 — " + error.getClass().getSimpleName());
		}
	}

	private static String problemDetail(HttpResponse<byte[]> response) {
		int status = response.statusCode();
		if (status == 401 || status == 403) {
			return "운영자 토큰을 확인한다";
		}
		if (status >= 300 && status < 400) {
			return "리디렉션을 따르지 않는다 — --base-url 을 확인한다";
		}
		String contentType = response.headers().firstValue("Content-Type").orElse("");
		if (status >= 400 && status < 500 && contentType.contains("json")) {
			try {
				Map<String, Object> problem = Json.object(Json.parse(utf8(response.body())));
				if (problem != null && problem.get("detail") instanceof String detail && !detail.isEmpty()) {
					return detail;
				}
			}
			catch (CharacterCodingException | Json.MalformedException error) {
				// 설명을 읽지 못하면 상태의 이유 문구로 알린다
			}
		}
		return REASONS.getOrDefault(status, "요청이 실패했다");
	}

	private static String utf8(byte[] body) throws CharacterCodingException {
		return StandardCharsets.UTF_8.newDecoder()
			.onMalformedInput(CodingErrorAction.REPORT)
			.onUnmappableCharacter(CodingErrorAction.REPORT)
			.decode(ByteBuffer.wrap(body))
			.toString();
	}

	private static List<Object> list(Object value, String schema, String name) throws ApiError {
		List<Object> list = Json.array(value);
		if (list == null) {
			throw new ApiError(schema, null, name + " 가 목록이 아니다");
		}
		return list;
	}

	private static long number(Object value, String schema, String name) throws ApiError {
		Long number = Json.integer(value);
		if (number == null) {
			throw new ApiError(schema, null, name + " 가 정수가 아니다");
		}
		return number;
	}

	private static BigDecimal decimal(Object value, String schema, String name) throws ApiError {
		try {
			return JsonNumbers.decimal(value);
		}
		catch (IllegalArgumentException error) {
			throw new ApiError(schema, null, name + " 가 수가 아니다");
		}
	}

	private static BigDecimal optionalDecimal(Object value, String schema, String name) throws ApiError {
		return value == null ? null : decimal(value, schema, name);
	}

	private static Instant instant(Object value, String schema, String name) throws ApiError {
		try {
			return Instants.parse(text(value));
		}
		catch (DateTimeParseException error) {
			throw new ApiError(schema, null, name + " 를 시각으로 읽을 수 없다");
		}
	}

	private static String text(Object value) {
		return value instanceof String string ? string : String.valueOf(value);
	}
}
