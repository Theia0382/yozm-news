package net.yozmnews.account.domain.account;

import java.util.List;

import net.yozmnews.platform.UserId;

/**
 * 계정 ID 목록 — 계정 공개 조회가 운영자 · 사용자 목록을 ID 만 읽으려고 쓴다. 구현은 {@code adapter/out/persistence} 의
 * {@code JdbcAccountIds}. docs/specs/account.md §4
 */
public interface AccountIds {

	/** 이 역할 · 상태의 계정 ID — ID 순 */
	List<UserId> idsByRoleAndStatus(AccountRole role, AccountStatus status);

	/** 계정 ID 가 {@code afterUserId} 보다 큰 계정 ID — ID 순으로 {@code limit} 개까지 */
	List<UserId> idsAfter(long afterUserId, int limit);

	/** 계정 ID 가 {@code afterUserId} 보다 큰 이 상태의 계정 ID — ID 순으로 {@code limit} 개까지 */
	List<UserId> idsAfterWithStatus(long afterUserId, AccountStatus status, int limit);

}
