package net.yozmnews.credential.domain.key;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;

import net.yozmnews.RowLockProbe;
import net.yozmnews.TestcontainersConfiguration;
import net.yozmnews.credential.domain.crypto.KeyOwner;
import net.yozmnews.credential.domain.crypto.SealedKey;
import net.yozmnews.llm.Provider;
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
 * 키 행의 잠금 — 잠그고 읽는 저장소 메서드 둘(ID · 주인)이 배타 잠금({@code FOR UPDATE})을 잡는지 본다. 그 잠금만 다른 연결의
 * {@code FOR KEY SHARE} 와 충돌한다({@link RowLockProbe}). 행은 커밋되고 시험 뒤에 지운다.
 * <p>
 * 지키는 규칙: credential-R26 · credential-R33 · credential-R44
 */
@DataJdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class LlmKeyRowLockTests {

	private static final KeyOwner OWNER = new KeyOwner(new UserId(990_296), Provider.OPENAI);

	private static final String KEY_SHARE = "select id from llm_credentials where id = :id for key share nowait";

	@Autowired
	LlmKeyRepository keys;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	PlatformTransactionManager transactionManager;

	private RowLockProbe probe;

	private long id;

	@BeforeEach
	void insertKey() {
		deleteKey();
		this.probe = new RowLockProbe(this.transactionManager, this.jdbc);
		SealedKey sealed = new SealedKey(new byte[] { 1, 2, 3 }, new byte[] { 4, 5, 6 }, 1);
		this.id = this.keys.save(StoredLlmKey.register(OWNER, sealed, "LOCK", Instant.parse("2026-11-14T06:00:00Z")))
			.id();
	}

	@AfterEach
	void deleteKey() {
		this.jdbc.sql("delete from llm_credentials where user_id = :user").param("user", OWNER.user().value()).update();
	}

	@Test
	void lockingAKeyByIdHoldsItExclusively() {
		Map<String, Long> row = Map.of("id", this.id);

		boolean whileHeld = this.probe.whileHolding(() -> this.keys.findLockedById(this.id).orElseThrow(),
				() -> this.probe.blocked(KEY_SHARE, row));

		assertThat(whileHeld).isTrue();
		assertThat(this.probe.blocked(KEY_SHARE, row)).isFalse();
	}

	@Test
	void lockingAKeyByOwnerHoldsItExclusively() {
		Map<String, Long> row = Map.of("id", this.id);

		boolean whileHeld = this.probe.whileHolding(
				() -> this.keys.findLockedByUserIdAndProvider(OWNER.user().value(), OWNER.provider().key()).orElseThrow(),
				() -> this.probe.blocked(KEY_SHARE, row));

		assertThat(whileHeld).isTrue();
		assertThat(this.probe.blocked(KEY_SHARE, row)).isFalse();
	}

}
