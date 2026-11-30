package net.yozmnews.clusterquality.event;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import net.yozmnews.clusterquality.common.AdminApi;
import net.yozmnews.clusterquality.common.ApiError;
import net.yozmnews.clusterquality.common.Arguments;
import net.yozmnews.clusterquality.common.CodePoints;
import net.yozmnews.clusterquality.common.CommandGroup;
import net.yozmnews.clusterquality.common.DataFiles;
import net.yozmnews.clusterquality.common.Decimals;
import net.yozmnews.clusterquality.common.Instants;
import net.yozmnews.clusterquality.common.LabelError;
import net.yozmnews.clusterquality.common.MeasureError;
import net.yozmnews.clusterquality.common.PeriodArticles;
import net.yozmnews.clusterquality.common.PythonRandom;
import net.yozmnews.clusterquality.common.Records;
import net.yozmnews.clusterquality.common.Sample;
import net.yozmnews.clusterquality.event.ArticleLabels.ArticleLabel;

/**
 * 사건 묶기 품질 명령 — {@code sheet} · {@code review} · {@code measure}. 사용법은 운영 안내
 * {@code docs/operations/event-clustering-quality.md}.
 */
public final class EventCommands implements CommandGroup {

	/** 결과 기록 형식 버전. */
	public static final int RECORD_FORMAT = 4;

	static final Arguments.Option FROM = new Arguments.Option("--from", Arguments.Kind.DATE, true, false,
		"시작일(포함, yyyy-MM-dd)");
	static final Arguments.Option TO = new Arguments.Option("--to", Arguments.Kind.DATE, true, false,
		"종료일(포함, yyyy-MM-dd)");
	static final Arguments.Option ZONE = new Arguments.Option("--zone", Arguments.Kind.TEXT, true, false,
		"날짜를 해석할 시간대(IANA ID)");
	static final Arguments.Option SAMPLE = new Arguments.Option("--sample", Arguments.Kind.COUNT, false, false,
		"기사 2건 이상인 정답 사건을 이만큼 무작위로(+ 애매한 기사)");
	static final Arguments.Option SEED = new Arguments.Option("--seed", Arguments.Kind.INTEGER, false, false,
		"--sample 의 씨앗 — 없으면 정해 출력한다");
	static final Arguments.Option EMBEDDING_MODEL = new Arguments.Option("--embedding-model", Arguments.Kind.TEXT, true,
		false, "이 인스턴스의 임베딩 방식 · 모델(기록에 남긴다)");

	private static final DateTimeFormatter LOCAL = DateTimeFormatter.ofPattern("MM-dd HH:mm");

	@Override
	public String name() {
		return "event";
	}

	@Override
	public String description() {
		return "사건 묶기 품질 — 라벨 시트 · 검토 · 측정";
	}

	@Override
	public List<Arguments.Command> commands() {
		return List.of(
			new Arguments.Command("sheet", "기간의 배정된 기사로 라벨 시트를 만든다",
				List.of(Arguments.DATA, FROM, TO, ZONE, Arguments.BASE_URL)),
			new Arguments.Command("review", "정답 사건별 제목 목록을 보인다", List.of(Arguments.DATA, SAMPLE, SEED)),
			new Arguments.Command("measure", "B-cubed 를 재고 결과 기록을 쓴다",
				List.of(Arguments.DATA, EMBEDDING_MODEL, Arguments.NOTE, Arguments.BASE_URL)));
	}

	@Override
	public void run(String command, Arguments.Parsed args, Context context) throws LabelError, MeasureError, ApiError {
		switch (command) {
			case "sheet" -> sheet(args, context);
			case "review" -> review(args, context.out());
			case "measure" -> measure(args, context);
			default -> throw new IllegalArgumentException("모르는 명령: " + command);
		}
	}

	private static void sheet(Arguments.Parsed args, Context context) throws LabelError, MeasureError, ApiError {
		AdminApi api = CommandGroup.connect(args, context.environment());
		Path directory = args.get(Arguments.DATA);
		Sample sample = Sample.create(args.get(FROM), args.get(TO), args.get(ZONE), ArticleLabels.LABEL_RULE_VERSION);
		for (String name : List.of(Sample.FILE, ArticleLabels.FILE)) {
			if (Files.exists(directory.resolve(name))) {
				throw new LabelError(directory.resolve(name) + " 가 이미 있다 — 덮지 않는다");
			}
		}
		PeriodArticles articles = PeriodArticles.of(api, sample);
		List<ArticleLabels.SheetRow> rows = new ArrayList<>();
		articles.placed().forEach((articleId, placement) -> rows.add(new ArticleLabels.SheetRow(articleId,
			placement.article().publishedAt(), placement.article().sources(), placement.article().title())));
		rows.sort(Comparator.comparing(ArticleLabels.SheetRow::publishedAt)
			.thenComparingLong(ArticleLabels.SheetRow::articleId));
		try {
			Files.createDirectories(directory);
		}
		catch (IOException error) {
			throw new UncheckedIOException(error);
		}
		Sample.write(directory, sample.toJson());
		ArticleLabels.writeSheet(directory, rows);
		context.out().println("시트 " + directory.resolve(ArticleLabels.FILE) + ": 기사 " + rows.size()
			+ "건(기사 정보가 없어 뺀 기사 " + articles.removed() + "건). 사건에 배정된 기사만 담는다");
	}

	private static void review(Arguments.Parsed args, PrintStream out) throws LabelError {
		Path directory = args.get(Arguments.DATA);
		Sample sample = Sample.read(directory, ArticleLabels.LABEL_RULE_VERSION);
		List<ArticleLabel> labels = ArticleLabels.read(directory, sample);
		Map<String, List<ArticleLabel>> members = new LinkedHashMap<>();
		for (ArticleLabel label : labels) {
			if (label.event() != null) {
				members.computeIfAbsent(label.event(), key -> new ArrayList<>()).add(label);
			}
		}
		Integer count = args.get(SAMPLE);
		List<String> chosen;
		if (count == null) {
			chosen = new ArrayList<>(members.keySet());
			chosen.sort(Comparator.<String>comparingInt(event -> -members.get(event).size()).thenComparing(CodePoints.ORDER));
		}
		else {
			BigInteger seed = args.get(SEED);
			if (seed == null) {
				seed = BigInteger.valueOf(new SecureRandom().nextInt(1_000_000));
			}
			out.println("씨앗 " + seed);
			List<String> multi = members.keySet().stream().filter(event -> members.get(event).size() >= 2)
				.sorted(CodePoints.ORDER).toList();
			List<String> picked = new PythonRandom(seed).sample(multi, Math.min(count, multi.size()));
			List<String> ambiguous = labels.stream().filter(label -> label.ambiguous() && label.event() != null)
				.map(ArticleLabel::event).distinct().sorted(CodePoints.ORDER).toList();
			Set<String> unique = new LinkedHashSet<>(picked);
			unique.addAll(ambiguous);
			chosen = new ArrayList<>(unique);
		}
		for (String event : chosen) {
			List<ArticleLabel> items = new ArrayList<>(members.get(event));
			items.sort(Comparator.comparing(ArticleLabel::publishedAt).thenComparingLong(ArticleLabel::articleId));
			out.println("== " + event + " · " + items.size() + "건");
			for (ArticleLabel label : items) {
				String local = LOCAL.format(label.publishedAt().atZone(sample.zoneId()));
				String marks = label.note().isEmpty() ? "" : "  (" + label.note() + ")";
				out.println("  " + local + " [" + String.join(", ", label.sources()) + "] " + label.articleId() + " "
					+ label.title() + marks);
			}
		}
		List<ArticleLabel> excluded = labels.stream()
			.filter(label -> label.event() == null && (count == null || label.ambiguous())).toList();
		out.println(count == null ? "== 뺀 기사 " + excluded.size() + "건" : "== 뺀 기사 가운데 애매한 기사 " + excluded.size() + "건");
		for (ArticleLabel label : excluded) {
			out.println("  " + label.articleId() + " " + label.title()
				+ (label.note().isEmpty() ? "" : "  (" + label.note() + ")"));
		}
	}

	private static void measure(Arguments.Parsed args, Context context) throws LabelError, MeasureError, ApiError {
		AdminApi api = CommandGroup.connect(args, context.environment());
		Path directory = args.get(Arguments.DATA);
		Sample sample = Sample.read(directory, ArticleLabels.LABEL_RULE_VERSION);
		List<ArticleLabel> labels = ArticleLabels.read(directory, sample);
		Map<Long, AdminApi.EventDetail> details = PeriodArticles.collect(api, sample);
		Map<Long, PeriodArticles.Placement> placed = PeriodArticles.assignments(details);
		List<String> problems = new ArrayList<>();
		for (ArticleLabel label : labels) {
			PeriodArticles.Placement placement = placed.get(label.articleId());
			if (placement != null && !placement.article().publishedAt().equals(label.publishedAt())) {
				problems.add("기사 " + label.articleId() + " 의 발행 시각이 라벨 " + Instants.format(label.publishedAt())
					+ " · API " + Instants.format(placement.article().publishedAt())
					+ " 로 다르다 — 다른 인스턴스의 라벨일 수 있다");
			}
		}
		if (!problems.isEmpty()) {
			throw new MeasureError(LabelError.format(problems));
		}
		List<ArticleLabel> kept = labels.stream().filter(label -> label.event() != null).toList();
		Map<Long, String> gold = new LinkedHashMap<>();
		Map<Long, Long> system = new LinkedHashMap<>();
		for (ArticleLabel label : kept) {
			gold.put(label.articleId(), label.event());
			PeriodArticles.Placement placement = placed.get(label.articleId());
			system.put(label.articleId(), placement == null ? null : placement.eventId());
		}
		BCubed bcubed = BCubed.of(gold, system);

		Set<Long> labeledIds = new HashSet<>();
		labels.forEach(label -> labeledIds.add(label.articleId()));
		Set<LocalDate> days = new HashSet<>(sample.days());
		long unlabeledSystem = placed.entrySet().stream()
			.filter(entry -> !labeledIds.contains(entry.getKey())
				&& days.contains(sample.dayOf(entry.getValue().article().publishedAt())))
			.count();
		long closed = system.values().stream().filter(event -> event != null).distinct()
			.filter(event -> details.get(event).status().equals("CLOSED")).count();

		Instant measuredAt = context.clock().instant();
		LocalDate today = sample.dayOf(measuredAt);
		AdminApi.AssignmentCriteria criteria = api.assignmentCriteria(today, sample.zone());
		LocalDate until = today.isAfter(sample.end()) ? today : sample.end();
		Set<String> models = api.judgementModels(gold.keySet(), sample.start(), until, sample.zone());

		Map<String, Object> counts = new LinkedHashMap<>();
		counts.put("articles", kept.size());
		counts.put("excluded", labels.size() - kept.size());
		counts.put("goldEvents", bcubed.goldEvents());
		Map<String, Long> bySource = new TreeMap<>(CodePoints.ORDER);
		kept.forEach(label -> label.sources().forEach(source -> bySource.merge(source, 1L, Long::sum)));
		counts.put("bySource", new LinkedHashMap<>(bySource));
		Map<LocalDate, Long> byDay = new TreeMap<>();
		kept.forEach(label -> byDay.merge(sample.dayOf(label.publishedAt()), 1L, Long::sum));
		Map<String, Object> byDayJson = new LinkedHashMap<>();
		byDay.forEach((day, number) -> byDayJson.put(day.toString(), number));
		counts.put("byDay", byDayJson);
		counts.put("unlabeledSystemArticles", unlabeledSystem);
		counts.put("closedSystemEvents", closed);

		Map<String, Object> record = new LinkedHashMap<>();
		record.put("format", RECORD_FORMAT);
		record.put("measuredAt", Instants.format(measuredAt.truncatedTo(ChronoUnit.SECONDS)));
		Map<String, Object> sampleJson = new LinkedHashMap<>();
		sampleJson.put("start", sample.start().toString());
		sampleJson.put("end", sample.end().toString());
		sampleJson.put("zone", sample.zone());
		sampleJson.put("labelRule", sample.labelRule());
		record.put("sample", sampleJson);
		record.put("labels", Map.of("articlesSha256", DataFiles.sha256(directory.resolve(ArticleLabels.FILE))));
		record.put("counts", counts);
		Map<String, Object> settings = new LinkedHashMap<>();
		settings.put("assignment", Records.assignmentJson(criteria));
		settings.put("judgementModels", models.stream().sorted(CodePoints.ORDER).toList());
		settings.put("embeddingModel", args.<String>get(EMBEDDING_MODEL));
		Map<String, Object> notes = new LinkedHashMap<>();
		args.<Map.Entry<String, String>>all(Arguments.NOTE).forEach(note -> notes.put(note.getKey(), note.getValue()));
		settings.put("notes", notes);
		record.put("settings", settings);
		Map<String, Object> bcubedJson = new LinkedHashMap<>();
		bcubedJson.put("precision", bcubed.precision());
		bcubedJson.put("recall", bcubed.recall());
		bcubedJson.put("f1", bcubed.f1());
		bcubedJson.put("systemEvents", bcubed.systemEvents());
		bcubedJson.put("unassigned", bcubed.unassigned());
		bcubedJson.put("goldSingletons", bcubed.goldSingletons());
		bcubedJson.put("systemSingletons", bcubed.systemSingletons());
		record.put("bCubed", bcubedJson);
		Path path = Records.write(directory, measuredAt, record);

		PrintStream out = context.out();
		out.println("기록 " + path);
		out.println("B-cubed P " + Decimals.format4(bcubed.precision()) + " · R " + Decimals.format4(bcubed.recall())
			+ " · F1 " + Decimals.format4(bcubed.f1()) + " — 기사 " + bcubed.articles() + " · 정답 사건 "
			+ bcubed.goldEvents() + " · 시스템 사건 " + bcubed.systemEvents() + " · 배정 없음 " + bcubed.unassigned());
		if (unlabeledSystem > 0 || closed > 0 || bcubed.unassigned() > 0) {
			out.println("주의 — 라벨 밖 시스템 기사 " + unlabeledSystem + " · 닫힌 시스템 사건 " + closed
				+ " · 배정 없는 라벨 기사 " + bcubed.unassigned());
		}
	}
}
