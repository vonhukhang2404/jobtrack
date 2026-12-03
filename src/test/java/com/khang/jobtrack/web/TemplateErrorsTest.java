package com.khang.jobtrack.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 入力欄（th:field）には、必ずエラー文（th:errors）を表示する場所があること。
 * 以前、チェックを追加したのに th:errors がなく、「赤い枠だけでどこが違うか分からない」画面になったため。
 * チェックボックスや hidden など、エラーが出ない欄は除く。
 */
class TemplateErrorsTest {

    private static final Pattern FIELD = Pattern.compile("<(input|textarea|select)([^>]*?)th:field=\"\\*\\{((?:[^{}]|\\$\\{[^}]*})+)}\"([^>]*)>");
    // ↑ items[__${stat.index}__].memo のように、中に ${...} がある名前も最後まで読む
    private static final Set<String> NO_ERROR_FIELDS = Set.of("selected", "existing", "reminderEnabled", "locale", "done");

    @Test
    @DisplayName("すべての入力欄にエラー文の表示場所がある")
    void everyFieldShowsErrors() throws IOException {
        List<String> missing = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/resources/templates"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".html")).toList()) {
                String html = Files.readString(file);
                Matcher m = FIELD.matcher(html);
                while (m.find()) {
                    String attrs = m.group(2) + m.group(4);
                    String field = m.group(3);
                    String last = field.substring(field.lastIndexOf('.') + 1);
                    if (attrs.contains("type=\"hidden\"") || attrs.contains("type=\"checkbox\"") || NO_ERROR_FIELDS.contains(last)) {
                        continue;
                    }
                    if (!html.contains("th:errors=\"*{" + field + "}\"")) {
                        missing.add(file.getFileName() + " : " + field);
                    }
                }
            }
        }
        assertThat(missing).as("th:errors がない入力欄").isEmpty();
    }
}
