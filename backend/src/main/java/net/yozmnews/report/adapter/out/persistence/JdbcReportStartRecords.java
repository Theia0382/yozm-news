package net.yozmnews.report.adapter.out.persistence;

import java.sql.Types;
import java.util.Objects;
import java.util.Optional;

import net.yozmnews.report.ReportId;
import net.yozmnews.report.domain.report.ReportStartRecords;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * {@link ReportStartRecords} 의 PostgreSQL 구현 — {@code reports} 의 시작 기록 칸. docs/specs/report.md §4
 */
@Repository
class JdbcReportStartRecords implements ReportStartRecords {

	private final JdbcClient jdbc;

	JdbcReportStartRecords(JdbcClient jdbc) {
		this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
	}

	@Override
	public void writeStart(ReportId report, String snapshot, @Nullable ReportId previous, String zone) {
		this.jdbc.sql("""
				update reports set stats_snapshot = cast(:snapshot as jsonb), previous_report_id = :previous, zone = :zone
				where id = :id""")
			.param("id", report.value())
			.param("snapshot", snapshot)
			.param("previous", (previous == null) ? null : previous.value(), Types.BIGINT)
			.param("zone", zone)
			.update();
	}

	@Override
	public Optional<String> zoneOf(ReportId report) {
		return this.jdbc.sql("select zone from reports where id = :id")
			.param("id", report.value())
			.query(String.class)
			.optional();
	}

	@Override
	public void writeZone(ReportId report, String zone) {
		this.jdbc.sql("update reports set zone = :zone where id = :id")
			.param("id", report.value())
			.param("zone", zone)
			.update();
	}

	@Override
	public void clearStart(ReportId report) {
		this.jdbc.sql("update reports set stats_snapshot = null, previous_report_id = null, zone = null where id = :id")
			.param("id", report.value())
			.update();
	}

}
