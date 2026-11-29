package net.yozmnews.clusterquality.storyline;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.yozmnews.clusterquality.common.DataFiles;
import net.yozmnews.clusterquality.common.Json;
import net.yozmnews.clusterquality.common.LabelError;
import net.yozmnews.clusterquality.common.PythonRandom;

/**
 * 씨앗 사건 {@code seeds.json} — 뽑은 순서 그대로.
 *
 * @param seed 씨앗 값
 * @param events 씨앗 사건
 */
public record Seeds(BigInteger seed, List<Long> events) {

	/** 씨앗 파일 이름. */
	public static final String FILE = "seeds.json";

	/**
	 * 시트의 사건 ID 를 오름차순으로 세워 CPython {@code random.Random(seed)} 로 섞고 앞의 {@code count} 개를 고른다 — 같은
	 * 씨앗이면 수를 늘려도 앞부분이 같다.
	 *
	 * @param sheet 시트
	 * @param count 1 이상 시트의 사건 수 이하
	 * @param seed 씨앗 값
	 * @return 씨앗
	 * @throws LabelError 수가 범위 밖이다
	 */
	public static Seeds draw(Sheet sheet, int count, BigInteger seed) throws LabelError {
		List<Long> events = new ArrayList<>(sheet.events().keySet());
		if (count < 1 || count > events.size()) {
			throw new LabelError("씨앗 수 " + count + " 는 1 이상 시트의 사건 수 " + events.size() + " 이하다");
		}
		new PythonRandom(seed).shuffle(events);
		return new Seeds(seed, List.copyOf(events.subList(0, count)));
	}

	/**
	 * {@code seeds.json} 을 쓴다. 이미 있으면 같은 씨앗 값으로 수를 늘릴 때만(앞부분이 같다) 바꿔 쓴다.
	 *
	 * @param directory 표본 디렉터리
	 * @param existing 있는 씨앗 — 없으면 {@code null}
	 * @throws LabelError 다른 씨앗 값이거나 늘리기가 아니다
	 */
	public void write(Path directory, Seeds existing) throws LabelError {
		Path path = directory.resolve(FILE);
		Map<String, Object> json = new LinkedHashMap<>();
		json.put("seed", seed);
		json.put("events", events);
		String text = Json.write(json);
		if (existing == null) {
			DataFiles.writeNew(path, text);
			return;
		}
		if (!existing.seed().equals(seed)) {
			throw new LabelError(path + ": 씨앗 값이 " + existing.seed() + " 다 — 다른 씨앗 값 " + seed + " 으로 바꾸지 않는다");
		}
		if (events.size() <= existing.events().size()
			|| !events.subList(0, existing.events().size()).equals(existing.events())) {
			throw new LabelError(path + ": 씨앗이 " + existing.events().size() + "개다 — 같은 씨앗 값으로 늘리기만 한다");
		}
		DataFiles.replace(path, text);
	}

	/**
	 * {@code seeds.json} 을 읽는다 — 씨앗 사건이 시트에 있고 겹치지 않는다.
	 *
	 * @param directory 표본 디렉터리
	 * @param sheet 시트
	 * @return 씨앗
	 * @throws LabelError 파일이 없거나 · 읽을 수 없거나 · 시트에 없는 사건 · 빈 씨앗 · 겹치는 씨앗
	 */
	public static Seeds read(Path directory, Sheet sheet) throws LabelError {
		Path path = directory.resolve(FILE);
		if (!Files.isRegularFile(path)) {
			throw new LabelError(path + " 가 없다 — seeds 로 먼저 만든다");
		}
		Seeds seeds;
		try {
			Map<String, Object> raw = Json.object(Json.read(path));
			List<Object> events = raw == null ? null : Json.array(raw.get("events"));
			Object seed = raw == null ? null : raw.get("seed");
			if (events == null || !(seed instanceof Long || seed instanceof BigInteger)) {
				throw new IllegalArgumentException("seed(정수) · events(배열)가 아니다");
			}
			List<Long> ids = new ArrayList<>();
			for (Object event : events) {
				Long id = Json.integer(event);
				if (id == null) {
					throw new IllegalArgumentException("씨앗 사건이 정수가 아니다 — " + event);
				}
				ids.add(id);
			}
			seeds = new Seeds(seed instanceof Long number ? BigInteger.valueOf(number) : (BigInteger) seed, List.copyOf(ids));
		}
		catch (IOException | Json.MalformedException | IllegalArgumentException error) {
			throw new LabelError(path + ": 읽을 수 없다 — " + error.getMessage());
		}
		Map<Long, List<Sheet.SheetArticle>> events = sheet.events();
		List<String> problems = new ArrayList<>();
		for (long event : seeds.events()) {
			if (!events.containsKey(event)) {
				problems.add(FILE + ": 씨앗 사건 " + event + " 가 시트에 없다");
			}
		}
		if (seeds.events().isEmpty()) {
			problems.add(FILE + ": 씨앗 사건이 없다");
		}
		if (new HashSet<>(seeds.events()).size() != seeds.events().size()) {
			problems.add(FILE + ": 씨앗 사건이 겹친다");
		}
		if (!problems.isEmpty()) {
			throw new LabelError(problems);
		}
		return seeds;
	}
}
