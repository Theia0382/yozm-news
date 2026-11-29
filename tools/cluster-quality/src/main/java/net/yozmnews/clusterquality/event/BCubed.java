package net.yozmnews.clusterquality.event;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 묶음 정확도(B-cubed) — 정밀도 · 재현율 · F1 과 묶음 수.
 *
 * <p>시스템의 판정(배정 · 병합)은 운영자 API 가 낸 결과를 받기만 한다 — 판정 규칙은 앱의 event 모듈이 정본이고 이 도구는
 * 그 규칙을 계산하지 않는다. {@code systemEvents} 는 라벨 기사가 속한 시스템 묶음 수다 — 배정 없는 기사는 저마다 한
 * 묶음으로 센다. 단독 묶음 수는 라벨 기사 안에서 센 크기 1 인 묶음 수다.
 *
 * @param precision 정밀도
 * @param recall 재현율
 * @param f1 F1
 * @param articles 라벨 기사 수(뺀 기사 제외)
 * @param goldEvents 정답 사건 수
 * @param systemEvents 시스템 묶음 수
 * @param unassigned 배정 없는 라벨 기사 수
 * @param goldSingletons 기사 하나뿐인 정답 사건 수
 * @param systemSingletons 기사 하나뿐인 시스템 묶음 수
 */
public record BCubed(double precision, double recall, double f1, int articles, int goldEvents, int systemEvents,
	int unassigned, int goldSingletons, int systemSingletons) {

	/**
	 * B-cubed 를 잰다. 합은 {@code gold} 의 순서로 더한다.
	 *
	 * @param gold 뺀 기사를 제외한 기사 → 정답 표지(순서 있는 맵)
	 * @param system 같은 기사 → 시스템 사건 ID — {@code null} 은 배정 없음(그 기사 혼자인 묶음이고, 배정 없는 기사끼리 묶지
	 *     않는다)
	 * @return 지표
	 * @throws IllegalArgumentException 키 집합이 다르거나 비었다
	 */
	public static BCubed of(Map<Long, String> gold, Map<Long, Long> system) {
		if (!gold.keySet().equals(system.keySet())) {
			throw new IllegalArgumentException("정답과 시스템의 기사 집합이 다르다");
		}
		if (gold.isEmpty()) {
			throw new IllegalArgumentException("기사가 없다");
		}
		Map<Long, Object> systemKeys = new HashMap<>();
		system.forEach((article, event) -> systemKeys.put(article,
			event != null ? (Object) ("event:" + event) : (Object) ("unassigned:" + article)));
		Map<String, Set<Long>> goldMembers = new LinkedHashMap<>();
		Map<Object, Set<Long>> systemMembers = new LinkedHashMap<>();
		gold.forEach((article, label) -> {
			goldMembers.computeIfAbsent(label, key -> new HashSet<>()).add(article);
			systemMembers.computeIfAbsent(systemKeys.get(article), key -> new HashSet<>()).add(article);
		});
		double precisionSum = 0.0;
		double recallSum = 0.0;
		for (Map.Entry<Long, String> entry : gold.entrySet()) {
			Set<Long> goldCluster = goldMembers.get(entry.getValue());
			Set<Long> systemCluster = systemMembers.get(systemKeys.get(entry.getKey()));
			Set<Long> both = new HashSet<>(goldCluster);
			both.retainAll(systemCluster);
			precisionSum += (double) both.size() / systemCluster.size();
			recallSum += (double) both.size() / goldCluster.size();
		}
		int count = gold.size();
		double precision = precisionSum / count;
		double recall = recallSum / count;
		return new BCubed(precision, recall, 2 * precision * recall / (precision + recall), count, goldMembers.size(),
			systemMembers.size(), (int) system.values().stream().filter(Objects::isNull).count(),
			(int) goldMembers.values().stream().filter(members -> members.size() == 1).count(),
			(int) systemMembers.values().stream().filter(members -> members.size() == 1).count());
	}
}
