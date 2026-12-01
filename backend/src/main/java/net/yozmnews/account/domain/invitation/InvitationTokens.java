package net.yozmnews.account.domain.invitation;

import java.util.Optional;

import net.yozmnews.account.domain.secret.SecretDigest;

/**
 * 초대 토큰 찾기 — 토큰은 다이제스트로만 찾는다({@code user_invitations.token_digest} 는 고유하고 바뀌지 않는다). 초대 aggregate 는
 * 찾은 ID 로 {@link InvitationRepository} 가 읽는다. 구현은 {@code adapter/out/persistence} 의 {@code JdbcInvitationTokens}.
 * docs/specs/account.md §4
 */
public interface InvitationTokens {

	/**
	 * 토큰 다이제스트의 초대 ID — 잠그지 않는다.
	 * @return 그 다이제스트의 초대가 없으면 비어 있다
	 */
	Optional<Long> idOf(SecretDigest tokenDigest);

}
