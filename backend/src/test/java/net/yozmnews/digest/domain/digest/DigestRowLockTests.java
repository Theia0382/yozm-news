package net.yozmnews.digest.domain.digest;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import net.yozmnews.RowLockProbe;
import net.yozmnews.TestcontainersConfiguration;
import net.yozmnews.platform.UserId;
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
 * 다이제스트 행의 잠금 — 잠그고 읽는 저장소 메서드가 배타 잠금({@code FOR UPDATE})을 잡는지 본다. 그 잠금만 다른 연결의
 * {@code FOR KEY SHARE} 와 충돌한다({@link RowLockProbe}). 행은 커밋되고 시험 뒤에 지운다.
 * <p>
 * 지키는 규칙: digest-R63 · digest-R64 · digest-R222 · digest-R223
 */
@DataJdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class DigestRowLockTests {

	private static final UserId USER = new UserId(990_296);

	private static final String KEY_SHARE = "select id from digests where id = :id for key share nowait";

	@Autowired
	DigestRepository digests;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	PlatformTransactionManager transactionManager;

	private RowLockProbe probe;

	private long id;

	@BeforeEach
	void insertDigest() {
		deleteDigest();
		this.probe = new RowLockProbe(this.transactionManager, this.jdbc);
		this.id = this.digests
			.save(Digest.schedule(USER, LocalDate.parse("2026-11-16"),
					new DigestPeriod(Instant.parse("2026-11-14T22:00:00Z"), Instant.parse("2026-11-15T22:00:00Z")),
					DigestTrigger.SCHEDULED, UUID.fromString("0a1b2c3d-0000-4000-8000-000000000296"),
					Instant.parse("2026-11-15T22:45:00Z")))
			.id()
			.value();
	}

	@AfterEach
	void deleteDigest() {
		this.jdbc.sql("delete from digests where user_id = :user").param("user", USER.value()).update();
	}

	@Test
	void lockingADigestHoldsItExclusively() {
		Map<String, Long> row = Map.of("id", this.id);

		boolean whileHeld = this.probe.whileHolding(() -> this.digests.findLockedById(this.id).orElseThrow(),
				() -> this.probe.blocked(KEY_SHARE, row));

		assertThat(whileHeld).isTrue();
		assertThat(this.probe.blocked(KEY_SHARE, row)).isFalse();
	}

}
