package net.yozmnews.tag.adapter.out.persistence;

import net.yozmnews.tag.TagSetId;
import net.yozmnews.tag.domain.tagset.TagSetActivation;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * {@link TagSetActivation} 의 JdbcClient 구현 — {@code tag_sets} 의 표 잠금 두 모드와 활성 칸. docs/specs/tag.md §4
 */
@Repository
class JdbcTagSetActivation implements TagSetActivation {

	private final JdbcClient jdbc;

	JdbcTagSetActivation(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public void lockForChange() {
		this.jdbc.sql("lock table tag_sets in share row exclusive mode").update();
	}

	@Override
	public void lockAgainstChange() {
		this.jdbc.sql("lock table tag_sets in share mode").update();
	}

	@Override
	public boolean isActive(TagSetId version) {
		return this.jdbc.sql("select active from tag_sets where id = :id")
			.param("id", version.value())
			.query(Boolean.class)
			.single();
	}

	@Override
	public boolean deactivate(TagSetId version) {
		return this.jdbc.sql("update tag_sets set active = false where id = :id and active")
			.param("id", version.value())
			.update() == 1;
	}

}
