package net.yozmnews.account.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import net.yozmnews.RowLockProbe;
import net.yozmnews.TestcontainersConfiguration;
import net.yozmnews.account.domain.credential.PasswordCredentialRepository;
import net.yozmnews.account.domain.invitation.InvitationRepository;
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
 * 자격 · 초대 행의 잠금 — 잠그고 읽는 저장소 메서드가 배타 잠금({@code FOR UPDATE})을 잡는지 본다. 그 잠금만 다른 연결의
 * {@code FOR KEY SHARE} 와 충돌한다({@link RowLockProbe}). 행은 커밋되고 시험 뒤에 지운다.
 * <p>
 * 지키는 규칙: account-R59 · account-R60 · account-R78 · account-R79
 */
@DataJdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class AccountRowLockTests {

	private static final String EMAIL = "row-lock-account@example.test";

	private static final byte[] TOKEN_DIGEST = { 0x29, 0x6a, 0x01 };

	@Autowired
	PasswordCredentialRepository credentials;

	@Autowired
	InvitationRepository invitations;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	PlatformTransactionManager transactionManager;

	private RowLockProbe probe;

	private long user;

	private long invitation;

	@BeforeEach
	void insertRows() {
		deleteRows();
		this.probe = new RowLockProbe(this.transactionManager, this.jdbc);
		this.user = this.jdbc.sql("""
				insert into users (email, display_name, role, status, created_at, version)
				values (:email, 'lock', 'USER', 'ACTIVE', now(), 0) returning id""")
			.param("email", EMAIL)
			.query(Long.class)
			.single();
		this.jdbc.sql("""
				insert into user_password_credentials (user_id, password_hash, password_changed_at, version)
				values (:user, 'hash', now(), 0)""").param("user", this.user).update();
		this.invitation = this.jdbc.sql("""
				insert into user_invitations (token_digest, created_at, expires_at, version)
				values (:digest, now(), now() + interval '1 day', 0) returning id""")
			.param("digest", TOKEN_DIGEST)
			.query(Long.class)
			.single();
	}

	@AfterEach
	void deleteRows() {
		this.jdbc.sql("delete from user_invitations where token_digest = :digest").param("digest", TOKEN_DIGEST).update();
		this.jdbc.sql("delete from users where email = :email").param("email", EMAIL).update();
	}

	@Test
	void lockingACredentialHoldsItExclusively() {
		String keyShare = "select user_id from user_password_credentials where user_id = :id for key share nowait";
		Map<String, Long> row = Map.of("id", this.user);

		boolean whileHeld = this.probe.whileHolding(() -> this.credentials.findLockedByUserId(this.user).orElseThrow(),
				() -> this.probe.blocked(keyShare, row));

		assertThat(whileHeld).isTrue();
		assertThat(this.probe.blocked(keyShare, row)).isFalse();
	}

	@Test
	void lockingAnInvitationHoldsItExclusively() {
		String keyShare = "select id from user_invitations where id = :id for key share nowait";
		Map<String, Long> row = Map.of("id", this.invitation);

		boolean whileHeld = this.probe.whileHolding(
				() -> this.invitations.findLockedById(this.invitation).orElseThrow(),
				() -> this.probe.blocked(keyShare, row));

		assertThat(whileHeld).isTrue();
		assertThat(this.probe.blocked(keyShare, row)).isFalse();
	}

}
