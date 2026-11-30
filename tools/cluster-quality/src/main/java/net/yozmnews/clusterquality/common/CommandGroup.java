package net.yozmnews.clusterquality.common;

import java.io.PrintStream;
import java.time.Clock;
import java.util.List;
import java.util.Map;

/**
 * 첫 낱말 하나(사건 묶기 {@code event} · 스토리라인 {@code storyline})가 고르는 명령 묶음.
 */
public interface CommandGroup {

	/**
	 * 명령을 돌리는 환경.
	 *
	 * @param environment 환경 변수(운영자 토큰을 읽는다)
	 * @param out 표준 출력
	 * @param err 표준 오류
	 * @param clock 측정 · 내보내기 시각
	 */
	record Context(Map<String, String> environment, PrintStream out, PrintStream err, Clock clock) {
	}

	/**
	 * 첫 낱말.
	 *
	 * @return 예: {@code event}
	 */
	String name();

	/**
	 * 묶음의 한 줄 설명.
	 *
	 * @return 도움말
	 */
	String description();

	/**
	 * 묶음의 명령 선언.
	 *
	 * @return 명령들
	 */
	List<Arguments.Command> commands();

	/**
	 * 명령 하나를 돌린다.
	 *
	 * @param command 명령 이름
	 * @param args 읽은 인자
	 * @param context 환경
	 * @throws LabelError 라벨 · 표본 파일이 어긋났다
	 * @throws MeasureError 라벨과 시스템 결과가 어긋났다
	 * @throws ApiError 운영자 API 를 읽지 못했다
	 */
	void run(String command, Arguments.Parsed args, Context context) throws LabelError, MeasureError, ApiError;

	/**
	 * 인자의 주소와 환경 변수의 운영자 토큰으로 운영자 API 를 연다.
	 *
	 * @param args 읽은 인자({@link Arguments#BASE_URL})
	 * @param environment 환경 변수
	 * @return 운영자 API
	 * @throws LabelError 환경 변수에 토큰이 없다
	 */
	static AdminApi connect(Arguments.Parsed args, Map<String, String> environment) throws LabelError {
		String token = environment.getOrDefault(AdminApi.TOKEN_ENV, "");
		if (token.isEmpty()) {
			throw new LabelError("환경 변수 " + AdminApi.TOKEN_ENV + " 에 운영자 토큰이 없다");
		}
		String base = args.get(Arguments.BASE_URL);
		return new AdminApi(base == null ? Arguments.DEFAULT_BASE_URL : base, token);
	}
}
