package net.yozmnews.source.adapter.out.persistence;

import java.time.Instant;
import java.time.ZoneOffset;

import net.yozmnews.source.SourceId;
import net.yozmnews.source.domain.profile.FeedKey;
import net.yozmnews.source.domain.registry.FeedCreation;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * {@link FeedCreation} 의 JdbcClient 구현 — {@code feeds}. 같은 소스 · 피드 키의 판정은 고유 제약이 한다. docs/specs/source.md §4
 */
@Repository
class JdbcFeedCreation implements FeedCreation {

	private final JdbcClient jdbc;

	JdbcFeedCreation(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public int insertIfAbsent(SourceId source, FeedKey key, Instant createdAt) {
		return this.jdbc.sql("""
				insert into feeds (source_id, feed_key, enabled, poll_interval_minutes, version, created_at)
				values (:sourceId, :feedKey, false, null, 0, :createdAt)
				on conflict (source_id, feed_key) do nothing
				""")
			.param("sourceId", source.value())
			.param("feedKey", key.value())
			.param("createdAt", createdAt.atOffset(ZoneOffset.UTC))
			.update();
	}

}
