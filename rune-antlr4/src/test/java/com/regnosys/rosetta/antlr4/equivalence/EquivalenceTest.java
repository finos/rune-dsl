/*
 * Copyright 2026 REGnosys
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.regnosys.rosetta.antlr4.equivalence;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs the equivalence check, with the expression shape check, over the hand-written cases and every .rosetta file
 * of this repository (outside target/ folders and outside this module), and checks that the checker itself fails
 * when it should. The working directory is this module's folder.
 */
class EquivalenceTest {

    private static final String CASES = "equivalence/cases/";

    @Test
    void antlr4GrammarAgreesWithXtext() throws Exception {
        String report = run(0,
                "--keywords", "--strict", "--shape",
                "--expected", "equivalence/expected-differences.txt",
                "--exclude", ".",
                "--set", "negative=reject:" + CASES + "negative",
                "--set", "positive=accept:" + CASES + "positive",
                "--set", "probe=agree:" + CASES + "probe",
                "--set", "repository=agree:..");
        assertTrue(report.contains("RESULT: PASS"), report);
    }

    @Test
    void failsWhenASetExpectationIsViolated() throws Exception {
        String report = run(1, "--set", "x=accept:" + CASES + "negative");
        assertTrue(report.contains("expected both to accept"), report);
    }

    @Test
    void failsOnAStaleListedDifference(@TempDir Path dir) throws Exception {
        Path agreed = Paths.get(CASES + "positive/p01-schema.rosetta").toAbsolutePath();
        Path list = dir.resolve("expected.txt");
        Files.writeString(list, agreed + "\txtext-rejects\tstale entry: both accept this file\n");
        String report = run(1, "--expected", list.toString(), "--set", "positive=accept:" + CASES + "positive");
        assertTrue(report.contains("listed difference no longer occurs"), report);
    }

    @Test
    void failsOnAListedFileThatDoesNotExist(@TempDir Path dir) throws Exception {
        Path list = dir.resolve("expected.txt");
        Files.writeString(list, "no-such-file.rosetta\txtext-rejects\tmissing\n");
        String report = run(1, "--expected", list.toString(), "--set", "positive=accept:" + CASES + "positive");
        assertTrue(report.contains("does not exist"), report);
    }

    @Test
    void strictFailsOnAListedFileNoSetChecks(@TempDir Path dir) throws Exception {
        Path outside = Paths.get(CASES + "probe/q04-minus-space-literal.rosetta").toAbsolutePath();
        Path list = dir.resolve("expected.txt");
        Files.writeString(list, outside + "\txtext-rejects\tlisted, but in no set of this run\n");
        String report = run(1, "--strict", "--expected", list.toString(), "--set", "positive=accept:" + CASES + "positive");
        assertTrue(report.contains("not checked in this run (--strict)"), report);
    }

    @Test
    void optionWithoutValueIsAUsageError() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> Equivalence.run(new String[] {"--set"}, System.out));
        assertEquals("usage: --set needs a value", e.getMessage());
    }

    @Test
    void failsOnASetWithoutPathOrFiles(@TempDir Path dir) throws Exception {
        assertTrue(run(1, "--set", "x=").contains("has no path"));
        assertTrue(run(1, "--set", "y=" + dir).contains("has no files"));
        assertTrue(run(1).contains("no --set given"));
    }

    private static String run(int expectedExitCode, String... args) throws Exception {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int rc;
        try (PrintStream out = new PrintStream(buffer, true, StandardCharsets.UTF_8)) {
            rc = Equivalence.run(args, out);
        }
        String report = buffer.toString(StandardCharsets.UTF_8);
        System.out.println(report);
        assertEquals(expectedExitCode, rc, report);
        return report;
    }
}
