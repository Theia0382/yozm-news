package net.yozmnews.clusterquality.common;

/**
 * 도구의 종료 코드 — 운영 안내의 "멈출 때" 표와 같다.
 */
public enum ExitCode {

	/** 끝까지 마쳤다. */
	OK(0),
	/** 인자가 틀렸거나, 라벨 · 표본 파일이 어긋났거나, 라벨과 시스템 결과가 어긋났다. */
	MISMATCH(2),
	/** 운영자 API 를 읽지 못했다. */
	API(3);

	private final int code;

	ExitCode(int code) {
		this.code = code;
	}

	/**
	 * 프로세스 종료 코드.
	 *
	 * @return 0 · 2 · 3
	 */
	public int code() {
		return code;
	}
}
