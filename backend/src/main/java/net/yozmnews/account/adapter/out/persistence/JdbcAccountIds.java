package net.yozmnews.account.adapter.out.persistence;

import java.util.List;

import net.yozmnews.account.domain.account.AccountIds;
import net.yozmnews.account.domain.account.AccountRole;
import net.yozmnews.account.domain.account.AccountStatus;
import net.yozmnews.platform.UserId;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * {@link AccountIds} 의 JdbcClient 구현 — {@code users}. docs/specs/account.md §4
 */
@Repository
class JdbcAccountIds implements AccountIds {

	private final JdbcClient jdbc;

	JdbcAccountIds(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public List<UserId> idsByRoleAndStatus(AccountRole role, AccountStatus status) {
		return this.jdbc.sql("select id from users where role = :role and status = :status order by id")
			.param("role", role.name())
			.param("status", status.name())
			.query((rs, n) -> new UserId(rs.getLong(1)))
			.list();
	}

	@Override
	public List<UserId> idsAfter(long afterUserId, int limit) {
		return this.jdbc.sql("select id from users where id > :after order by id limit :limit")
			.param("after", afterUserId)
			.param("limit", limit)
			.query((rs, n) -> new UserId(rs.getLong(1)))
			.list();
	}

	@Override
	public List<UserId> idsAfterWithStatus(long afterUserId, AccountStatus status, int limit) {
		return this.jdbc.sql("select id from users where id > :after and status = :status order by id limit :limit")
			.param("after", afterUserId)
			.param("status", status.name())
			.param("limit", limit)
			.query((rs, n) -> new UserId(rs.getLong(1)))
			.list();
	}

}
