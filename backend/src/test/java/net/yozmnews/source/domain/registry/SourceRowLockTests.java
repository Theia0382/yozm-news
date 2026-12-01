package net.yozmnews.source.domain.registry;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;

import net.yozmnews.RowLockProbe;
import net.yozmnews.TestcontainersConfiguration;
import net.yozmnews.source.SourceId;
import net.yozmnews.source.domain.profile.PresetKey;
import org.junit.jupiter.api.AfterEach;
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
 * 소스 행의 잠금 두 모드 — 삭제의 배타 잠금({@code FOR UPDATE})과 그 밖의 쓰기의 공유 잠금({@code FOR KEY SHARE})을 가른다. 배타 잠금만
 * 다른 연결의 {@code FOR KEY SHARE} 와 충돌하고, 공유 잠금은 {@code FOR UPDATE} 와는 충돌하지만 키를 바꾸지 않는 갱신
 * ({@code FOR NO KEY UPDATE})과는 충돌하지 않는다({@link RowLockProbe}). 행은 커밋되고 시험 뒤에 지운다.
 * <p>
 * 지키는 규칙: source-R154
 */
@DataJdbcTest(includeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = SourceSharedLock.class))
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class SourceRowLockTests {

	private static final PresetKey PRESET = new PresetKey("row-lock-296");

	private static final String SELECT = "select id from sources where id = :id ";

	@Autowired
	SourceRepository sources;

	@Autowired
	SourceSharedLock sharedLock;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	PlatformTransactionManager transactionManager;

	private RowLockProbe probe;

	private long id;

	@BeforeEach
	void insertSource() {
		deleteSource();
		this.probe = new RowLockProbe(this.transactionManager, this.jdbc);
		this.id = this.sources.save(Source.ofPreset(PRESET, Instant.parse("2026-12-01T00:00:00Z"))).id().value();
	}

	@AfterEach
	void deleteSource() {
		this.jdbc.sql("delete from sources where preset_key = :preset").param("preset", PRESET.value()).update();
	}

	@Test
	void lockingASourceForRemovalHoldsItExclusively() {
		Map<String, Long> row = Map.of("id", this.id);

		boolean whileHeld = this.probe.whileHolding(() -> this.sources.findLockedById(this.id).orElseThrow(),
				() -> this.probe.blocked(SELECT + "for key share nowait", row));

		assertThat(whileHeld).isTrue();
		assertThat(this.probe.blocked(SELECT + "for key share nowait", row)).isFalse();
	}

	@Test
	void theSharedLockQueuesOnlyWithRemoval() {
		Map<String, Long> row = Map.of("id", this.id);

		boolean[] whileHeld = this.probe.whileHolding(
				() -> assertThat(this.sharedLock.lock(new SourceId(this.id))).isTrue(),
				() -> new boolean[] { this.probe.blocked(SELECT + "for update nowait", row),
						this.probe.blocked(SELECT + "for no key update nowait", row) });

		assertThat(whileHeld).containsExactly(true, false);
		assertThat(this.probe.blocked(SELECT + "for update nowait", row)).isFalse();
	}

	@Test
	void theSharedLockSaysWhenTheSourceIsGone() {
		long gone = this.id;
		deleteSource();

		assertThat(this.sharedLock.lock(new SourceId(gone))).isFalse();
	}

}
