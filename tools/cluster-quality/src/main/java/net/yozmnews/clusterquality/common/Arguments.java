package net.yozmnews.clusterquality.common;

import java.io.Serial;
import java.math.BigInteger;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 명령 인자 — 명령마다 선언한 {@code --이름 값} 꼴의 인자를 읽는다. 이름은 전체 이름만 받는다(앞부분 약어는 받지 않는다).
 */
public final class Arguments {

	/** 운영자 API 의 기본 주소 — 배포 구성 proxy 의 기본 공개 주소. */
	public static final String DEFAULT_BASE_URL = "http://127.0.0.1:8000";

	/** 표본 디렉터리 — 모든 명령이 받는다. */
	public static final Option DATA = new Option("--data", Kind.PATH, true, false, "표본 디렉터리(공개 저장소 밖)");

	/** 운영자 API 의 주소. */
	public static final Option BASE_URL = new Option("--base-url", Kind.TEXT, false, false,
		"운영자 API 의 주소(기본 " + DEFAULT_BASE_URL + ")");

	/** 기록에 남길 메모 — 되풀이할 수 있다. */
	public static final Option NOTE = new Option("--note", Kind.NOTE, false, true, "기록에 남길 메모 KEY=VALUE(되풀이)");

	private Arguments() {
	}

	/** 인자 값의 꼴. */
	public enum Kind {
		/** 글 그대로. */
		TEXT,
		/** {@code yyyy-MM-dd} 날짜. */
		DATE,
		/** 0 이상의 정수. */
		COUNT,
		/** 정수(음수 · 큰 정수 포함). */
		INTEGER,
		/** 파일 경로. */
		PATH,
		/** {@code KEY=VALUE} 메모. */
		NOTE,
		/** 값 없는 표시. */
		FLAG
	}

	/**
	 * 인자 하나의 선언.
	 *
	 * @param name {@code --} 로 시작하는 이름
	 * @param kind 값의 꼴
	 * @param required 꼭 받아야 하는가
	 * @param repeated 여러 번 받을 수 있는가
	 * @param help 도움말
	 */
	public record Option(String name, Kind kind, boolean required, boolean repeated, String help) {
	}

	/**
	 * 명령 하나의 선언.
	 *
	 * @param name 명령 이름
	 * @param help 도움말
	 * @param options 받는 인자
	 */
	public record Command(String name, String help, List<Option> options) {
	}

	/** 인자가 틀렸다 — 종료 코드 2. */
	public static final class UsageError extends Exception {

		@Serial
		private static final long serialVersionUID = 1L;

		UsageError(String message) {
			super(message);
		}
	}

	/**
	 * 읽은 인자.
	 *
	 * @param values 이름 → 받은 값들(받은 순서)
	 * @param help {@code -h} · {@code --help} 를 받았다
	 */
	public record Parsed(Map<String, List<Object>> values, boolean help) {

		/**
		 * 한 번 받는 인자의 값.
		 *
		 * @param <T> 값의 꼴
		 * @param option 인자
		 * @return 값 — 받지 않았으면 {@code null}
		 */
		@SuppressWarnings("unchecked")
		public <T> T get(Option option) {
			List<Object> found = values.get(option.name());
			return found == null || found.isEmpty() ? null : (T) found.getLast();
		}

		/**
		 * 되풀이하는 인자의 값들.
		 *
		 * @param <T> 값의 꼴
		 * @param option 인자
		 * @return 받은 순서의 값 — 받지 않았으면 빈 목록
		 */
		@SuppressWarnings("unchecked")
		public <T> List<T> all(Option option) {
			return (List<T>) values.getOrDefault(option.name(), List.of());
		}

		/**
		 * 값 없는 표시를 받았는가.
		 *
		 * @param option 표시 인자
		 * @return 받았으면 참
		 */
		public boolean flag(Option option) {
			return values.containsKey(option.name());
		}
	}

	/**
	 * 명령의 인자를 읽는다.
	 *
	 * @param command 명령 선언
	 * @param args 명령 이름 뒤의 인자
	 * @return 읽은 인자
	 * @throws UsageError 모르는 인자 · 값 없음 · 틀린 값 · 빠진 필수 인자 · 되풀이할 수 없는 인자를 두 번 받음
	 */
	public static Parsed parse(Command command, List<String> args) throws UsageError {
		Map<String, Option> declared = new LinkedHashMap<>();
		command.options().forEach(option -> declared.put(option.name(), option));
		Map<String, List<Object>> values = new LinkedHashMap<>();
		for (int index = 0; index < args.size(); index++) {
			String arg = args.get(index);
			if (arg.equals("-h") || arg.equals("--help")) {
				return new Parsed(Map.of(), true);
			}
			String name = arg;
			String inline = null;
			int equals = arg.indexOf('=');
			if (arg.startsWith("--") && equals > 0) {
				name = arg.substring(0, equals);
				inline = arg.substring(equals + 1);
			}
			Option option = declared.get(name);
			if (option == null) {
				throw new UsageError("모르는 인자: " + arg);
			}
			Object value;
			if (option.kind() == Kind.FLAG) {
				if (inline != null) {
					throw new UsageError(name + " 는 값을 받지 않는다");
				}
				value = Boolean.TRUE;
			}
			else {
				String text = inline;
				if (text == null) {
					if (index + 1 >= args.size()) {
						throw new UsageError(name + " 에 값이 없다");
					}
					text = args.get(++index);
				}
				value = convert(option, text);
			}
			List<Object> found = values.computeIfAbsent(name, key -> new ArrayList<>());
			if (!found.isEmpty() && !option.repeated() && option.kind() != Kind.FLAG) {
				throw new UsageError(name + " 를 두 번 받았다");
			}
			found.add(value);
		}
		List<String> missing = command.options().stream()
			.filter(option -> option.required() && !values.containsKey(option.name()))
			.map(Option::name)
			.toList();
		if (!missing.isEmpty()) {
			throw new UsageError("필수 인자가 없다: " + String.join(", ", missing));
		}
		return new Parsed(values, false);
	}

	private static Object convert(Option option, String text) throws UsageError {
		String name = option.name();
		return switch (option.kind()) {
			case TEXT -> text;
			case PATH -> Path.of(text);
			case DATE -> {
				try {
					yield LocalDate.parse(text);
				}
				catch (DateTimeParseException error) {
					throw new UsageError(name + ": 날짜(yyyy-MM-dd)가 아니다 — " + text);
				}
			}
			case COUNT -> {
				int value;
				try {
					value = Integer.parseInt(text.strip());
				}
				catch (NumberFormatException error) {
					throw new UsageError(name + ": 정수가 아니다 — " + text);
				}
				if (value < 0) {
					throw new UsageError(name + ": 0 이상이다 — " + text);
				}
				yield value;
			}
			case INTEGER -> {
				try {
					yield new BigInteger(text.strip());
				}
				catch (NumberFormatException error) {
					throw new UsageError(name + ": 정수가 아니다 — " + text);
				}
			}
			case NOTE -> {
				int separator = text.indexOf('=');
				if (separator <= 0) {
					throw new UsageError(name + ": KEY=VALUE 꼴이 아니다 — " + text);
				}
				yield Map.entry(text.substring(0, separator), text.substring(separator + 1));
			}
			case FLAG -> Boolean.TRUE;
		};
	}

	/**
	 * 명령의 사용법.
	 *
	 * @param prog 명령 앞부분(예: {@code cluster-quality event measure})
	 * @param command 명령 선언
	 * @return 여러 줄의 사용법
	 */
	public static String usage(String prog, Command command) {
		StringBuilder out = new StringBuilder("사용법: ").append(prog);
		for (Option option : command.options()) {
			String shown = option.kind() == Kind.FLAG ? option.name() : option.name() + " 값";
			out.append(' ').append(option.required() ? shown : "[" + shown + "]");
		}
		out.append("\n\n").append(command.help()).append("\n\n");
		for (Option option : command.options()) {
			out.append(String.format("  %-18s %s%n", option.name(), option.help()));
		}
		return out.toString();
	}
}
