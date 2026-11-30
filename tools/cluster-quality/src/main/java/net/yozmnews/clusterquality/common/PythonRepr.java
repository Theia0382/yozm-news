package net.yozmnews.clusterquality.common;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 오류 문구에 읽은 값을 보이는 꼴 — 문자열은 작은따옴표로 감싸고, 배열은 원소를 그렇게 보인다. 파일에 적힌 값이 문자열인지
 * 다른 꼴인지를 문구에서 가릴 수 있게 한다.
 */
public final class PythonRepr {

	private PythonRepr() {
	}

	/**
	 * 값의 보이는 꼴.
	 *
	 * @param value 읽은 값
	 * @return 예: {@code 'z'} · {@code ['s1']} · {@code None} · {@code 7}
	 */
	public static String of(Object value) {
		return switch (value) {
			case null -> "None";
			case String text -> "'" + text + "'";
			case Boolean bool -> bool ? "True" : "False";
			case List<?> list -> list.stream().map(PythonRepr::of).collect(Collectors.joining(", ", "[", "]"));
			default -> String.valueOf(value);
		};
	}

	/**
	 * 값을 글로 — 문자열은 그대로, 그 밖은 {@link #of}.
	 *
	 * @param value 읽은 값
	 * @return 예: {@code z} · {@code ['s1']}
	 */
	public static String text(Object value) {
		return value instanceof String text ? text : of(value);
	}
}
