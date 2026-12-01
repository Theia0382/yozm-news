package net.yozmnews.report.domain.report;

import java.util.Optional;

import org.springframework.data.relational.core.sql.LockMode;
import org.springframework.data.relational.repository.Lock;
import org.springframework.data.repository.CrudRepository;

/**
 * 리포트 상태 저장소 · docs/specs/report.md §4 · report-R1 · report-R13. 시작의 기록은 {@link ReportStartRecords} 가 쓴다
 */
public interface ReportRepository extends CrudRepository<Report, Long> {

	/** 리포트 행을 잠그고 읽는다 — 생성의 시작 · 끝이 쓰기 전에 부른다. 트랜잭션 안에서 부른다 */
	@Lock(LockMode.PESSIMISTIC_WRITE)
	Optional<Report> findLockedById(long id);

}
