package net.yozmnews.clusterquality;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import net.yozmnews.clusterquality.common.ApiError;
import net.yozmnews.clusterquality.common.Arguments;
import net.yozmnews.clusterquality.common.CommandGroup;
import net.yozmnews.clusterquality.common.ExitCode;
import net.yozmnews.clusterquality.common.LabelError;
import net.yozmnews.clusterquality.common.MeasureError;
import net.yozmnews.clusterquality.event.EventCommands;
import net.yozmnews.clusterquality.storyline.StorylineCommands;

/**
 * 군집 품질 도구 — 첫 낱말로 사건 묶기({@code event}) · 스토리라인({@code storyline}) 명령 묶음을 고른다. 사용법은 운영 안내.
 */
public final class Main {

	/** 프로그램 이름 — 사용법 첫머리. */
	public static final String PROGRAM = "cluster-quality";

	private static final List<CommandGroup> GROUPS = List.of(new EventCommands(), new StorylineCommands());

	private Main() {
	}

	/**
	 * 프로세스 진입점 — 표준 출력 · 오류를 로캘과 관계없이 UTF-8 로 연다.
	 *
	 * @param args 인자
	 */
	public static void main(String[] args) {
		PrintStream out = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
		PrintStream err = new PrintStream(new FileOutputStream(FileDescriptor.err), true, StandardCharsets.UTF_8);
		System.exit(run(args, System.getenv(), out, err, Clock.systemUTC()));
	}

	/**
	 * 인자를 읽어 명령을 돌린다.
	 *
	 * @param args 인자 — 첫 낱말 · 명령 이름 · 명령 인자
	 * @param environment 환경 변수
	 * @param out 표준 출력
	 * @param err 표준 오류
	 * @param clock 측정 · 내보내기 시각
	 * @return 종료 코드(0 · 2 · 3)
	 */
	public static int run(String[] args, Map<String, String> environment, PrintStream out, PrintStream err,
		Clock clock) {
		if (args.length == 0 || args[0].equals("-h") || args[0].equals("--help")) {
			(args.length == 0 ? err : out).print(usage());
			return args.length == 0 ? ExitCode.MISMATCH.code() : ExitCode.OK.code();
		}
		CommandGroup group = GROUPS.stream().filter(candidate -> candidate.name().equals(args[0])).findFirst()
			.orElse(null);
		if (group == null) {
			err.print(usage());
			err.println(PROGRAM + ": 오류: 모르는 명령 묶음: " + args[0]);
			return ExitCode.MISMATCH.code();
		}
		String groupProgram = PROGRAM + " " + group.name();
		if (args.length == 1 || args[1].equals("-h") || args[1].equals("--help")) {
			(args.length == 1 ? err : out).print(groupUsage(group));
			return args.length == 1 ? ExitCode.MISMATCH.code() : ExitCode.OK.code();
		}
		Arguments.Command command = group.commands().stream()
			.filter(candidate -> candidate.name().equals(args[1])).findFirst().orElse(null);
		if (command == null) {
			err.print(groupUsage(group));
			err.println(groupProgram + ": 오류: 모르는 명령: " + args[1]);
			return ExitCode.MISMATCH.code();
		}
		String program = groupProgram + " " + command.name();
		Arguments.Parsed parsed;
		try {
			parsed = Arguments.parse(command, Arrays.asList(args).subList(2, args.length));
		}
		catch (Arguments.UsageError error) {
			err.print(Arguments.usage(program, command));
			err.println(program + ": 오류: " + error.getMessage());
			return ExitCode.MISMATCH.code();
		}
		if (parsed.help()) {
			out.print(Arguments.usage(program, command));
			return ExitCode.OK.code();
		}
		try {
			group.run(command.name(), parsed, new CommandGroup.Context(environment, out, err, clock));
			return ExitCode.OK.code();
		}
		catch (LabelError | MeasureError error) {
			err.println("멈춤 — " + error.getMessage());
			return ExitCode.MISMATCH.code();
		}
		catch (ApiError error) {
			err.println("운영자 API 오류 — " + error.getMessage());
			return ExitCode.API.code();
		}
	}

	private static String usage() {
		StringBuilder out = new StringBuilder("사용법: " + PROGRAM + " <묶음> <명령> [인자]\n\n");
		out.append("군집 품질 도구 — 사건 묶기 · 스토리라인 잇기를 정답 라벨과 견준다\n\n");
		for (CommandGroup group : GROUPS) {
			out.append(String.format("  %-10s %s%n", group.name(), group.description()));
		}
		return out.toString();
	}

	private static String groupUsage(CommandGroup group) {
		StringBuilder out = new StringBuilder("사용법: " + PROGRAM + " " + group.name() + " <명령> [인자]\n\n");
		out.append(group.description()).append("\n\n");
		for (Arguments.Command command : group.commands()) {
			out.append(String.format("  %-8s %s%n", command.name(), command.help()));
		}
		return out.toString();
	}
}
