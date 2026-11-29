package net.yozmnews.clusterquality.common;

import java.util.Comparator;

/**
 * 문자열 순서 — 코드 포인트 순(Python 의 문자열 비교와 같다). {@link String#compareTo} 는 UTF-16 단위 순이라 보조 평면 문자가
 * 섞이면 순서가 다르다. 라벨 표지의 정렬과 "같으면 표지 순으로 앞의 것"이 이 순서를 쓴다.
 */
public final class CodePoints {

	/** 코드 포인트 순 비교. */
	public static final Comparator<String> ORDER = CodePoints::compare;

	private CodePoints() {
	}

	/**
	 * 두 문자열을 코드 포인트 순으로 견준다.
	 *
	 * @param left 왼쪽
	 * @param right 오른쪽
	 * @return 음수 · 0 · 양수
	 */
	public static int compare(String left, String right) {
		int i = 0;
		int j = 0;
		while (i < left.length() && j < right.length()) {
			int a = left.codePointAt(i);
			int b = right.codePointAt(j);
			if (a != b) {
				return Integer.compare(a, b);
			}
			i += Character.charCount(a);
			j += Character.charCount(b);
		}
		return Integer.compare(left.length() - i, right.length() - j);
	}
}
