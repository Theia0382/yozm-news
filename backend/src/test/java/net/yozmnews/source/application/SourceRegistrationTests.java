package net.yozmnews.source.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import java.time.Duration;
import java.time.InstantSource;
import java.util.List;

import net.yozmnews.TestcontainersConfiguration;
import net.yozmnews.source.SourceId;
import net.yozmnews.source.UnknownSourceException;
import net.yozmnews.source.domain.profile.FeedKey;
import net.yozmnews.source.domain.profile.PresetKey;
import net.yozmnews.source.domain.registry.Feed;
import net.yozmnews.source.domain.attribution.SourceAttributionRepository;
import net.yozmnews.source.domain.registry.FeedRepository;
import net.yozmnews.source.domain.registry.ProfileResolver;
import net.yozmnews.source.domain.registry.Source;
import net.yozmnews.source.domain.registry.SourceRepository;
import net.yozmnews.source.domain.registry.SourceSharedLock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 소스 등록 · 운영자 원문 수정과 기동 대조 — 실제 PostgreSQL 에서 합성 프리셋 multi(피드 one · two)와 합성 운영자 원문으로 본다.
 * <p>
 * 지키는 규칙: source-R1 · source-R2 · source-R3 · source-R7 · source-R8 · source-R50
 */
@Import({ TestcontainersConfiguration.class, RegistryTestCatalog.class })
@SpringBootTest
@ExtendWith(OutputCaptureExtension.class)
class SourceRegistrationTests {

	private static final String OPERATOR_TEXT = """
			# 이유: 합성 운영자 프로필
			source:
			  name: 운영자일보
			  homepage: https://operator.example
			  language: ko
			feeds:
			  - key: main
			    url: https://operator.example/rss.xml
			    section: 전체
			""";

	/** 이용조건 검토일이 있는 운영자 원문 — 피드 main · extra */
	private static final String REVIEWED_TWO_FEEDS = """
			source:
			  name: 운영자일보
			  homepage: https://operator.example
			  language: ko
			termsReviewedAt: 2026-10-01
			feeds:
			  - key: main
			    url: https://operator.example/main.xml
			    section: 전체
			  - key: extra
			    url: https://operator.example/extra.xml
			    section: 부록
			""";

	@Autowired
	SourceRegistration registration;

	@Autowired
	FeedRepository feedRepository;

	@Autowired
	PresetFeedReconciliation reconciliation;

	@Autowired
	SourceRepository sourceRepository;

	@Autowired
	SourceSharedLock sharedLock;

	@Autowired
	ProfileResolver resolver;

	@Autowired
	FeedProvisioner provisioner;

	@Autowired
	SourceAttributionRepository attributions;

	@Autowired
	TransactionTemplate transaction;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	ConfigurableApplicationContext context;

	RegistryRows rows;

	@BeforeEach
	void deleteRows() {
		this.rows = new RegistryRows(this.jdbc);
		this.rows.deleteAll();
	}

	@Test
	void registersAPresetWithEveryFeedDisabled() {
		long source = registered(this.registration.registerPreset(new PresetKey("multi")));

		assertThat(this.rows.feeds(source)).containsExactly("one:false", "two:false");
		assertThat(this.rows.count("feed_poll_states")).isEqualTo(2);
		assertThat(this.jdbc.sql("select preset_key || '/' || enabled from sources where id = :id")
			.param("id", source)
			.query(String.class)
			.single()).isEqualTo("multi/false");
	}

	@Test
	void refusesASecondSourceForTheSamePreset() {
		this.registration.registerPreset(new PresetKey("multi"));

		Registration again = this.registration.registerPreset(new PresetKey("multi"));

		assertThat(again).isEqualTo(new Registration.PresetAlreadyRegistered(new PresetKey("multi")));
		assertThat(this.rows.count("sources")).isEqualTo(1);
		assertThat(this.rows.count("feeds")).isEqualTo(2);
	}

	@Test
	void refusesAPresetMissingFromTheCatalog() {
		assertThat(this.registration.registerPreset(new PresetKey("gone")))
			.isEqualTo(new Registration.PresetNotFound(new PresetKey("gone")));
		assertThat(this.rows.count("sources")).isZero();
	}

	@Test
	void refusesAnInvalidOperatorProfileWithItsProblems() {
		Registration result = this.registration.registerOperatorProfile("source:\n  name: 이름만\n");

		assertThat(result).isInstanceOfSatisfying(Registration.InvalidProfile.class,
				invalid -> assertThat(invalid.problems()).isNotEmpty());
		assertThat(this.rows.count("sources")).isZero();
	}

	@Test
	void keepsTheOperatorProfileTextVerbatim() {
		long source = registered(this.registration.registerOperatorProfile(OPERATOR_TEXT));

		assertThat(this.jdbc.sql("select profile from sources where id = :id")
			.param("id", source)
			.query(String.class)
			.single()).isEqualTo(OPERATOR_TEXT);
		assertThat(this.rows.feeds(source)).containsExactly("main:false");
	}

	@Test
	void reconciliationAddsAFeedNewToThePresetAndWarnsAboutADroppedOne(CapturedOutput output) {
		long source = registered(this.registration.registerPreset(new PresetKey("multi")));
		long two = this.rows.feedId(source, "two");
		this.jdbc.sql("delete from feed_poll_states where feed_id = :feed").param("feed", two).update();
		this.jdbc.sql("delete from feeds where id = :feed").param("feed", two).update();
		this.rows.insertFeed(source, "gone");

		this.context.publishEvent(new ApplicationReadyEvent(new SpringApplication(), new String[0], this.context,
				Duration.ZERO));

		assertThat(this.rows.feeds(source)).containsExactly("gone:false", "one:false", "two:false");

		this.reconciliation.reconcile();

		assertThat(this.rows.feeds(source)).containsExactly("gone:false", "one:false", "two:false");
		assertThat(this.rows.hasPollState(this.rows.feedId(source, "two"))).isTrue();
		assertThat(output).contains("프로필에서 빠진 피드 — 소스 " + source + " 피드 gone");
	}

	@Test
	void registeringRecordsTheProfileNameAsTheAttribution() {
		long preset = registered(this.registration.registerPreset(new PresetKey("multi")));
		long operator = registered(this.registration.registerOperatorProfile(OPERATOR_TEXT));

		assertThat(this.rows.recordedName(preset)).contains("멀티일보");
		assertThat(this.rows.recordedName(operator)).contains("운영자일보");
	}

	@Test
	void revisionRecordsTheNameOfTheNewText() {
		long source = registered(this.registration.registerOperatorProfile(OPERATOR_TEXT));

		this.registration.reviseOperatorProfile(new SourceId(source), OPERATOR_TEXT.replace("운영자일보", "운영자신문"));

		assertThat(this.rows.recordedName(source)).contains("운영자신문");
	}

	@Test
	void reconciliationRecordsTheNameOfASourceWhoseProfileItGets() {
		long recorded = this.jdbc
			.sql("insert into sources (preset_key, enabled, version, created_at) values ('multi', false, 0, now()) "
					+ "returning id")
			.query(Long.class)
			.single();
		long vanished = this.jdbc
			.sql("insert into sources (preset_key, enabled, version, created_at) values ('vanished', false, 0, now()) "
					+ "returning id")
			.query(Long.class)
			.single();

		this.reconciliation.reconcile();

		assertThat(this.rows.recordedName(recorded)).contains("멀티일보");
		assertThat(this.rows.recordedName(vanished)).isEmpty();
	}

	@Test
	void revisionUnhidesAHiddenFeedWhoseKeyIsBackInTheText() {
		long source = registered(this.registration.registerOperatorProfile(OPERATOR_TEXT));
		long extra = this.rows.insertFeed(source, "extra");
		this.rows.insertPollState(extra);
		long gone = this.rows.insertFeed(source, "gone");
		this.rows.insertPollState(gone);
		this.rows.hide("feeds", extra);
		this.rows.hide("feeds", gone);

		Revision revision = this.registration.reviseOperatorProfile(new SourceId(source), REVIEWED_TWO_FEEDS);

		assertThat(revision).isEqualTo(new Revision.Revised(List.of(), false, List.of()));
		assertThat(this.rows.hidden("feeds", extra)).isFalse();
		assertThat(this.rows.hidden("feeds", gone)).isTrue();
		assertThat(this.rows.feeds(source)).containsExactly("extra:false", "gone:false", "main:false");
	}

	@Test
	void reconciliationReconcilesAHiddenSourceAndUnhidesAFeedBackInThePreset(CapturedOutput output) {
		long source = registered(this.registration.registerPreset(new PresetKey("multi")));
		long one = this.rows.feedId(source, "one");
		this.jdbc.sql("delete from feed_poll_states where feed_id = :feed").param("feed", one).update();
		this.jdbc.sql("delete from feeds where id = :feed").param("feed", one).update();
		long two = this.rows.feedId(source, "two");
		this.rows.hide("feeds", two);
		long typo = this.rows.insertFeed(source, "typo");
		this.rows.insertPollState(typo);
		this.rows.hide("feeds", typo);
		this.rows.hide("sources", source);

		this.reconciliation.reconcile();

		assertThat(this.rows.feeds(source)).containsExactly("one:false", "two:false", "typo:false");
		assertThat(this.rows.hidden("feeds", two)).isFalse();
		assertThat(this.rows.hidden("feeds", typo)).isTrue();
		assertThat(this.rows.hidden("sources", source)).isTrue();
		assertThat(output).contains("프로필에 다시 생긴 숨긴 피드를 꺼진 채로 다시 보인다 — 소스 " + source + " 피드 two")
			.doesNotContain("프로필에서 빠진 피드 — 소스 " + source);
	}

	@Test
	void reconciliationSkipsASourceWhoseHiddenFeedChangedMeanwhileAndGoesOn(CapturedOutput output) {
		long first = registered(this.registration.registerPreset(new PresetKey("multi")));
		long two = this.rows.feedId(first, "two");
		this.rows.hide("feeds", two);
		long second = this.jdbc
			.sql("insert into sources (preset_key, enabled, version, created_at) values ('solo', false, 0, now()) "
					+ "returning id")
			.query(Long.class)
			.single();
		// 대조가 첫 소스의 피드를 읽은 뒤 다른 쪽이 숨긴 피드 two 를 먼저 저장한 것처럼 버전을 올린다
		FeedRepository meanwhile = mock(FeedRepository.class, delegatesTo(this.feedRepository));
		doAnswer(invocation -> {
			List<Feed> found = this.feedRepository.findAllBySourceId(invocation.getArgument(0));
			if (invocation.<Long>getArgument(0) == first) {
				this.jdbc.sql("update feeds set version = version + 1 where id = :feed").param("feed", two).update();
			}
			return found;
		}).when(meanwhile).findAllBySourceId(anyLong());

		new PresetFeedReconciliation(this.sourceRepository, this.sharedLock, meanwhile, this.resolver, this.provisioner,
				this.attributions, this.transaction, InstantSource.system())
			.reconcile();

		assertThat(output).contains("다른 변경과 겹쳐 이 소스의 기동 대조를 건너뛴다 — 소스 " + first);
		assertThat(this.rows.hidden("feeds", two)).isTrue();
		assertThat(this.rows.feeds(second)).containsExactly("all:false");
	}

	@Test
	void reconciliationDoesNotWarnAboutAHiddenSource(CapturedOutput output) {
		long hiddenVanished = this.jdbc
			.sql("insert into sources (preset_key, enabled, version, created_at) values ('vanished', false, 0, now()) "
					+ "returning id")
			.query(Long.class)
			.single();
		this.rows.hide("sources", hiddenVanished);
		long shownVanished = this.jdbc
			.sql("insert into sources (preset_key, enabled, version, created_at) values ('lost', false, 0, now()) "
					+ "returning id")
			.query(Long.class)
			.single();
		long hidden = registered(this.registration.registerPreset(new PresetKey("multi")));
		this.rows.insertPollState(this.rows.insertFeed(hidden, "stray"));
		this.rows.hide("sources", hidden);

		this.reconciliation.reconcile();

		assertThat(output).contains("프리셋이 사라졌다 — 소스 " + shownVanished + " 의")
			.doesNotContain("프리셋이 사라졌다 — 소스 " + hiddenVanished + " 의")
			.doesNotContain("프로필에서 빠진 피드 — 소스 " + hidden + " 피드");
	}

	@Test
	void reconciliationSkipsASourceDeletedAfterTheListWasReadAndGoesOn(CapturedOutput output) {
		long deleted = registered(this.registration.registerPreset(new PresetKey("multi")));
		long next = this.jdbc
			.sql("insert into sources (preset_key, enabled, version, created_at) values ('solo', false, 0, now()) "
					+ "returning id")
			.query(Long.class)
			.single();
		// 대조가 소스 목록을 읽은 뒤 다른 쪽이 첫 소스를 지운 것처럼 한다
		SourceRepository deleting = mock(SourceRepository.class, delegatesTo(this.sourceRepository));
		doAnswer(invocation -> {
			Iterable<Source> all = this.sourceRepository.findAll();
			this.rows.deleteSource(deleted);
			return all;
		}).when(deleting).findAll();

		new PresetFeedReconciliation(deleting, this.sharedLock, this.feedRepository, this.resolver, this.provisioner,
				this.attributions, this.transaction, InstantSource.system())
			.reconcile();

		assertThat(this.rows.feeds(next)).containsExactly("all:false");
		assertThat(this.rows.count("sources")).isEqualTo(1);
		assertThat(output).contains("기동 대조 사이 지워진 소스를 건너뛴다 — 소스 " + deleted);
	}

	@Test
	void reconciliationWarnsAboutAPresetThatIsGone(CapturedOutput output) {
		this.jdbc.sql("insert into sources (preset_key, enabled, version, created_at) values ('vanished', true, 0, now())")
			.update();

		this.reconciliation.reconcile();

		assertThat(output).contains("프리셋이 사라졌다").contains("vanished");
		assertThat(this.rows.count("feeds")).isZero();
	}

	@Test
	void revisionDisablesOnlyTheEnabledFeedWhoseReadingChanged() {
		long source = enabledOperatorSource();

		Revision result = this.registration.reviseOperatorProfile(new SourceId(source),
				REVIEWED_TWO_FEEDS.replace("main.xml", "main-v2.xml").replace("section: 부록", "section: 덤"));

		assertThat(result).isEqualTo(new Revision.Revised(List.of(new FeedKey("main")), false, List.of()));
		assertThat(this.rows.feeds(source)).containsExactly("extra:true", "main:false");
		assertThat(sourceText(source)).contains("main-v2.xml");
		assertThat(sourceEnabled(source)).isTrue();
	}

	@Test
	void revisionListsTheDisabledFeedsInTheOrderTheyWereCreated() {
		long source = enabledOperatorSource();

		Revision result = this.registration.reviseOperatorProfile(new SourceId(source),
				REVIEWED_TWO_FEEDS.replace("language: ko", "language: en"));

		// main 을 먼저 만들었다 — 만든 순(main, extra)은 사전 순(extra, main)과 다르다
		assertThat(result).isEqualTo(new Revision.Revised(List.of(new FeedKey("main"), new FeedKey("extra")), false,
				List.of()));
		assertThat(this.rows.feeds(source)).containsExactly("extra:false", "main:false");
	}

	@Test
	void revisionAddsAFeedNewToTheTextDisabledWithItsPollState() {
		long source = enabledOperatorSource();

		Revision result = this.registration.reviseOperatorProfile(new SourceId(source), REVIEWED_TWO_FEEDS + """
				  - key: added
				    url: https://operator.example/added.xml
				    section: 새것
				""");

		long added = this.rows.feedId(source, "added");
		assertThat(result).isEqualTo(new Revision.Revised(List.of(), false, List.of(new FeedKey("added"))));
		assertThat(this.rows.feeds(source)).containsExactly("added:false", "extra:true", "main:true");
		assertThat(this.rows.hasPollState(added)).isTrue();
	}

	@Test
	void revisionDropsTheTermsDateAndDisablesTheSource() {
		long source = enabledOperatorSource();

		Revision result = this.registration.reviseOperatorProfile(new SourceId(source),
				REVIEWED_TWO_FEEDS.replace("termsReviewedAt: 2026-10-01\n", ""));

		assertThat(result).isEqualTo(new Revision.Revised(List.of(), true, List.of()));
		assertThat(sourceEnabled(source)).isFalse();
		assertThat(this.rows.feeds(source)).containsExactly("extra:true", "main:true");
	}

	@Test
	void revisionWithAnInvalidTextChangesNothing() {
		long source = enabledOperatorSource();

		Revision result = this.registration.reviseOperatorProfile(new SourceId(source), "source:\n  name: 이름만\n");

		assertThat(result).isInstanceOfSatisfying(Revision.InvalidProfile.class,
				invalid -> assertThat(invalid.problems()).isNotEmpty());
		assertThat(sourceText(source)).isEqualTo(REVIEWED_TWO_FEEDS);
		assertThat(this.rows.feeds(source)).containsExactly("extra:true", "main:true");
	}

	@Test
	void presetSourceHasNoTextToRevise() {
		long source = registered(this.registration.registerPreset(new PresetKey("multi")));

		assertThat(this.registration.reviseOperatorProfile(new SourceId(source), REVIEWED_TWO_FEEDS))
			.isEqualTo(new Revision.NotOperatorProfile());
		assertThat(this.rows.feeds(source)).containsExactly("one:false", "two:false");
	}

	@Test
	void missingSourceIsReportedBeforeTheTextIsValidated() {
		assertThatExceptionOfType(UnknownSourceException.class)
			.isThrownBy(() -> this.registration.reviseOperatorProfile(new SourceId(999_999), "틀린 원문"))
			.satisfies(ex -> assertThat(ex.id()).isEqualTo(new SourceId(999_999)));
	}

	@Test
	void aFeedReadBeforeTheRevisionCannotBeSavedAfterIt() {
		long source = enabledOperatorSource();
		Feed staleUnchanged = this.feedRepository.findById(this.rows.feedId(source, "extra")).orElseThrow();
		Feed staleDisabled = this.feedRepository.findById(this.rows.feedId(source, "main")).orElseThrow();

		this.registration.reviseOperatorProfile(new SourceId(source),
				REVIEWED_TWO_FEEDS.replace("main.xml", "main-v2.xml"));

		// 수정이 끈 피드 — 바뀐 행이라 언제나 버전이 오른다(대조)
		assertThatExceptionOfType(OptimisticLockingFailureException.class)
			.isThrownBy(() -> this.feedRepository.save(staleDisabled));
		// 수정이 바꾸지 않은 피드 — 피드 행을 모두 저장해야 버전이 오른다
		assertThatExceptionOfType(OptimisticLockingFailureException.class)
			.isThrownBy(() -> this.feedRepository.save(staleUnchanged));
	}

	/** 검토일이 있는 운영자 원문(피드 main · extra)을 등록하고 소스와 두 피드를 켠 상태로 둔다 */
	private long enabledOperatorSource() {
		long source = registered(this.registration.registerOperatorProfile(REVIEWED_TWO_FEEDS));
		this.jdbc.sql("update sources set enabled = true where id = :id").param("id", source).update();
		this.jdbc.sql("update feeds set enabled = true where source_id = :id").param("id", source).update();
		return source;
	}

	private String sourceText(long source) {
		return this.jdbc.sql("select profile from sources where id = :id").param("id", source).query(String.class).single();
	}

	private boolean sourceEnabled(long source) {
		return this.jdbc.sql("select enabled from sources where id = :id")
			.param("id", source)
			.query(Boolean.class)
			.single();
	}

	private static long registered(Registration result) {
		assertThat(result).isInstanceOf(Registration.Registered.class);
		return ((Registration.Registered) result).id().value();
	}

}
