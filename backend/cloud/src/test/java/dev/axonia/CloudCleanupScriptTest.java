package dev.axonia;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A Cloud test that commits rows empties the closed tables as well as the open ones, the closed ones first: every
 * {@code @Sql} that runs either cleanup script, outside a comment, runs this exact pair and nothing else.
 */
class CloudCleanupScriptTest {

    private static final Path TESTS = Path.of("src/test/java");

    private static final String BOTH_SCRIPTS = "scripts = {\"/sql/cloud-cleanup.sql\", \"/sql/cleanup.sql\"}";

    private static final List<String> THE_PAIR = List.of("\"/sql/cloud-cleanup.sql\"", "\"/sql/cleanup.sql\"");

    private static final Pattern SCRIPTS_ARRAY = Pattern.compile("\\b(?:scripts|value)\\s*=\\s*\\{([^}]*)}");

    private static final Pattern EITHER_SCRIPT = Pattern.compile("\"/sql/(?:cloud-)?cleanup\\.sql\"");

    private static final Pattern SQL_ANNOTATION = Pattern
            .compile("@(?:org\\.springframework\\.test\\.context\\.jdbc\\.)?Sql\\s*\\(([^)]*)\\)");

    @Test
    void everyCloudTestThatCleansUpRunsTheClosedCleanupThenTheOpenOne() throws IOException {

        try (var files = Files.walk(TESTS)) {
            // when
            var offenders = files.filter(file -> file.toString().endsWith(".java"))
                    .filter(file -> !runsOnlyThePair(JavaSource.withoutComments(read(file)))).map(Path::toString)
                    .sorted().toList();

            // then
            assertThat(offenders).as("Cloud tests running a cleanup script other than as " + BOTH_SCRIPTS
                    + ": the open script alone leaves the closed tables' rows behind, and every class runs the "
                    + "pair in the one order /sql/cloud-cleanup.sql documents").isEmpty();
        }
    }

    private static boolean runsOnlyThePair(String code) {

        return SQL_ANNOTATION.matcher(code).results().map(annotation -> annotation.group(1))
                .filter(arguments -> EITHER_SCRIPT.matcher(arguments).find())
                .allMatch(arguments -> scriptsIn(arguments).equals(THE_PAIR)
                        && EITHER_SCRIPT.matcher(arguments).results().count() == THE_PAIR.size());
    }

    private static List<String> scriptsIn(String arguments) {

        var array = SCRIPTS_ARRAY.matcher(arguments);
        return array.find() ? Arrays.stream(array.group(1).split(",")).map(String::strip).toList() : List.of();
    }

    private static String read(Path file) {

        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
