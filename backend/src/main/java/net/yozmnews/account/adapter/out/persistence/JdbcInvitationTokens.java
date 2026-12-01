package net.yozmnews.account.adapter.out.persistence;

import java.util.Optional;

import net.yozmnews.account.domain.invitation.InvitationTokens;
import net.yozmnews.account.domain.secret.SecretDigest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * {@link InvitationTokens} 의 JdbcClient 구현 — {@code user_invitations}. docs/specs/account.md §4
 */
@Repository
class JdbcInvitationTokens implements InvitationTokens {

	private final JdbcClient jdbc;

	JdbcInvitationTokens(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Optional<Long> idOf(SecretDigest tokenDigest) {
		return this.jdbc.sql("select id from user_invitations where token_digest = :tokenDigest")
			.param("tokenDigest", tokenDigest.value())
			.query(Long.class)
			.optional();
	}

}
