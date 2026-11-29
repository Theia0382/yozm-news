package net.yozmnews.clusterquality.common;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * 시각의 글 꼴 — 파일 · 기록에는 UTC ISO-8601(Z), 읽기는 시간대가 있는 ISO-8601 확장 꼴만 받는다.
 */
public final class Instants {

	private Instants() {
	}

	/**
	 * UTC ISO-8601(Z). 소수 초가 있으면 남긴다 — 시트의 발행 시각은 운영자 API 의 값과 같아야 측정이 대조할 수 있다.
	 *
	 * @param instant 시각
	 * @return 예: {@code 2026-11-04T01:00:00Z}
	 */
	public static String format(Instant instant) {
		return DateTimeFormatter.ISO_INSTANT.format(instant);
	}

	/**
	 * 시간대가 있는 ISO-8601 확장 꼴 시각(앞뒤 공백은 무시한다).
	 *
	 * @param text 예: {@code 2026-11-04T01:00:00Z} · {@code 2026-11-04T10:00:00+09:00}
	 * @return 시각
	 * @throws DateTimeParseException 꼴이 틀렸거나 시간대가 없다
	 */
	public static Instant parse(String text) {
		return OffsetDateTime.parse(text.strip(), DateTimeFormatter.ISO_OFFSET_DATE_TIME).toInstant();
	}
}
