package net.yozmnews.clusterquality.common;

import java.io.Serial;
import java.util.ArrayList;
import java.util.List;

/**
 * 라벨 파일이나 표본 파일이 형식 · 규칙에 어긋난다. 어긋난 위치(파일 · 기사 ID 등)를 모두 담는다.
 *
 * <p>도구는 이 오류를 만나면 "멈춤 — " 뒤에 문제 목록을 보이고 종료 코드 2 로 끝난다.
 */
public final class LabelError extends Exception {

	@Serial
	private static final long serialVersionUID = 1L;

	/** 메시지에 보이는 문제 수 상한 — 나머지는 수만 적는다. */
	private static final int MAX_SHOWN = 20;

	private final List<String> problems;

	/**
	 * 문제 목록으로 만든다.
	 *
	 * @param problems 사람이 읽는 문제 문장들(하나 이상)
	 */
	public LabelError(List<String> problems) {
		super(format(problems));
		this.problems = List.copyOf(problems);
	}

	/**
	 * 문제 하나로 만든다.
	 *
	 * @param problem 사람이 읽는 문제 문장
	 */
	public LabelError(String problem) {
		this(List.of(problem));
	}

	/**
	 * 담은 문제 목록.
	 *
	 * @return 넘겨받은 순서 그대로
	 */
	public List<String> problems() {
		return problems;
	}

	/**
	 * 문제 목록을 사람이 읽는 글로 — 앞의 20건과 나머지 수.
	 *
	 * @param problems 문제 문장들
	 * @return 줄마다 문제 하나인 글
	 */
	public static String format(List<String> problems) {
		List<String> shown = new ArrayList<>(problems.subList(0, Math.min(MAX_SHOWN, problems.size())));
		int rest = problems.size() - shown.size();
		if (rest > 0) {
			shown.add("… 그 밖 " + rest + "건");
		}
		return String.join("\n", shown);
	}
}
