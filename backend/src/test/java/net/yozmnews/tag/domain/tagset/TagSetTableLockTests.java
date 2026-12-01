package net.yozmnews.tag.domain.tagset;

import static org.assertj.core.api.Assertions.assertThat;

import net.yozmnews.RowLockProbe;
import net.yozmnews.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 태그 체계 표 잠금의 두 모드 — 활성 전환의 잠금({@link TagSetActivation#lockForChange()})은 자기 자신 · 다른 모드와 충돌하고 일반 읽기는
 * 막지 않으며, 변경 · 결과 쓰기의 잠금({@link TagSetActivation#lockAgainstChange()})은 서로는 막지 않고 활성 전환과만 충돌한다. 다른
 * 연결의 {@code LOCK TABLE … NOWAIT} 로 가른다({@link RowLockProbe}).
 * <p>
 * 지키는 규칙: tag-R41 · tag-R65 · tag-R96 · tag-R116 · tag-R159
 */
@DataJdbcTest(includeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = TagSetActivation.class))
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class TagSetTableLockTests {

	private static final String ACTIVATION = "lock table tag_sets in share row exclusive mode nowait";

	private static final String CHANGE = "lock table tag_sets in share mode nowait";

	private static final String READ = "lock table tag_sets in access share mode nowait";

	@Autowired
	TagSetActivation activation;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	PlatformTransactionManager transactionManager;

	private RowLockProbe probe;

	@BeforeEach
	void probe() {
		this.probe = new RowLockProbe(this.transactionManager, this.jdbc);
	}

	@Test
	void nothingIsBlockedWithoutAHolder() {
		assertThat(this.probe.tableBlocked(ACTIVATION)).isFalse();
		assertThat(this.probe.tableBlocked(CHANGE)).isFalse();
		assertThat(this.probe.tableBlocked(READ)).isFalse();
	}

	@Test
	void anActivationQueuesWithActivationsAndChangesButNotWithReads() {
		boolean[] whileHeld = this.probe.whileHolding(this.activation::lockForChange,
				() -> new boolean[] { this.probe.tableBlocked(ACTIVATION), this.probe.tableBlocked(CHANGE),
						this.probe.tableBlocked(READ) });

		assertThat(whileHeld).containsExactly(true, true, false);
		assertThat(this.probe.tableBlocked(ACTIVATION)).isFalse();
	}

	@Test
	void aChangeQueuesOnlyWithActivations() {
		boolean[] whileHeld = this.probe.whileHolding(this.activation::lockAgainstChange,
				() -> new boolean[] { this.probe.tableBlocked(ACTIVATION), this.probe.tableBlocked(CHANGE) });

		assertThat(whileHeld).containsExactly(true, false);
		assertThat(this.probe.tableBlocked(ACTIVATION)).isFalse();
	}

}
