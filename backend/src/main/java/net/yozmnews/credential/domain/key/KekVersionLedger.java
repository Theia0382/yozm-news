package net.yozmnews.credential.domain.key;

import java.util.List;

/**
 * 키의 KEK 버전 조회 — 재암호화가 다시 감쌀 키를 고르고, 기동 검사가 쓰이는 버전을 본다. 구현은 {@code adapter/out/persistence} 의
 * {@code JdbcKekVersionLedger}. docs/specs/credential.md §4
 */
public interface KekVersionLedger {

	/** DEK 를 감싼 KEK 가 활성 버전이 아닌 키의 ID — 작은 ID 부터 {@code limit} 개까지 */
	List<Long> idsNotOnVersion(int active, int limit);

	/** KEK 버전마다 그 버전을 가리키는 키의 수 — 버전 순 */
	List<KekVersionUse> versionsInUse();

}
