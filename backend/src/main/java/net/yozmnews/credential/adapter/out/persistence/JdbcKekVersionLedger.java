package net.yozmnews.credential.adapter.out.persistence;

import java.util.List;

import net.yozmnews.credential.domain.key.KekVersionLedger;
import net.yozmnews.credential.domain.key.KekVersionUse;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * {@link KekVersionLedger} 의 JdbcClient 구현 — {@code llm_credentials}. docs/specs/credential.md §4
 */
@Repository
class JdbcKekVersionLedger implements KekVersionLedger {

	private final JdbcClient jdbc;

	JdbcKekVersionLedger(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public List<Long> idsNotOnVersion(int active, int limit) {
		return this.jdbc.sql("select id from llm_credentials where kek_version <> :active order by id limit :limit")
			.param("active", active)
			.param("limit", limit)
			.query(Long.class)
			.list();
	}

	@Override
	public List<KekVersionUse> versionsInUse() {
		return this.jdbc
			.sql("select kek_version, count(*) as keys from llm_credentials group by kek_version order by kek_version")
			.query((rs, n) -> new KekVersionUse(rs.getInt("kek_version"), rs.getLong("keys")))
			.list();
	}

}
