package net.yozmnews.clusterquality.common;

import java.io.Serial;

/**
 * 라벨과 시스템 결과가 어긋난다 — 한 기사가 두 사건에 나오거나 발행 시각이 다르다. 종료 코드 2.
 */
public final class MeasureError extends Exception {

	@Serial
	private static final long serialVersionUID = 1L;

	/**
	 * 어긋남을 설명하는 문장으로 만든다.
	 *
	 * @param message 사람이 읽는 설명
	 */
	public MeasureError(String message) {
		super(message);
	}
}
