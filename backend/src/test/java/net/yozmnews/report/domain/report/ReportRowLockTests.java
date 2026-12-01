package net.yozmnews.report.domain.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import net.yozmnews.RowLockProbe;
import net.yozmnews.TestcontainersConfiguration;
import net.yozmnews.platform.UserId;
import net.yozmnews.report.ReportFixtures;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 리포트 행의 잠금 — 잠그고 읽는 저장소 메서드가 배타 잠금({@code FOR UPDATE})을 잡는지 본다. 그 잠금만 다른 연결의
 * {@code FOR KEY SHARE} 와 충돌한다({@link RowLockProbe}). 행은 커밋되고 시험 뒤에 지운다.
 * <p>
 * 지키는 규칙: report-R80 · report-R85 · report-R158 · report-R160 · report-R163 · report-R167
 */
@DataJdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ReportRowLockTests {

	private static final UserId USER = new UserId(990_296);

	private static final String KEY_SHARE = "select id from reports where id = :id for key share nowait";

	@Autowired
	ReportRepository reports;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	PlatformTransactionManager transactionManager;

	private RowLockProbe probe;

	private long id;

	@BeforeEach
	void insertReport() {
		deleteReport();
		this.probe = new RowLockProbe(this.transactionManager, this.jdbc);
		this.id = this.reports
			.save(Report.schedule(USER, ReportFixtures.PERIOD, UUID.fromString("0a1b2c3d-0000-4000-8000-000000000296"),
					Instant.parse("2026-12-01T00:00:00Z")))
			.id()
			.value();
	}

	@AfterEach
	void deleteReport() {
		this.jdbc.sql("delete from reports where user_id = :user").param("user", USER.value()).update();
	}

	@Test
	void lockingAReportHoldsItExclusively() {
		Map<String, Long> row = Map.of("id", this.id);

		boolean whileHeld = this.probe.whileHolding(() -> this.reports.findLockedById(this.id).orElseThrow(),
				() -> this.probe.blocked(KEY_SHARE, row));

		assertThat(whileHeld).isTrue();
		assertThat(this.probe.blocked(KEY_SHARE, row)).isFalse();
	}

}
