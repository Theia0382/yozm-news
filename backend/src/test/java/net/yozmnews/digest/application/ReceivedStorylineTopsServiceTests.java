package net.yozmnews.digest.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import net.yozmnews.TestcontainersConfiguration;
import net.yozmnews.platform.UserId;
import net.yozmnews.storyline.StorylineId;
import net.yozmnews.user.ReceivedStorylineTops;
import net.yozmnews.user.UserStorylineFixtures;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;

/**
 * 받은 다이제스트 항목의 흐름 — 그 사용자의 보이는 다이제스트 항목이 저장한 꼭대기를 지금 꼭대기로 풀어 받은 꼭대기와 견준다. 다른 사용자의 항목은
 * 보지 않는다.
 * <p>
 * 지키는 규칙: docs/specs/digest.md digest-R245 · docs/specs/user.md user-R145. 기대값은 손으로 쓴 값이다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@TestPropertySource(properties = "jobrunr.background-job-server.enabled=false")
class ReceivedStorylineTopsServiceTests {

	private static final Instant AT = Instant.parse("2026-11-20T01:00:00Z");

	@Autowired
	ReceivedStorylineTops received;

	@Autowired
	JdbcClient jdbc;

	@BeforeEach
	@AfterEach
	void reset() {
		UserStorylineFixtures.clear(this.jdbc);
	}

	@Test
	void aTopIsReceivedOnlyThroughTheUsersOwnItemsResolvedToTheCurrentTop() {
		UserId alice = UserStorylineFixtures.user(this.jdbc, "alice@example.com");
		UserId bob = UserStorylineFixtures.user(this.jdbc, "bob@example.com");
		long direct = storyline();
		long stored = storyline();
		long parent = storyline();
		long unrelated = storyline();
		UserStorylineFixtures.received(this.jdbc, alice, direct);
		UserStorylineFixtures.received(this.jdbc, alice, stored);
		// 항목이 묶은 stored 가 그 뒤 parent 아래로 들었다 — 지금 꼭대기는 parent
		UserStorylineFixtures.contains(this.jdbc, parent, stored);

		assertThat(this.received.received(alice, new StorylineId(direct))).isTrue();
		assertThat(this.received.received(alice, new StorylineId(parent))).isTrue();
		// 대조 — 저장한 꼭대기 그대로(지금은 하위)는 지금 꼭대기가 아니다. 무관한 꼭대기 · 다른 사용자는 받지 않았다
		assertThat(this.received.received(alice, new StorylineId(stored))).isFalse();
		assertThat(this.received.received(alice, new StorylineId(unrelated))).isFalse();
		assertThat(this.received.received(bob, new StorylineId(direct))).isFalse();
	}

	private long storyline() {
		return UserStorylineFixtures.storyline(this.jdbc, AT);
	}

}
