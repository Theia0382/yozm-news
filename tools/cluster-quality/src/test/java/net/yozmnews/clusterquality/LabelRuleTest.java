package net.yozmnews.clusterquality;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import net.yozmnews.clusterquality.event.ArticleLabels;
import net.yozmnews.clusterquality.storyline.StorylineSample;

/**
 * 도구의 라벨 기준 버전이 운영 안내의 절 제목 "라벨 기준 N판"과 같은지 대조한다 — 버전의 정본은 운영 안내다. 운영 안내 파일
 * 경로는 Gradle 이 시스템 속성으로 넘긴다.
 */
class LabelRuleTest {

	static final Pattern HEADING = Pattern.compile("^## 라벨 기준 (\\d+)판$", Pattern.MULTILINE);

	/**
	 * 운영 안내의 {@code ## 라벨 기준 N판} 제목에서 읽은 버전 — 하나여야 한다.
	 *
	 * @param text 운영 안내
	 * @return 제목에서 읽은 버전들
	 */
	static List<Integer> guideVersions(String text) {
		List<Integer> versions = new ArrayList<>();
		Matcher matcher = HEADING.matcher(text);
		while (matcher.find()) {
			versions.add(Integer.parseInt(matcher.group(1)));
		}
		return versions;
	}

	static String guide(String property) throws Exception {
		return Files.readString(Path.of(System.getProperty(property)));
	}

	@Test
	void eventToolVersionMatchesGuide() throws Exception {
		assertThat(guideVersions(guide("yozmnews.event-guide-file"))).containsExactly(ArticleLabels.LABEL_RULE_VERSION);
	}

	@Test
	void storylineToolVersionMatchesGuide() throws Exception {
		assertThat(guideVersions(guide("yozmnews.storyline-guide-file")))
			.containsExactly(StorylineSample.LABEL_RULE_VERSION);
	}

	@Test
	void headingMustAppearExactlyOnce() {
		// 대조 leg — 버전 표기가 없거나 둘이면 위 대조가 성립하지 않는다
		assertThat(guideVersions("## 라벨 기준 1판\n본문\n")).containsExactly(1);
		assertThat(guideVersions("# 제목\n본문에 라벨 기준 1판이라고 적어도 제목이 아니다\n")).isEmpty();
		assertThat(guideVersions("## 라벨 기준 1판\n## 라벨 기준 2판\n")).containsExactly(1, 2);
	}
}
