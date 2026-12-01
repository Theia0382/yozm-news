package net.yozmnews;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link RowLockProbe} 의 오라클 — 실제 PostgreSQL 에서 행 잠금 모드마다 가르는 문장이 막히는지 · 막히지 않는지 본다. 잠금 시험이 이 도우미로
 * 모드를 가르는 근거다. 행은 커밋되고 시험 뒤에 지운다.
 */
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class RowLockProbeTests {

	private static final String EMAIL = "row-lock-probe@example.test";

	@Autowired
	JdbcClient jdbc;

	@Autowired
	PlatformTransactionManager transactionManager;

	private RowLockProbe probe;

	private Map<String, Long> row;

	@BeforeEach
	void insertRow() {
		deleteRow();
		this.probe = new RowLockProbe(this.transactionManager, this.jdbc);
		long id = this.jdbc.sql("""
				insert into users (email, display_name, role, status, created_at, version)
				values (:email, 'probe', 'USER', 'ACTIVE', now(), 0) returning id""")
			.param("email", EMAIL)
			.query(Long.class)
			.single();
		this.row = Map.of("id", id);
	}

	@AfterEach
	void deleteRow() {
		this.jdbc.sql("delete from users where email = :email").param("email", EMAIL).update();
	}

	@Test
	void nothingIsBlockedWithoutAHolder() {
		assertThat(this.probe.blocked(select("for update nowait"), this.row)).isFalse();
		assertThat(this.probe.blocked(select("for no key update nowait"), this.row)).isFalse();
		assertThat(this.probe.blocked(select("for share nowait"), this.row)).isFalse();
		assertThat(this.probe.blocked(select("for key share nowait"), this.row)).isFalse();
	}

	@Test
	void forUpdateBlocksKeyShare() {
		assertThat(this.probe.whileHolding(() -> hold("for update"),
				() -> this.probe.blocked(select("for key share nowait"), this.row)))
			.isTrue();
	}

	@Test
	void forNoKeyUpdateDoesNotBlockKeyShareButBlocksShare() {
		assertThat(this.probe.whileHolding(() -> hold("for no key update"),
				() -> new boolean[] { this.probe.blocked(select("for key share nowait"), this.row),
						this.probe.blocked(select("for share nowait"), this.row) }))
			.containsExactly(false, true);
	}

	@Test
	void forKeyShareBlocksUpdateButNotNoKeyUpdate() {
		assertThat(this.probe.whileHolding(() -> hold("for key share"),
				() -> new boolean[] { this.probe.blocked(select("for update nowait"), this.row),
						this.probe.blocked(select("for no key update nowait"), this.row) }))
			.containsExactly(true, false);
	}

	@Test
	void forShareBlocksNoKeyUpdate() {
		assertThat(this.probe.whileHolding(() -> hold("for share"),
				() -> this.probe.blocked(select("for no key update nowait"), this.row)))
			.isTrue();
	}

	@Test
	void aFailureOtherThanTheLockIsThrown() {
		assertThatExceptionOfType(DataAccessException.class)
			.isThrownBy(() -> this.probe.blocked("select id from row_lock_probe_missing where id = :id for update nowait",
					this.row));
	}

	private void hold(String lockClause) {
		this.jdbc.sql(select(lockClause)).params(this.row).query().listOfRows();
	}

	private static String select(String lockClause) {
		return "select id from users where id = :id " + lockClause;
	}

}
