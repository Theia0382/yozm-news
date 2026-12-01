package net.yozmnews.source.domain.registry;

import net.yozmnews.source.SourceId;

/**
 * 소스 행의 공유 잠금 — 운영 변경과는 기다리지 않고 삭제의 배타 잠금({@link SourceRepository#findLockedById})과만 줄을 선다. 구현은
 * {@code adapter/out/persistence} 의 {@code JdbcSourceSharedLock}. docs/specs/source.md §4 · source-R154
 */
public interface SourceSharedLock {

	/**
	 * 소스 행을 공유 잠금한다. 트랜잭션 안에서 부른다.
	 * @return 소스가 있으면 참 — 없으면(지워졌으면) 거짓
	 */
	boolean lock(SourceId source);

}
