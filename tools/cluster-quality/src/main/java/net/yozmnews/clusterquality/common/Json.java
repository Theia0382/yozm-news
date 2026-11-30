package net.yozmnews.clusterquality.common;

import java.io.IOException;
import java.io.Serial;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * JSON 읽기 · 쓰기 — 표본 디렉터리의 파일과 운영자 API 응답이 함께 쓰는 정본.
 *
 * <p>읽기는 Jackson 으로 구문을 해석해 평범한 Java 값으로 바꾼다 — 객체는 넣은 순서의 {@link Map}, 배열은 {@link List},
 * 정수는 {@link Long}(넘치면 {@link BigInteger}), 실수는 자릿수 그대로의 {@link BigDecimal}, 문자열 · 참거짓 · {@code null}
 * 은 그대로다. 쓰기는 이 도구가 직접 한다 — 들여쓰기 2 칸에 비 ASCII 문자는 그대로 쓰고, 사람이 고치는 파일은 배열 원소를
 * 한 줄에 하나씩 쓴다({@link #writeRows}).
 */
public final class Json {

	private static final JsonMapper MAPPER = JsonMapper.builder()
		.enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
		.build();

	private Json() {
	}

	/** JSON 이 아니다 — 메시지에 Jackson 이 찾은 위치를 싣는다. */
	public static final class MalformedException extends Exception {

		@Serial
		private static final long serialVersionUID = 1L;

		MalformedException(String message) {
			super(message);
		}
	}

	/**
	 * JSON 글을 평범한 Java 값으로 읽는다.
	 *
	 * @param text JSON 글
	 * @return 객체 · 배열 · 수 · 문자열 · 참거짓 · {@code null}
	 * @throws MalformedException 구문이 틀렸거나 값 뒤에 다른 글이 있다
	 */
	public static Object parse(String text) throws MalformedException {
		try {
			return value(MAPPER.readTree(text));
		}
		catch (JacksonException error) {
			throw new MalformedException(error.getOriginalMessage());
		}
	}

	/**
	 * UTF-8 파일을 읽어 {@link #parse}.
	 *
	 * @param path 파일
	 * @return 읽은 값
	 * @throws IOException 파일을 읽지 못했다
	 * @throws MalformedException 구문이 틀렸다
	 */
	public static Object read(Path path) throws IOException, MalformedException {
		return parse(Files.readString(path, StandardCharsets.UTF_8));
	}

	private static Object value(JsonNode node) {
		if (node == null || node.isNull() || node.isMissingNode()) {
			return null;
		}
		if (node.isObject()) {
			Map<String, Object> map = new LinkedHashMap<>();
			for (Map.Entry<String, JsonNode> entry : node.properties()) {
				map.put(entry.getKey(), value(entry.getValue()));
			}
			return Collections.unmodifiableMap(map);
		}
		if (node.isArray()) {
			List<Object> list = new ArrayList<>(node.size());
			for (int index = 0; index < node.size(); index++) {
				list.add(value(node.get(index)));
			}
			return Collections.unmodifiableList(list);
		}
		if (node.isIntegralNumber()) {
			BigInteger number = node.bigIntegerValue();
			return number.bitLength() < Long.SIZE ? (Object) number.longValue() : number;
		}
		if (node.isNumber()) {
			return node.decimalValue();
		}
		if (node.isBoolean()) {
			return node.booleanValue();
		}
		return node.stringValue();
	}

	/**
	 * 값을 들여쓴 JSON 으로 — 끝에 줄바꿈을 붙인다.
	 *
	 * @param value {@link #parse} 가 내는 꼴의 값({@link Integer} · {@link Double} 도 받는다)
	 * @return JSON 글
	 */
	public static String write(Object value) {
		StringBuilder out = new StringBuilder();
		indented(out, value, 0);
		return out.append('\n').toString();
	}

	/**
	 * 객체를 들여쓴 JSON 으로 쓰되, 바로 아래 배열의 원소는 한 줄에 하나씩 한 줄 꼴로 쓴다 — 사람이 줄 단위로 읽고 고치는
	 * 파일(라벨 · 시트)의 꼴. 끝에 줄바꿈을 붙인다.
	 *
	 * @param object 맨 위 객체
	 * @return JSON 글
	 */
	public static String writeRows(Map<String, ?> object) {
		StringBuilder out = new StringBuilder();
		if (object.isEmpty()) {
			return "{}\n";
		}
		out.append("{\n");
		int index = 0;
		for (Map.Entry<String, ?> entry : object.entrySet()) {
			out.append("  ");
			string(out, entry.getKey());
			out.append(": ");
			if (entry.getValue() instanceof List<?> list && !list.isEmpty()) {
				out.append("[\n");
				for (int item = 0; item < list.size(); item++) {
					out.append("    ");
					compact(out, list.get(item));
					out.append(item + 1 < list.size() ? ",\n" : "\n");
				}
				out.append("  ]");
			}
			else {
				indented(out, entry.getValue(), 1);
			}
			out.append(++index < object.size() ? ",\n" : "\n");
		}
		return out.append("}\n").toString();
	}

	private static void indented(StringBuilder out, Object value, int depth) {
		if (value instanceof Map<?, ?> map) {
			if (map.isEmpty()) {
				out.append("{}");
				return;
			}
			out.append("{\n");
			int index = 0;
			for (Map.Entry<?, ?> entry : map.entrySet()) {
				pad(out, depth + 1);
				string(out, (String) entry.getKey());
				out.append(": ");
				indented(out, entry.getValue(), depth + 1);
				out.append(++index < map.size() ? ",\n" : "\n");
			}
			pad(out, depth);
			out.append('}');
		}
		else if (value instanceof List<?> list) {
			if (list.isEmpty()) {
				out.append("[]");
				return;
			}
			out.append("[\n");
			for (int index = 0; index < list.size(); index++) {
				pad(out, depth + 1);
				indented(out, list.get(index), depth + 1);
				out.append(index + 1 < list.size() ? ",\n" : "\n");
			}
			pad(out, depth);
			out.append(']');
		}
		else {
			scalar(out, value);
		}
	}

	private static void compact(StringBuilder out, Object value) {
		if (value instanceof Map<?, ?> map) {
			out.append('{');
			int index = 0;
			for (Map.Entry<?, ?> entry : map.entrySet()) {
				string(out, (String) entry.getKey());
				out.append(": ");
				compact(out, entry.getValue());
				if (++index < map.size()) {
					out.append(", ");
				}
			}
			out.append('}');
		}
		else if (value instanceof List<?> list) {
			out.append('[');
			for (int index = 0; index < list.size(); index++) {
				compact(out, list.get(index));
				if (index + 1 < list.size()) {
					out.append(", ");
				}
			}
			out.append(']');
		}
		else {
			scalar(out, value);
		}
	}

	private static void scalar(StringBuilder out, Object value) {
		switch (value) {
			case null -> out.append("null");
			case String text -> string(out, text);
			case Boolean bool -> out.append(bool);
			case Long number -> out.append(number);
			case Integer number -> out.append(number);
			case BigInteger number -> out.append(number);
			case BigDecimal number -> out.append(number);
			case Double number -> {
				if (!Double.isFinite(number)) {
					throw new IllegalArgumentException("JSON 에 쓸 수 없는 실수: " + number);
				}
				out.append(number);
			}
			default -> throw new IllegalArgumentException("JSON 에 쓸 수 없는 값: " + value.getClass().getName());
		}
	}

	private static void string(StringBuilder out, String text) {
		out.append('"');
		for (int index = 0; index < text.length(); index++) {
			char c = text.charAt(index);
			switch (c) {
				case '"' -> out.append("\\\"");
				case '\\' -> out.append("\\\\");
				case '\n' -> out.append("\\n");
				case '\r' -> out.append("\\r");
				case '\t' -> out.append("\\t");
				case '\b' -> out.append("\\b");
				case '\f' -> out.append("\\f");
				default -> {
					if (c < 0x20) {
						out.append(String.format("\\u%04x", (int) c));
					}
					else {
						out.append(c);
					}
				}
			}
		}
		out.append('"');
	}

	private static void pad(StringBuilder out, int depth) {
		out.append("  ".repeat(depth));
	}

	/**
	 * 객체이면 그 객체, 아니면 {@code null}.
	 *
	 * @param value 읽은 값
	 * @return 객체 또는 {@code null}
	 */
	@SuppressWarnings("unchecked")
	public static Map<String, Object> object(Object value) {
		return value instanceof Map<?, ?> map ? (Map<String, Object>) map : null;
	}

	/**
	 * 배열이면 그 배열, 아니면 {@code null}.
	 *
	 * @param value 읽은 값
	 * @return 배열 또는 {@code null}
	 */
	@SuppressWarnings("unchecked")
	public static List<Object> array(Object value) {
		return value instanceof List<?> list ? (List<Object>) list : null;
	}

	/**
	 * {@code long} 에 드는 JSON 정수이면 그 값, 아니면 {@code null} — 실수 · 문자열 · 참거짓은 정수가 아니다.
	 *
	 * @param value 읽은 값
	 * @return 정수 또는 {@code null}
	 */
	public static Long integer(Object value) {
		return value instanceof Long number ? number : null;
	}

	/**
	 * 문자열 배열이면 원소의 앞뒤 공백을 빼고 빈 것을 버린 목록, 아니면 {@code null} — 출처 목록을 읽는 꼴.
	 *
	 * @param value 읽은 값
	 * @return 문자열 목록 또는 {@code null}
	 */
	public static List<String> strings(Object value) {
		List<Object> items = array(value);
		if (items == null) {
			return null;
		}
		List<String> strings = new ArrayList<>();
		for (Object item : items) {
			if (!(item instanceof String text)) {
				return null;
			}
			if (!text.strip().isEmpty()) {
				strings.add(text.strip());
			}
		}
		return List.copyOf(strings);
	}
}
