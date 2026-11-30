package net.yozmnews.clusterquality.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * JSON 읽기 · 쓰기, 응답 수의 기록 꼴, 시각 꼴, 표본 시간대.
 */
class JsonTest {

	@Test
	void parseKeepsTypesAndDigits() throws Exception {
		Object value = Json.parse("{\"b\": 1, \"a\": [0.80, 1e-7, 12345678901234567890, true, null, \"한글\"]}");
		Map<String, Object> object = Json.object(value);
		assertThat(object.keySet()).containsExactly("b", "a");
		assertThat(object.get("b")).isEqualTo(1L);
		List<Object> array = Json.array(object.get("a"));
		assertThat(array.get(0)).isEqualTo(new BigDecimal("0.80"));
		assertThat(array.get(1)).isEqualTo(new BigDecimal("1E-7"));
		assertThat(array.get(2)).isEqualTo(new BigInteger("12345678901234567890"));
		assertThat(array.subList(3, 6)).containsExactly(true, null, "한글");
	}

	@Test
	void parseRejectsBrokenText() {
		assertThatThrownBy(() -> Json.parse("{\"a\": ")).isInstanceOf(Json.MalformedException.class);
		assertThatThrownBy(() -> Json.parse("<html>")).isInstanceOf(Json.MalformedException.class);
	}

	@Test
	void writeIndentsAndKeepsNonAscii() {
		Map<String, Object> value = new LinkedHashMap<>();
		value.put("이름", "따옴표\" 역사선\\ 줄\n탭\t\u0001");
		value.put("수", List.of(1L, new BigDecimal("0.80"), 0.5, 2));
		value.put("빈", List.of());
		value.put("객체", Map.of());
		assertThat(Json.write(value)).isEqualTo("""
			{
			  "이름": "따옴표\\" 역사선\\\\ 줄\\n탭\\t\\u0001",
			  "수": [
			    1,
			    0.80,
			    0.5,
			    2
			  ],
			  "빈": [],
			  "객체": {}
			}
			""");
	}

	@Test
	void writeRowsPutsOneElementPerLine() throws Exception {
		Map<String, Object> value = new LinkedHashMap<>();
		value.put("articles", List.of(Map.of("articleId", 1L), Map.of("articleId", 2L)));
		value.put("empty", List.of());
		value.put("kind", "storyline");
		String text = Json.writeRows(value);
		assertThat(text).isEqualTo("""
			{
			  "articles": [
			    {"articleId": 1},
			    {"articleId": 2}
			  ],
			  "empty": [],
			  "kind": "storyline"
			}
			""");
		// 다시 읽으면 같은 값
		assertThat(Json.parse(text)).isEqualTo(Map.of("articles", List.of(Map.of("articleId", 1L),
			Map.of("articleId", 2L)), "empty", List.of(), "kind", "storyline"));
	}

	@Test
	void jsonNumbersKeepIntegersAndDecimals() {
		assertThat(JsonNumbers.of(259200L)).isEqualTo(259200L);
		assertThat(JsonNumbers.of(new BigDecimal("0.80"))).isEqualTo(0.8);
		// 소수점 없는 지수 꼴 정수는 정수, 소수점이 있으면 정수 값이어도 실수
		assertThat(JsonNumbers.of(new BigDecimal("1E+2"))).isEqualTo(100L);
		assertThat(JsonNumbers.of(new BigDecimal("1.0"))).isEqualTo(1.0);
		assertThat(JsonNumbers.optional(null)).isNull();
		assertThatThrownBy(() -> JsonNumbers.of("0.8")).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void instantsRequireAnOffset() {
		assertThat(Instants.parse(" 2026-11-04T10:00:00+09:00 ")).isEqualTo(Instant.parse("2026-11-04T01:00:00Z"));
		assertThat(Instants.format(Instant.parse("2026-11-04T01:00:00.120Z"))).isEqualTo("2026-11-04T01:00:00.120Z");
		assertThat(Instants.format(Instant.parse("2026-11-04T01:00:00Z"))).isEqualTo("2026-11-04T01:00:00Z");
		assertThatThrownBy(() -> Instants.parse("2026-11-04T01:00:00")).isInstanceOf(DateTimeParseException.class);
		assertThatThrownBy(() -> Instants.parse("2026-11-04 01:00:00Z")).isInstanceOf(DateTimeParseException.class);
	}

	@Test
	void sampleZoneMustBeAnIanaId() {
		assertThat(Sample.knownZone("Asia/Seoul")).isTrue();
		assertThat(Sample.knownZone("UTC")).isTrue();
		// JDK ZoneId.of 는 받지만 Python ZoneInfo 는 거부하는 꼴
		assertThat(Sample.knownZone("+09:00")).isFalse();
		assertThat(Sample.knownZone("UTC+9")).isFalse();
		assertThat(Sample.knownZone("Asia/Nowhere")).isFalse();
	}
}
