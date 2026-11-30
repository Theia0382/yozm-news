package net.yozmnews.clusterquality.common;

import java.io.Serial;

/**
 * 운영자 API 를 읽지 못했다. 경로 · 상태 코드와 (4xx 문제 응답이면) 그 설명만 싣는다 — 토큰과 응답 본문은 싣지 않는다.
 * 종료 코드 3.
 */
public final class ApiError extends Exception {

	@Serial
	private static final long serialVersionUID = 1L;

	private final String path;
	private final Integer status;

	/**
	 * 읽기 실패를 만든다.
	 *
	 * @param path 요청 경로나 응답 스키마 이름
	 * @param status HTTP 상태 코드 — 응답을 받지 못했거나 응답 꼴이 틀렸으면 {@code null}
	 * @param detail 사람이 읽는 설명
	 */
	public ApiError(String path, Integer status, String detail) {
		super(status == null ? path + " — " + detail : path + " — " + status + ": " + detail);
		this.path = path;
		this.status = status;
	}

	/**
	 * 요청 경로나 응답 스키마 이름.
	 *
	 * @return 만들 때 받은 값
	 */
	public String path() {
		return path;
	}

	/**
	 * HTTP 상태 코드.
	 *
	 * @return 응답을 받지 못했으면 {@code null}
	 */
	public Integer status() {
		return status;
	}
}
