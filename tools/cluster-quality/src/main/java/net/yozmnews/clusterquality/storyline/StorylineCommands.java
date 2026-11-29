package net.yozmnews.clusterquality.storyline;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import net.yozmnews.clusterquality.common.AdminApi;
import net.yozmnews.clusterquality.common.ApiError;
import net.yozmnews.clusterquality.common.Arguments;
import net.yozmnews.clusterquality.common.CodePoints;
import net.yozmnews.clusterquality.common.CommandGroup;
import net.yozmnews.clusterquality.common.DataFiles;
import net.yozmnews.clusterquality.common.Decimals;
import net.yozmnews.clusterquality.common.LabelError;
import net.yozmnews.clusterquality.common.MeasureError;
import net.yozmnews.clusterquality.common.PeriodArticles;
import net.yozmnews.clusterquality.common.Records;
import net.yozmnews.clusterquality.common.Sample;
import net.yozmnews.clusterquality.storyline.Sheet.SheetArticle;
import net.yozmnews.clusterquality.storyline.StorylineMetrics.BigScore;
import net.yozmnews.clusterquality.storyline.StorylineMetrics.View;
import net.yozmnews.clusterquality.storyline.StorylineRecord.ViewMetrics;
import net.yozmnews.clusterquality.storyline.Universe.Weighting;

/**
 * 스토리라인 품질 명령 — {@code sheet} · {@code seeds} · {@code review} · {@code measure} · {@code export}. 사용법은 운영 안내
 * {@code docs/operations/storyline-evaluation.md}.
 */
public final class StorylineCommands implements CommandGroup {

	static final Arguments.Option FROM = new Arguments.Option("--from", Arguments.Kind.DATE, true, false,
		"시작일(포함, yyyy-MM-dd)");
	static final Arguments.Option TO = new Arguments.Option("--to", Arguments.Kind.DATE, true, false,
		"종료일(포함, yyyy-MM-dd)");
	static final Arguments.Option ZONE = new Arguments.Option("--zone", Arguments.Kind.TEXT, true, false,
		"날짜를 해석할 시간대(IANA ID)");
	static final Arguments.Option DUMP = new Arguments.Option("--dump", Arguments.Kind.PATH, true, false,
		"덤프 인스턴스가 되살린 고정 덤프 파일");
	static final Arguments.Option LINEAGE = new Arguments.Option("--lineage", Arguments.Kind.PATH, true, false,
		"고정 덤프를 만든 계보 덤프 파일");
	static final Arguments.Option COUNT = new Arguments.Option("--count", Arguments.Kind.COUNT, true, false,
		"씨앗 사건 수(있으면 늘리기만)");
	static final Arguments.Option SEED = new Arguments.Option("--seed", Arguments.Kind.INTEGER, false, false,
		"씨앗 값 — 없으면 있는 seeds.json 의 값, 그것도 없으면 정해 출력한다");
	static final Arguments.Option AGAINST = new Arguments.Option("--against", Arguments.Kind.PATH, false, false,
		"결과 파일 — 씨앗 흐름마다 대응된 시스템 흐름과 갈리는 사건을 보인다");
	static final Arguments.Option MEASURE_RESULT = new Arguments.Option("--result", Arguments.Kind.PATH, true, false,
		"후보 방법의 결과 파일(JSON)");
	static final Arguments.Option EXPORT_RESULT = new Arguments.Option("--result", Arguments.Kind.PATH, true, false,
		"쓸 결과 파일(JSON) — 이미 있으면 멈춘다");
	static final Arguments.Option PAIRS = new Arguments.Option("--pairs", Arguments.Kind.PATH, true, false,
		"쓸 물은 쌍 파일(JSON) — 이미 있으면 멈춘다");
	static final Arguments.Option METHOD = new Arguments.Option("--method", Arguments.Kind.TEXT, true, false,
		"결과 파일 meta.method — 방법 이름");
	static final Arguments.Option EMBEDDING_MODEL = new Arguments.Option("--embedding-model", Arguments.Kind.TEXT, true,
		false, "결과 파일 meta.embeddingModel — 임베딩 방식 · 모델");
	static final Arguments.Option BIG_BRANCHES = new Arguments.Option("--big-branches", Arguments.Kind.FLAG, false,
		false, "큰 표시에 큰 화제 목록의 행 아래에 실린 큰 화제도 넣는다 — 없으면 행(포함 나무마다 하나)만");

	private static final DateTimeFormatter LOCAL = DateTimeFormatter.ofPattern("MM-dd HH:mm");

	@Override
	public String name() {
		return "storyline";
	}

	@Override
	public String description() {
		return "흐름 품질 — 시트 · 씨앗 · 라벨 검토 · 측정 · 내보내기";
	}

	@Override
	public List<Arguments.Command> commands() {
		return List.of(
			new Arguments.Command("sheet", "고정 덤프를 되살린 덤프 인스턴스에서 기간의 사건 · 기사로 시트를 만든다",
				List.of(Arguments.DATA, FROM, TO, ZONE, DUMP, LINEAGE, Arguments.BASE_URL)),
			new Arguments.Command("seeds", "시트에서 씨앗 사건을 뽑고 라벨 틀을 만든다(같은 씨앗 값으로 늘리기)",
				List.of(Arguments.DATA, COUNT, SEED)),
			new Arguments.Command("review", "정답 흐름별 구성 사건을 보인다", List.of(Arguments.DATA, AGAINST)),
			new Arguments.Command("measure", "결과 파일을 라벨과 견주어 지표를 재고 결과 기록을 쓴다",
				List.of(Arguments.DATA, MEASURE_RESULT, Arguments.NOTE)),
			new Arguments.Command("export", "덤프 인스턴스의 흐름을 결과 파일과 물은 쌍 파일로 낸다",
				List.of(Arguments.DATA, EXPORT_RESULT, PAIRS, METHOD, EMBEDDING_MODEL, BIG_BRANCHES, Arguments.BASE_URL)));
	}

	@Override
	public void run(String command, Arguments.Parsed args, Context context) throws LabelError, MeasureError, ApiError {
		switch (command) {
			case "sheet" -> sheet(args, CommandGroup.connect(args, context.environment()), context.out());
			case "export" -> export(args, CommandGroup.connect(args, context.environment()), context);
			case "seeds" -> seeds(args, context.out());
			case "review" -> {
				if (args.get(AGAINST) != null) {
					reviewAgainst(args, context.out());
				}
				else {
					review(args, context.out());
				}
			}
			case "measure" -> measure(args, context);
			default -> throw new IllegalArgumentException("모르는 명령: " + command);
		}
	}

	private static void sheet(Arguments.Parsed args, AdminApi api, PrintStream out) throws LabelError, MeasureError, ApiError {
		Path directory = args.get(Arguments.DATA);
		for (String name : List.of(Sample.FILE, Sheet.FILE)) {
			if (Files.exists(directory.resolve(name))) {
				throw new LabelError(directory.resolve(name) + " 가 이미 있다 — 덮지 않는다");
			}
		}
		StorylineSample sample = StorylineSample.create(args.get(FROM), args.get(TO), args.get(ZONE), args.get(DUMP),
			args.get(LINEAGE));
		PeriodArticles articles = PeriodArticles.of(api, sample.period());
		List<SheetArticle> rows = new ArrayList<>();
		articles.placed().forEach((articleId, placement) -> rows.add(new SheetArticle(placement.eventId(), articleId,
			placement.article().publishedAt(), placement.article().sources(), placement.article().title())));
		if (rows.isEmpty()) {
			throw new LabelError(sample.period().start() + " ~ " + sample.period().end() + " 에 사건에 든 기사가 없다");
		}
		try {
			Files.createDirectories(directory);
		}
		catch (IOException error) {
			throw new UncheckedIOException(error);
		}
		sample.write(directory);
		Sheet sheet = new Sheet(List.copyOf(rows));
		sheet.write(directory);
		out.println("시트 " + directory.resolve(Sheet.FILE) + ": 사건 " + sheet.events().size() + " · 기사 " + rows.size()
			+ "건(기사 정보가 없어 뺀 기사 " + articles.removed() + "건, 기간 밖이라 뺀 기사 " + articles.outside() + "건)");
	}

	private static void seeds(Arguments.Parsed args, PrintStream out) throws LabelError {
		Path directory = args.get(Arguments.DATA);
		StorylineSample sample = StorylineSample.read(directory);
		Sheet sheet = Sheet.read(directory, sample);
		Seeds existing = Files.exists(directory.resolve(Seeds.FILE)) ? Seeds.read(directory, sheet) : null;
		BigInteger seed = args.get(SEED);
		if (seed == null) {
			seed = existing != null ? existing.seed() : BigInteger.valueOf(new SecureRandom().nextInt(1_000_000));
		}
		int count = args.get(COUNT);
		Seeds seeds = Seeds.draw(sheet, count, seed);
		seeds.write(directory, existing);
		int added = Labels.writeTemplates(directory, seeds);
		out.println("씨앗 " + seed + ": 씨앗 사건 " + seeds.events().size() + "개(시트 사건 " + sheet.events().size()
			+ "개), " + Labels.FILE + " 에 더한 줄 " + added);
	}

	/** 라벨 · 시트 · 씨앗을 읽은 것. */
	private record Loaded(StorylineSample sample, Sheet sheet, Seeds seeds, Labels labels) {
	}

	private static Loaded load(Path directory) throws LabelError {
		StorylineSample sample = StorylineSample.read(directory);
		Sheet sheet = Sheet.read(directory, sample);
		Seeds seeds = Seeds.read(directory, sheet);
		return new Loaded(sample, sheet, seeds, Labels.read(directory, sheet, seeds, sample));
	}

	private static void review(Arguments.Parsed args, PrintStream out) throws LabelError {
		Loaded loaded = load(args.get(Arguments.DATA));
		Labels labels = loaded.labels();
		Map<Long, List<SheetArticle>> events = loaded.sheet().events();
		ZoneId zone = loaded.sample().period().zoneId();
		Set<Long> seedSet = new HashSet<>(loaded.seeds().events());
		Map<String, List<Long>> members = eventMembers(StorylineMetrics.goldView(labels, View.ALL));
		Map<String, List<LocalDate>> bigDays = new LinkedHashMap<>();
		labels.big().stream()
			.sorted(Comparator.comparing(Labels.BigMark::storyline, CodePoints.ORDER).thenComparing(Labels.BigMark::day))
			.forEach(mark -> bigDays.computeIfAbsent(mark.storyline(), key -> new ArrayList<>()).add(mark.day()));
		Comparator<Long> first = firstArticle(events);
		for (String storyline : labels.names().keySet().stream().sorted(CodePoints.ORDER).toList()) {
			List<String> days = bigDays.getOrDefault(storyline, List.of()).stream().map(LocalDate::toString).toList();
			List<Long> eventIds = members.getOrDefault(storyline, List.of());
			out.println("== " + storyline + " " + labels.names().get(storyline) + " · 사건 " + eventIds.size() + " · 큰 날짜 "
				+ (days.isEmpty() ? "없음" : String.join(", ", days)));
			for (String line : relationLines(labels, storyline)) {
				out.println("  " + line);
			}
			for (long eventId : eventIds.stream().sorted(first).toList()) {
				show(out, events, labels, zone, seedSet, eventId,
					labels.written().get(eventId).contains(storyline) ? " " : "^");
			}
		}
		List<Long> noneSeeds = loaded.seeds().events().stream().filter(eventId -> labels.written().get(eventId).isEmpty())
			.sorted(first).toList();
		out.println("== 없음으로 적은 씨앗 " + noneSeeds.size());
		for (long eventId : noneSeeds) {
			show(out, events, labels, zone, seedSet, eventId, " ");
		}
		List<Long> marked = labels.notes().entrySet().stream()
			.filter(entry -> entry.getValue().startsWith(Labels.AMBIGUOUS_MARK) || entry.getValue().startsWith(Labels.AGAINST_MARK))
			.map(Map.Entry::getKey).sorted(first).toList();
		out.println("== " + Labels.AMBIGUOUS_MARK + " · " + Labels.AGAINST_MARK + " 메모 줄 " + marked.size());
		for (long eventId : marked) {
			List<String> written = labels.written().get(eventId).stream().sorted(CodePoints.ORDER).toList();
			out.println("  " + eventId + " [" + (written.isEmpty() ? Labels.NONE_MARK : String.join(";", written)) + "] "
				+ labels.notes().get(eventId));
		}
	}

	private static void show(PrintStream out, Map<Long, List<SheetArticle>> events, Labels labels, ZoneId zone,
		Set<Long> seedSet, long eventId, String marker) {
		List<SheetArticle> articles = events.get(eventId);
		String note = labels.notes().getOrDefault(eventId, "");
		out.println("  " + (seedSet.contains(eventId) ? "*" : " ") + marker + " " + eventId + " · "
			+ LOCAL.format(articles.getFirst().publishedAt().atZone(zone)) + " · " + articles.size() + "건"
			+ (note.isEmpty() ? "" : "  (" + note + ")"));
		for (SheetArticle article : articles) {
			out.println("      " + LOCAL.format(article.publishedAt().atZone(zone)) + " ["
				+ String.join(", ", article.sources()) + "] " + article.title());
		}
	}

	private static Comparator<Long> firstArticle(Map<Long, List<SheetArticle>> events) {
		return Comparator.<Long, Instant>comparing(eventId -> events.get(eventId).getFirst().publishedAt())
			.thenComparing(Comparator.naturalOrder());
	}

	/** 라벨 · 시트 · 씨앗과 결과 파일 하나를 견줄 준비 — measure 와 review --against 가 함께 쓴다. */
	private record Comparison(Loaded loaded, Result result, Result.RunKind kind, Universe universe,
		Map<String, Set<Long>> system, int outside, Map<Long, Set<String>> gold, Map<String, String> mapping) {
	}

	/**
	 * 라벨을 검증해 읽고, 결과 파일을 읽어 계보를 대조하고, 결과를 위로 닫아 시트 기사로 좁혀 대응을 정한다. gold · system 은
	 * 모든 층 보기(시스템도 포함을 따라 위로 닫은 것)다.
	 */
	private static Comparison compare(Path directory, Path resultPath) throws LabelError {
		Loaded loaded = load(directory);
		Result result = Result.read(resultPath);
		Result.RunKind kind = result.runKind(loaded.sample());
		Universe universe = Universe.of(loaded.sheet());
		StorylineMetrics.OnSheet onSheet = system(universe, result, View.ALL);
		Map<Long, Set<String>> gold = StorylineMetrics.goldView(loaded.labels(), View.ALL);
		return new Comparison(loaded, result, kind, universe, onSheet.storylines(), onSheet.outside(), gold,
			StorylineMetrics.matchSystem(universe, gold, onSheet.storylines()));
	}

	private static StorylineMetrics.OnSheet system(Universe universe, Result result, View view) {
		return StorylineMetrics.systemOnSheet(universe,
			StorylineMetrics.systemView(result.storylines(), result.relations(), view));
	}

	private static void reviewAgainst(Arguments.Parsed args, PrintStream out) throws LabelError {
		Path against = args.get(AGAINST);
		Comparison comparison = compare(args.get(Arguments.DATA), against);
		Map<String, List<Long>> members = eventMembers(comparison.gold());
		Map<Long, List<SheetArticle>> events = comparison.loaded().sheet().events();
		ZoneId zone = comparison.loaded().sample().period().zoneId();
		out.println("대조 " + against.getFileName() + " — 실행 종류 " + comparison.kind().name() + ", 시트 밖 기사 "
			+ comparison.outside());
		Comparator<Long> first = firstArticle(events);
		for (String storyline : StorylineMetrics.seedStorylines(comparison.gold(), comparison.loaded().seeds().events())) {
			List<String> matched = comparison.mapping().entrySet().stream()
				.filter(entry -> entry.getValue().equals(storyline)).map(Map.Entry::getKey).sorted(CodePoints.ORDER).toList();
			Set<Long> together = new HashSet<>();
			matched.forEach(candidate -> comparison.system().get(candidate)
				.forEach(article -> together.add(comparison.universe().eventOf().get(article))));
			Set<Long> expected = new HashSet<>(members.getOrDefault(storyline, List.of()));
			out.println("== " + storyline + " " + comparison.loaded().labels().names().get(storyline) + " · 대응 "
				+ (matched.isEmpty() ? "없음" : String.join(", ", matched)));
			Set<Long> systemOnly = new HashSet<>(together);
			systemOnly.removeAll(expected);
			Set<Long> goldOnly = new HashSet<>(expected);
			goldOnly.removeAll(together);
			for (Map.Entry<String, Set<Long>> part : List.of(Map.entry("시스템만", systemOnly), Map.entry("정답만", goldOnly))) {
				out.println("  " + part.getKey() + " " + part.getValue().size());
				for (long eventId : part.getValue().stream().sorted(first).toList()) {
					List<SheetArticle> articles = events.get(eventId);
					out.println("    " + eventId + " · " + LOCAL.format(articles.getFirst().publishedAt().atZone(zone)) + " · "
						+ articles.size() + "건 · " + articles.getFirst().title());
				}
			}
		}
	}

	private static void measure(Arguments.Parsed args, Context context) throws LabelError {
		Path directory = args.get(Arguments.DATA);
		Path resultPath = args.get(MEASURE_RESULT);
		Comparison comparison = compare(directory, resultPath);
		Loaded loaded = comparison.loaded();
		Labels labels = loaded.labels();
		Universe universe = comparison.universe();
		Map<View, Map<Long, Set<String>>> golds = new EnumMap<>(View.class);
		Map<View, Map<String, Set<Long>>> systems = new EnumMap<>(View.class);
		for (View view : View.values()) {
			golds.put(view, view == View.ALL ? comparison.gold() : StorylineMetrics.goldView(labels, view));
			// 시스템 쪽도 정답과 같은 규칙으로 보기마다 좁힌다 — 포함이 없는 결과 파일은 세 보기가 같다
			systems.put(view, view == View.ALL ? comparison.system() : system(universe, comparison.result(), view).storylines());
		}
		List<Long> seeds = loaded.seeds().events();
		Map<View, ViewMetrics> views = new EnumMap<>(View.class);
		for (View view : View.values()) {
			Map<Long, Set<String>> gold = golds.get(view);
			Map<String, Set<Long>> system = systems.get(view);
			views.put(view, new ViewMetrics(
				StorylineMetrics.extendedBCubed(universe, gold, system, seeds, Weighting.EVENT),
				StorylineMetrics.extendedBCubed(universe, gold, system, seeds, Weighting.ARTICLE),
				StorylineMetrics.storylineMatches(universe, gold, system, seeds, Weighting.EVENT),
				StorylineMetrics.farPairRecall(universe, gold, system, seeds, Weighting.EVENT)));
		}
		StorylineMetrics.RelationScores relations = StorylineMetrics.relationScores(labels.relations(),
			comparison.result().relations(), comparison.mapping());
		Sample period = loaded.sample().period();
		BigScore big = StorylineMetrics.bigPrecision(period.days(), labels.big(), comparison.result().big(),
			comparison.mapping());
		List<SheetArticle> articles = loaded.sheet().events().values().stream().flatMap(List::stream).toList();

		Map<String, Object> counts = new LinkedHashMap<>();
		counts.put("sheetEvents", universe.articlesOf().size());
		counts.put("sheetArticles", articles.size());
		counts.put("seedEvents", seeds.size());
		counts.put("seedArticles", seeds.stream().mapToInt(event -> universe.articlesOf().get(event).size()).sum());
		counts.put("seedsWithoutStoryline", seeds.stream().filter(event -> labels.written().get(event).isEmpty()).count());
		counts.put("labeledEvents", labels.written().size());
		counts.put("memberEvents", labels.written().values().stream().filter(written -> !written.isEmpty()).count());
		Map<String, Object> goldStorylines = new LinkedHashMap<>();
		golds.forEach((view, gold) -> {
			Set<String> distinct = new HashSet<>();
			gold.values().forEach(distinct::addAll);
			goldStorylines.put(view.name(), distinct.size());
		});
		counts.put("goldStorylines", goldStorylines);
		counts.put("relations", labels.relations().size());
		counts.put("bigMarks", labels.big().size());
		counts.put("ambiguousEvents", labels.notes().values().stream().filter(note -> note.startsWith(Labels.AMBIGUOUS_MARK)).count());
		counts.put("againstEvents", labels.notes().values().stream().filter(note -> note.startsWith(Labels.AGAINST_MARK)).count());
		counts.put("systemStorylines", comparison.system().size());
		counts.put("matchedSystemStorylines", comparison.mapping().size());
		counts.put("resultArticlesOutsideSheet", comparison.outside());
		Map<String, Long> bySource = new TreeMap<>(CodePoints.ORDER);
		articles.forEach(article -> article.sources().forEach(source -> bySource.merge(source, 1L, Long::sum)));
		counts.put("bySource", new LinkedHashMap<>(bySource));
		Map<String, Object> byDay = new LinkedHashMap<>();
		Map<LocalDate, Long> days = new TreeMap<>();
		articles.forEach(article -> days.merge(period.dayOf(article.publishedAt()), 1L, Long::sum));
		days.forEach((day, number) -> byDay.put(day.toString(), number));
		counts.put("byDay", byDay);

		Map<String, String> digests = new LinkedHashMap<>();
		for (String name : List.of(Sheet.FILE, Seeds.FILE, Labels.FILE)) {
			digests.put(name, DataFiles.sha256(directory.resolve(name)));
		}
		digests.put("result", DataFiles.sha256(resultPath));
		Map<String, String> notes = new LinkedHashMap<>();
		args.<Map.Entry<String, String>>all(Arguments.NOTE).forEach(note -> notes.put(note.getKey(), note.getValue()));
		Instant measuredAt = context.clock().instant();
		Map<String, Object> record = StorylineRecord.build(loaded.sample(), digests, comparison.result().meta(),
			comparison.kind(), counts, views, relations, big, notes, measuredAt);
		Path path = Records.write(directory, measuredAt, record);

		PrintStream out = context.out();
		out.println("기록 " + path + " — 실행 종류 " + comparison.kind().name());
		views.forEach((view, metrics) -> {
			StorylineMetrics.BCubedEstimate estimate = metrics.event();
			out.println(view.name() + " 확장 B-cubed(사건 가중) P " + Decimals.format4(estimate.precision()) + " · R "
				+ Decimals.format4(estimate.recall()) + " · F1 " + Decimals.format4(estimate.f1()) + " ["
				+ Decimals.format4(estimate.f1Interval().low()) + ", " + Decimals.format4(estimate.f1Interval().high()) + "]");
		});
		if (big != null) {
			String precision = big.precision() == null ? "없음"
				: Decimals.format4(big.precision()) + "(" + big.correct() + "/" + big.judged() + ")";
			out.println("큰 화제 정밀도 " + precision + " · 재현율 " + Decimals.format4(big.recall()) + "(" + big.found() + "/"
				+ big.gold() + ")");
		}
		if (comparison.outside() > 0) {
			out.println("주의 — 결과 파일의 시트 밖 기사 " + comparison.outside());
		}
	}

	private static void export(Arguments.Parsed args, AdminApi api, Context context) throws LabelError, ApiError {
		StorylineSample sample = StorylineSample.read(args.get(Arguments.DATA));
		Sample period = sample.period();
		Path resultPath = args.get(EXPORT_RESULT);
		Path pairsPath = args.get(PAIRS);
		List<String> existing = new ArrayList<>();
		for (Path path : List.of(resultPath, pairsPath)) {
			if (Files.exists(path)) {
				existing.add(path + " 가 이미 있다 — 덮지 않는다");
			}
		}
		if (!existing.isEmpty()) {
			throw new LabelError(existing);
		}
		AdminApi.StorylineList listing = api.storylines(period.start(), period.end(), period.zone());
		List<AdminApi.StorylineDetail> details = new ArrayList<>();
		Set<Long> seen = new HashSet<>();
		for (long storylineId : listing.ids()) {
			AdminApi.StorylineDetail detail = api.storylineDetail(storylineId);
			if (seen.add(detail.storylineId())) {
				details.add(detail);
			}
		}
		Map<Long, List<Long>> eventArticles = new LinkedHashMap<>();
		Set<Long> directEvents = new TreeSet<>();
		details.forEach(detail -> directEvents.addAll(detail.directEvents()));
		for (long eventId : directEvents) {
			eventArticles.put(eventId, api.eventArticles(eventId).articles().stream()
				.map(AdminApi.EventArticle::articleId).toList());
		}
		Map<LocalDate, List<Long>> big = new LinkedHashMap<>();
		for (LocalDate day : period.days()) {
			big.put(day, api.bigStorylines(day, period.zone(), args.flag(BIG_BRANCHES)));
		}
		Instant createdAt = context.clock().instant();
		LocalDate today = period.dayOf(createdAt);
		Set<Long> articles = new HashSet<>();
		details.forEach(detail -> detail.directEvents()
			.forEach(event -> articles.addAll(eventArticles.getOrDefault(event, List.of()))));
		Export export = Export.build(sample, details, eventArticles, big, args.get(METHOD), args.get(EMBEDDING_MODEL),
			createdAt, Records.assignmentJson(api.assignmentCriteria(today, period.zone())), listing.linking(),
			listing.relation(),
			api.judgementModels(articles, period.start(), today.isAfter(period.end()) ? today : period.end(), period.zone()));
		export.write(resultPath, pairsPath);
		PrintStream out = context.out();
		out.println("결과 " + resultPath + ": 흐름 " + ((List<?>) export.result().get("storylines")).size() + " · 관계 "
			+ ((List<?>) export.result().get("relations")).size() + " · 큰 표시 " + ((List<?>) export.result().get("big")).size()
			+ "(직접 기사가 없어 내지 않은 흐름 " + export.dropped() + ")");
		out.println("물은 쌍 " + pairsPath + ": " + export.pairs().size() + "쌍(확률 없는 쌍 " + export.unread() + ")");
	}

	/** 정답 표지 → 그 표지가 든 사건(보기 하나, 정답 맵의 순서). */
	private static Map<String, List<Long>> eventMembers(Map<Long, Set<String>> gold) {
		Map<String, List<Long>> members = new LinkedHashMap<>();
		gold.forEach((eventId, labels) -> labels.forEach(
			storyline -> members.computeIfAbsent(storyline, key -> new ArrayList<>()).add(eventId)));
		return members;
	}

	/** 스토리라인 하나의 관계 — 포함(하위) · 상위 · 다음(이어지는 스토리라인) · 앞. */
	private static List<String> relationLines(Labels labels, String storyline) {
		List<String> lines = new ArrayList<>();
		labels.relations().stream()
			.sorted(Comparator.comparing((Relation relation) -> relation.kind().name())
				.thenComparing(Relation::source, CodePoints.ORDER).thenComparing(Relation::target, CodePoints.ORDER))
			.forEach(relation -> {
				boolean contains = relation.kind() == Relation.Kind.CONTAINS;
				if (relation.source().equals(storyline)) {
					lines.add((contains ? "포함" : "다음") + ": " + relation.target());
				}
				else if (relation.target().equals(storyline)) {
					lines.add((contains ? "상위" : "앞") + ": " + relation.source());
				}
			});
		return lines;
	}
}
