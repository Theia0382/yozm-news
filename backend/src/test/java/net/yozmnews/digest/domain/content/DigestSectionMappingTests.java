package net.yozmnews.digest.domain.content;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.yozmnews.TestcontainersConfiguration;
import net.yozmnews.digest.DigestFailure;
import net.yozmnews.digest.DigestInputs;
import net.yozmnews.digest.DigestStatus;
import net.yozmnews.digest.SectionKind;
import net.yozmnews.digest.SelectionReason;
import net.yozmnews.digest.domain.candidate.CandidateSet;
import net.yozmnews.digest.domain.digest.Completion;
import net.yozmnews.digest.domain.digest.Digest;
import net.yozmnews.digest.domain.digest.DigestPeriod;
import net.yozmnews.digest.domain.digest.DigestRepository;
import net.yozmnews.digest.domain.digest.DigestTrigger;
import net.yozmnews.digest.domain.generator.TokenUsage;
import net.yozmnews.digest.domain.input.InputItem;
import net.yozmnews.digest.domain.item.ItemKind;
import net.yozmnews.digest.domain.output.CitedDigest;
import net.yozmnews.digest.domain.output.CitedHeadline;
import net.yozmnews.digest.domain.output.CitedStory;
import net.yozmnews.llm.LlmModel;
import net.yozmnews.llm.Provider;
import net.yozmnews.platform.UserId;
import net.yozmnews.storyline.StorylineId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 다이제스트 상태 · 내용 aggregate 의 매핑 — 실제 PostgreSQL 위의 저장 · 읽기 왕복, 인용의 순서 칸, 버전, 테이블 검사.
 * <p>
 * 지키는 규칙: digest-R1 · digest-R7
 * <p>
 * 슬라이스 시험이라 시험마다 트랜잭션이 되돌린다. 기대값은 손으로 쓴 리터럴이다.
 */
@DataJdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class DigestSectionMappingTests {

	private static final Instant T0 = Instant.parse("2026-11-15T22:45:00Z");

	private static final Instant T1 = Instant.parse("2026-11-15T22:46:00Z");

	private static final LlmModel MODEL = new LlmModel(Provider.OPENAI, "gpt-5.5-mini", 100_000, true);

	@Autowired
	DigestRepository digests;

	@Autowired
	DigestSectionRepository sections;

	@Autowired
	JdbcClient jdbc;

	private Digest scheduled() {
		return this.digests.save(Digest.schedule(new UserId(42), LocalDate.parse("2026-11-16"),
				new DigestPeriod(Instant.parse("2026-11-14T22:00:00Z"), Instant.parse("2026-11-15T22:00:00Z")),
				DigestTrigger.SCHEDULED, UUID.randomUUID(), T0));
	}

	@Test
	void roundTripsTheStateThroughEachTransition() {
		Digest scheduled = scheduled();
		assertThat(scheduled.version()).contains(0L);

		Digest running = this.digests.save(scheduled.start(MODEL, 2, 0, T0));
		Digest ready = this.digests
			.save(running.complete(new Completion.Ready(new TokenUsage(1_200, 340), Duration.ofMillis(2_000), 2, 1), T1));

		Digest read = this.digests.findLockedById(ready.id().value()).orElseThrow();
		assertThat(read.status()).isEqualTo(DigestStatus.READY);
		assertThat(read.version()).contains(2L);
		assertThat(read.digestDate()).isEqualTo(LocalDate.parse("2026-11-16"));
		assertThat(read.period())
			.isEqualTo(new DigestPeriod(Instant.parse("2026-11-14T22:00:00Z"), Instant.parse("2026-11-15T22:00:00Z")));
		assertThat(read.provider()).contains("openai");
		assertThat(read.model()).contains("gpt-5.5-mini");
		assertThat(read.candidateCount()).contains(2);
		assertThat(read.usage()).contains(new TokenUsage(1_200, 340));
		assertThat(read.firstMissingItems()).contains(2);
		assertThat(read.substitutedItems()).contains(1);
		assertThat(read.durationMs()).contains(2_000L);
		assertThat(read.startedAt()).contains(T0);
		assertThat(read.completedAt()).contains(T1);
	}

	@Test
	void roundTripsTheDispatchTokenAndItsRedispatch() {
		UUID first = UUID.fromString("a4d7e2c1-6b39-4f08-8e15-2c9b0d7f3a61");
		UUID second = UUID.fromString("71f0b8c3-2e5d-4a96-b047-9d3c6e1a5f28");
		Digest scheduled = this.digests.save(Digest.schedule(new UserId(43), LocalDate.parse("2026-11-16"),
				new DigestPeriod(Instant.parse("2026-11-14T22:00:00Z"), Instant.parse("2026-11-15T22:00:00Z")),
				DigestTrigger.SCHEDULED, first, T0));

		Digest read = this.digests.findLockedById(scheduled.id().value()).orElseThrow();
		assertThat(read.dispatchToken()).isEqualTo(first);
		assertThat(read.dispatchedAt()).isEqualTo(T0);

		this.digests.save(read.redispatch(second, T1));
		Digest again = this.digests.findLockedById(scheduled.id().value()).orElseThrow();
		assertThat(again.dispatchToken()).isEqualTo(second);
		assertThat(again.dispatchedAt()).isEqualTo(T1);
		assertThat(again.createdAt()).isEqualTo(T0);
	}

	@Test
	void storesADigestMadeWithAnOpenRouterModel() {
		LlmModel openRouter = new LlmModel(Provider.OPENROUTER, "openai/gpt-6.1-terra", 32_000, true);

		Digest running = this.digests.save(scheduled().start(openRouter, 2, 0, T0));

		Digest read = this.digests.findLockedById(running.id().value()).orElseThrow();
		assertThat(read.provider()).contains("openrouter");
		assertThat(read.model()).contains("openai/gpt-6.1-terra");
	}

	@Test
	void storesTheFailureCode() {
		Digest failed = this.digests.save(this.digests.save(scheduled().start(MODEL, 2, 0, T0))
			.complete(new Completion.Failed(DigestFailure.UNREADABLE_OUTPUT, "JSON 이 아니다", null, null), T1));

		assertThat(this.jdbc.sql("select status, error_code, error_message from digests where id = :id")
			.param("id", failed.id().value())
			.query()
			.singleRow()).containsExactlyInAnyOrderEntriesOf(
					Map.of("status", "FAILED", "error_code", "UNREADABLE_OUTPUT", "error_message", "JSON 이 아니다"));
	}

	@Test
	void refusesAStaleVersion() {
		Digest scheduled = scheduled();
		this.digests.save(scheduled.start(MODEL, 2, 0, T0));

		assertThatExceptionOfType(OptimisticLockingFailureException.class)
			.isThrownBy(() -> this.digests.save(scheduled.start(MODEL, 3, 0, T1)));
	}

	@Test
	void roundTripsSectionsWithOrderedItemsAndEvents() {
		Digest digest = scheduled();
		CandidateSet items = CandidateSet.of(DigestInputs.items(
				DigestInputs.item(ItemKind.TOP_STORY, DigestInputs.event(30, SelectionReason.MAJOR_STORYLINE, 12),
						DigestInputs.event(20, SelectionReason.SUBSCRIBED, 11)),
				new InputItem(ItemKind.HEADLINE, List.of(DigestInputs.event(40, SelectionReason.SUBSCRIBED, 13)),
						new StorylineId(700))));
		CitedDigest cited = new CitedDigest("흐름", List.of(new CitedStory(items.item("I1").orElseThrow(), "하나", "요약")),
				List.of(new CitedHeadline(items.item("I2").orElseThrow(), "헤드라인", "한 줄")));

		this.sections.saveAll(DigestSection.of(digest.id(), cited));

		// 인용은 기사만 — 선정 이유는 섹션 사건 행에, 헤드라인의 코멘트는 섹션 본문에 있다
		assertThat(this.jdbc.sql("""
				select s.kind, s.position as section, s.title, s.body, i.position as item, i.article_id
				from digest_sections s left join digest_items i on i.digest_section_id = s.id
				where s.digest_id = :digest
				order by s.position, i.position
				""").param("digest", digest.id().value()).query().listOfRows())
			.extracting(row -> List.of(String.valueOf(row.get("kind")), String.valueOf(row.get("section")),
					String.valueOf(row.get("title")), String.valueOf(row.get("body")), String.valueOf(row.get("item")),
					String.valueOf(row.get("article_id"))))
			.containsExactly(List.of("OVERVIEW", "0", "null", "흐름", "null", "null"),
					List.of("TOP_STORY", "1", "하나", "요약", "0", "12"), List.of("TOP_STORY", "1", "하나", "요약", "1", "11"),
					List.of("HEADLINE", "2", "헤드라인", "한 줄", "0", "13"));
		assertThat(this.jdbc.sql("""
				select s.position || ':' || e.position || ':' || e.event_id || ':' || e.selection_reason
				from digest_sections s join digest_section_events e on e.digest_section_id = s.id
				where s.digest_id = :digest
				order by s.position, e.position
				""").param("digest", digest.id().value()).query(String.class).list())
			.containsExactly("1:0:30:MAJOR_STORYLINE", "1:1:20:SUBSCRIBED", "2:0:40:SUBSCRIBED");
		// 항목을 묶은 꼭대기는 섹션 행에 — 개요와 혼자 한 항목은 NULL
		assertThat(this.jdbc
			.sql("select position || ':' || coalesce(cast(storyline_id as text), 'null') from digest_sections "
					+ "where digest_id = :digest order by position")
			.param("digest", digest.id().value())
			.query(String.class)
			.list()).containsExactly("0:null", "1:null", "2:700");

		List<DigestSection> read = new ArrayList<>();
		this.sections.findAll().forEach(read::add);
		DigestSection story = read.stream().filter(section -> section.kind() == SectionKind.TOP_STORY).findFirst()
			.orElseThrow();
		assertThat(story.items()).containsExactly(new DigestItem(12), new DigestItem(11));
		assertThat(story.events()).containsExactly(new SectionEvent(30, SelectionReason.MAJOR_STORYLINE),
				new SectionEvent(20, SelectionReason.SUBSCRIBED));
		assertThat(story.storyline()).isEmpty();
		assertThat(read.stream().filter(section -> section.kind() == SectionKind.HEADLINE).findFirst().orElseThrow()
			.storyline()).contains(new StorylineId(700));
	}

	@Test
	void refusesAFailureWithoutACode() {
		Digest digest = scheduled();

		assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() -> this.jdbc
			.sql("update digests set status = 'FAILED', completed_at = now() where id = :id")
			.param("id", digest.id().value())
			.update());
	}

}
