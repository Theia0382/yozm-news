package net.yozmnews.account.domain.invitation;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.relational.core.sql.LockMode;
import org.springframework.data.relational.repository.Lock;
import org.springframework.data.repository.CrudRepository;

/**
 * 초대 저장소 — docs/specs/account.md §4. 토큰으로 찾을 때는 {@link InvitationTokens} 가 ID 를 찾는다.
 */
public interface InvitationRepository extends CrudRepository<Invitation, Long> {

	/** ID 의 초대를 잠그고 읽는다 — 같은 초대의 가입 · 취소가 줄을 선다. 트랜잭션 안에서 부른다 */
	@Lock(LockMode.PESSIMISTIC_WRITE)
	Optional<Invitation> findLockedById(long id);

	/** 최근에 발급한 초대 — 발급 순 역순(ID 역순)으로 {@code limit} 개까지 */
	List<Invitation> findAllByOrderByIdDesc(Limit limit);

}
