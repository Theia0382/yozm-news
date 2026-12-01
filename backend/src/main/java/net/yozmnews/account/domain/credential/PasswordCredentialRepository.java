package net.yozmnews.account.domain.credential;

import java.util.Optional;

import org.springframework.data.relational.core.sql.LockMode;
import org.springframework.data.relational.repository.Lock;
import org.springframework.data.repository.CrudRepository;

/**
 * 자체 로그인 자격 저장소 — 식별자는 사용자 ID. docs/specs/account.md §4 · account-R16
 */
public interface PasswordCredentialRepository extends CrudRepository<PasswordCredential, Long> {

	/**
	 * 자격 행을 잠그고 읽는다 — 자격을 바꾸는 유스케이스(비밀번호 변경 · 복구 재설정 · 초기 비밀번호 재설정)가 판정 전에, 로그인이 세션을 연 뒤의
	 * 다시 확인에서 부른다. 같은 계정의 변경 · 확인은 이 잠금에서 줄을 서, 나중 쪽이 앞 쪽의 결과를 보고 판정한다. 트랜잭션 안에서 부른다.
	 * @return 자격이 없으면 비어 있다
	 */
	@Lock(LockMode.PESSIMISTIC_WRITE)
	Optional<PasswordCredential> findLockedByUserId(long userId);

}
