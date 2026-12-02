package com.finpulse.explain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Testes de snapshot simples: compara o texto com {@code src/test/resources/explain/snapshots/<nome>.txt}.
 * Snapshot ausente é criado e o teste falha (para alguém revisar o texto). Para regravar todos depois de mudar um
 * template de propósito: {@code ./mvnw test -Dsnapshots.update=true}, e revise o diff no git.
 */
final class Snapshots {

    private static final Path DIR = Path.of("src/test/resources/explain/snapshots");

    private Snapshots() {
    }

    static void assertMatches(String name, String actual) {
        Path file = DIR.resolve(name + ".txt");
        try {
            if (Boolean.getBoolean("snapshots.update") || !Files.exists(file)) {
                boolean created = !Files.exists(file);
                Files.createDirectories(DIR);
                Files.writeString(file, actual, StandardCharsets.UTF_8);
                if (created && !Boolean.getBoolean("snapshots.update")) {
                    fail("Snapshot criado em " + file + ": revise o texto e rode de novo.");
                }
                return;
            }
            assertThat(actual).as("snapshot " + name).isEqualTo(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Texto legível da explicação, usado no snapshot. */
    static String render(Explanation e) {
        StringBuilder sb = new StringBuilder();
        for (Explanation.Block b : e.blocks()) {
            sb.append("## ").append(b.title()).append('\n');
            for (String p : b.paragraphs()) {
                sb.append("- ").append(p).append('\n');
            }
            sb.append('\n');
        }
        return sb.toString();
    }
}
