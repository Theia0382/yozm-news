package net.yozmnews.clusterquality.common;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * 시험용 HTTP 서버 — 요청마다 처리기가 낸 응답을 돌려주고, 받은 요청을 기록한다.
 */
public final class FakeServer implements AutoCloseable {

	/**
	 * 받은 요청.
	 *
	 * @param path 경로
	 * @param query 질의(받은 순서)
	 * @param authorization {@code Authorization} 머리 — 없으면 {@code null}
	 */
	public record Request(String path, Map<String, String> query, String authorization) {
	}

	/**
	 * 낼 응답.
	 *
	 * @param status 상태 코드
	 * @param headers 머리
	 * @param body 본문
	 * @param declaredLength 알릴 본문 길이 — 본문보다 길면 본문을 다 보내지 않고 끊는다. 음수면 본문 길이
	 */
	public record Response(int status, Map<String, String> headers, byte[] body, long declaredLength) {

		/**
		 * JSON 본문 200.
		 *
		 * @param json {@link Json#write} 로 쓸 값
		 * @return 응답
		 */
		public static Response json(Object json) {
			return of(200, "application/json", Json.write(json).getBytes(StandardCharsets.UTF_8));
		}

		/**
		 * 상태 · 형식 · 본문.
		 *
		 * @param status 상태 코드
		 * @param contentType 형식
		 * @param body 본문
		 * @return 응답
		 */
		public static Response of(int status, String contentType, byte[] body) {
			return new Response(status, Map.of("Content-Type", contentType), body, -1);
		}
	}

	private final HttpServer server;
	private final List<Request> requests = Collections.synchronizedList(new ArrayList<>());

	/**
	 * 루프백의 빈 포트에 띄운다.
	 *
	 * @param handler 요청 → 응답
	 */
	public FakeServer(Function<Request, Response> handler) {
		try {
			server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		}
		catch (IOException error) {
			throw new UncheckedIOException(error);
		}
		server.createContext("/", exchange -> handle(exchange, handler));
		server.start();
	}

	private void handle(HttpExchange exchange, Function<Request, Response> handler) throws IOException {
		Map<String, String> query = new LinkedHashMap<>();
		String raw = exchange.getRequestURI().getRawQuery();
		if (raw != null) {
			for (String pair : raw.split("&")) {
				int equals = pair.indexOf('=');
				query.put(URLDecoder.decode(pair.substring(0, equals), StandardCharsets.UTF_8),
					URLDecoder.decode(pair.substring(equals + 1), StandardCharsets.UTF_8));
			}
		}
		Request request = new Request(exchange.getRequestURI().getPath(), query,
			exchange.getRequestHeaders().getFirst("Authorization"));
		requests.add(request);
		Response response;
		try {
			response = handler.apply(request);
		}
		catch (RuntimeException error) {
			response = Response.of(500, "text/plain", error.toString().getBytes(StandardCharsets.UTF_8));
		}
		response.headers().forEach((name, value) -> exchange.getResponseHeaders().add(name, value));
		long length = response.declaredLength() >= 0 ? response.declaredLength() : response.body().length;
		exchange.sendResponseHeaders(response.status(), length == 0 ? -1 : length);
		try (OutputStream body = exchange.getResponseBody()) {
			body.write(response.body());
		}
		catch (IOException error) {
			// 알린 길이보다 짧게 보내 끊는 응답 — 닫을 때 나는 오류는 의도한 것이다
		}
		finally {
			exchange.close();
		}
	}

	/**
	 * 서버 주소.
	 *
	 * @return 예: {@code http://127.0.0.1:12345}
	 */
	public String url() {
		return "http://127.0.0.1:" + server.getAddress().getPort();
	}

	/**
	 * 받은 요청들.
	 *
	 * @return 받은 순서의 사본
	 */
	public List<Request> requests() {
		synchronized (requests) {
			return List.copyOf(requests);
		}
	}

	@Override
	public void close() {
		server.stop(0);
	}
}
