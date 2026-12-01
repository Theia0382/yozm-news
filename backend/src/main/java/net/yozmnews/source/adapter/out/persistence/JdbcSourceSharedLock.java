package net.yozmnews.source.adapter.out.persistence;

import net.yozmnews.source.SourceId;
import net.yozmnews.source.domain.registry.SourceSharedLock;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * {@link SourceSharedLock} 의 JdbcClient 구현 — {@code sources} 행의 {@code FOR KEY SHARE}. 키를 바꾸지 않는 갱신
 * ({@code FOR NO KEY UPDATE})과는 충돌하지 않고 삭제({@code FOR UPDATE})와만 충돌한다. 이 모듈에서 소스 행을 공유 잠금하는 문장은 이것
 * 하나다. docs/specs/source.md §4
 */
@Repository
class JdbcSourceSharedLock implements SourceSharedLock {

	private final JdbcClient jdbc;

	JdbcSourceSharedLock(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public boolean lock(SourceId source) {
		return this.jdbc.sql("select id from sources where id = :source for key share")
			.param("source", source.value())
			.query(Long.class)
			.optional()
			.isPresent();
	}

}
