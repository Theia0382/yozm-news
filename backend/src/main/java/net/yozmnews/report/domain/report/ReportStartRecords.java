package net.yozmnews.report.domain.report;

import java.util.Optional;

import net.yozmnews.report.ReportId;
import org.jspecify.annotations.Nullable;

/**
 * 리포트 행의 시작의 기록 — 통계 스냅숏 · 생성 때 이은 직전 리포트 · 기간 날짜를 적는 사용자 시간대. aggregate 의 속성이 아니고 버전을 올리지
 * 않는다. 모두 부르는 쪽 트랜잭션에서 쓴다. 구현은 {@code adapter/out/persistence} 의 {@code JdbcReportStartRecords}.
 * docs/specs/report.md §4 · report-R37 · report-R38 · report-R39
 */
public interface ReportStartRecords {

	/**
	 * 시작의 기록을 쓴다 — 시작 저장 직전에, 같은 트랜잭션에서 부른다(시작한 행은 셋 가운데 스냅숏 · 시간대가 언제나 있다 — 테이블 제약).
	 * 스냅숏은 jsonb 칸이라 SQL 캐스트로 쓴다
	 * @param snapshot JSON 객체 하나인 문자열
	 * @param previous 직전 리포트 — 없으면 null
	 * @param zone IANA 시간대 ID
	 */
	void writeStart(ReportId report, String snapshot, @Nullable ReportId previous, String zone);

	/** 기간 날짜를 적는 사용자 시간대 — 시작했거나 끝난 행만 있다(테이블 제약). 트랜잭션 안에서 부르면 같은 트랜잭션에서 쓴 값을 읽는다 */
	Optional<String> zoneOf(ReportId report);

	/**
	 * 기간 날짜를 적는 사용자 시간대를 쓴다 — 시작하지 않고 끝낼 때, 끝내는 저장 직전에 같은 트랜잭션에서 부른다(끝난 행은 시간대가 언제나 있다 —
	 * 테이블 제약)
	 * @param zone IANA 시간대 ID
	 */
	void writeZone(ReportId report, String zone);

	/**
	 * 시작의 기록(통계 스냅숏 · 직전 리포트 · 시간대)을 비운다 — 다시 만들기로 생성을 기다림이 된 행을, 그 저장 직후에 같은 트랜잭션에서
	 * 부른다(시작한 행만 스냅숏이 있어야 한다 — 테이블 제약)
	 */
	void clearStart(ReportId report);

}
