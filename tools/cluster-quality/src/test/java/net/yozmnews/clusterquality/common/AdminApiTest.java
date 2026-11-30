package net.yozmnews.clusterquality.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

/**
 * 운영자 API 읽기 — 응답은 {@link UsedFields} 를 거쳐서만 읽고(그래야 계약 대조 {@code ContractTest} 가 실제로 읽는 필드를
 * 덮는다), 읽기가 어떻게 실패해도 {@link ApiError} 로 멈춘다.
 */
class AdminApiTest {

	private static final LocalDate DAY = LocalDate.of(2026, 11, 4);
	private static final String ZONE = "Asia/Seoul";
	private static final Map<String, Object> CRITERIA = Map.of("windowSeconds", 259200L, "upper", 0.80, "lower", 0.55,
		"store", 0.40, "probability", 0.50);

	@Test
	void listedFieldIsRead() throws Exception {
		assertThat(UsedFields.FIELDS.get("EventArticleResponse")).contains("articleId");
		assertThat(UsedFields.field(Map.of("articleId", 7L), "EventArticleResponse", "articleId")).isEqualTo(7L);
	}

	@Test
	void unlistedFieldFails() {
		assertThatThrownBy(() -> UsedFields.field(Map.of("score", 0.9), "EventArticleResponse", "score"))
			.isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> UsedFields.field(Map.of("id", 1L), "NoSuchResponse", "id"))
			.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void listedFieldMissingFromResponse() {
		assertThatThrownBy(() -> UsedFields.field(Map.of(), "EventArticleResponse", "articleId"))
			.isInstanceOf(ApiError.class);
	}

	@Test
	void pagesAreReadToTheEnd() throws Exception {
		// 대조 leg — 커서가 나아가면 쪽을 끝까지 읽는다
		Map<String, Object> first = new HashMap<>(Map.of("criteria", CRITERIA, "judgements",
			List.of(Map.of("articleId", 1L, "modelVersion", "jev-a")), "next",
			Map.of("judgedAt", "2026-11-04T01:00:00Z", "id", 5L)));
		Map<String, Object> second = new HashMap<>(Map.of("criteria", CRITERIA, "judgements",
			List.of(Map.of("articleId", 1L, "modelVersion", "jev-b"))));
		second.put("next", null);
		try (FakeServer server = pages(first, second)) {
			AdminApi api = new AdminApi(server.url(), "t");
			assertThat(api.judgementModels(Set.of(1L), DAY, DAY, ZONE)).containsExactlyInAnyOrder("jev-a", "jev-b");
			assertThat(server.requests()).hasSize(2);
			assertThat(server.requests().get(1).query()).containsEntry("afterJudgedAt", "2026-11-04T01:00:00Z")
				.containsEntry("afterId", "5");
			assertThat(server.requests().getFirst().authorization()).isEqualTo("Bearer t");
		}
	}

	@Test
	void judgementCursorMustAdvance() {
		// 서버가 커서를 무시해 같은 쪽을 되풀이하면 끝없이 읽지 않고 멈춘다
		Map<String, Object> page = Map.of("criteria", CRITERIA, "judgements", List.of(), "next",
			Map.of("judgedAt", "2026-11-04T01:00:00Z", "id", 5L));
		try (FakeServer server = pages(page, page, page)) {
			AdminApi api = new AdminApi(server.url(), "t");
			assertThatThrownBy(() -> api.judgementModels(Set.of(1L), DAY, DAY, ZONE)).isInstanceOf(ApiError.class)
				.hasMessageContaining("커서");
		}
	}

	@Test
	void failedReadsAreApiErrors() {
		// 응답을 기다리다 시간이 다 됨 · 본문이 중간에 끊김 · JSON 이 아닌 본문 — 모두 종료 3 의 ApiError 이고 연결 실패가 아니다
		Map<String, Function<FakeServer.Request, FakeServer.Response>> handlers = Map.of(
			"응답 대기 시간 초과", request -> {
				try {
					Thread.sleep(1500);
				}
				catch (InterruptedException error) {
					Thread.currentThread().interrupt();
				}
				return FakeServer.Response.json(Map.of());
			},
			"본문 끊김", request -> new FakeServer.Response(200, Map.of("Content-Type", "application/json"),
				"{".getBytes(StandardCharsets.UTF_8), 100),
			"JSON 아님", request -> FakeServer.Response.of(200, "text/html", "<html>".getBytes(StandardCharsets.UTF_8)));
		handlers.forEach((name, handler) -> {
			try (FakeServer server = new FakeServer(handler)) {
				AdminApi api = new AdminApi(server.url(), "t", Duration.ofMillis(500));
				assertThatThrownBy(() -> api.eventIds(DAY, DAY, ZONE)).as(name).isInstanceOf(ApiError.class)
					.message().doesNotContain("연결 실패");
			}
		});
	}

	@Test
	void connectionFailureIsNamed() {
		int port;
		try (FakeServer server = new FakeServer(request -> FakeServer.Response.json(Map.of()))) {
			port = Integer.parseInt(server.url().substring(server.url().lastIndexOf(':') + 1));
		}
		AdminApi api = new AdminApi("http://127.0.0.1:" + port, "t", Duration.ofMillis(500));
		assertThatThrownBy(() -> api.eventIds(DAY, DAY, ZONE)).isInstanceOf(ApiError.class)
			.hasMessageContaining("연결 실패");
	}

	@Test
	void redirectIsNotFollowedAndProblemDetailIsShown() {
		try (FakeServer server = new FakeServer(request -> new FakeServer.Response(302,
			Map.of("Location", "http://elsewhere.invalid/"), new byte[0], -1))) {
			AdminApi api = new AdminApi(server.url(), "t");
			assertThatThrownBy(() -> api.eventIds(DAY, DAY, ZONE)).isInstanceOf(ApiError.class)
				.hasMessageContaining("302").hasMessageContaining("리디렉션을 따르지 않는다");
			assertThat(server.requests()).hasSize(1);
		}
		try (FakeServer server = new FakeServer(request -> FakeServer.Response.of(400, "application/problem+json",
			"{\"detail\": \"기간은 31일까지다\"}".getBytes(StandardCharsets.UTF_8)))) {
			AdminApi api = new AdminApi(server.url(), "t");
			assertThatThrownBy(() -> api.eventIds(DAY, DAY, ZONE)).isInstanceOf(ApiError.class)
				.hasMessage("/api/admin/events — 400: 기간은 31일까지다");
		}
		try (FakeServer server = new FakeServer(request -> FakeServer.Response.of(401, "application/json",
			"{}".getBytes(StandardCharsets.UTF_8)))) {
			AdminApi api = new AdminApi(server.url(), "secret-token");
			assertThatThrownBy(() -> api.eventIds(DAY, DAY, ZONE)).isInstanceOf(ApiError.class)
				.hasMessage("/api/admin/events — 401: 운영자 토큰을 확인한다")
				.message().doesNotContain("secret-token");
		}
	}

	private static FakeServer pages(Object... pages) {
		Deque<Object> queue = new ArrayDeque<>(List.of(pages));
		return new FakeServer(request -> {
			Object page = queue.poll();
			if (page == null) {
				throw new AssertionError("응답 " + pages.length + "개를 넘겨 더 읽는다");
			}
			return FakeServer.Response.json(page);
		});
	}
}
