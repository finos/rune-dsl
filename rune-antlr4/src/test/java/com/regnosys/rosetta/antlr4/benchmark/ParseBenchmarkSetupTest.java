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

package com.regnosys.rosetta.antlr4.benchmark;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openjdk.jmh.infra.Blackhole;

import com.regnosys.rosetta.antlr4.example.FunctionBreakdown;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A fast check of {@link ParseBenchmark}'s set-up (it does not time anything): every file of a set is loaded, both
 * parsers see the same rejected files, the walk and the index agree in both modes, the index is breakdown.py's, and
 * {@code xtextLink} links across files. The working directory is this module's folder.
 */
class ParseBenchmarkSetupTest {

    private static final Path MODULE = Path.of("").toAbsolutePath();

    @Test
    void repositorySetLoadsEveryFileAndBothParsersRejectTheSame() throws IOException {
        long expected;
        try (Stream<Path> s = Files.walk(MODULE.getParent())) {
            expected = s.filter(p -> p.toString().endsWith(".rosetta"))
                    .filter(p -> !p.startsWith(MODULE))
                    .filter(p -> !inSkippedFolder(MODULE.getParent().relativize(p)))
                    .count();
        }
        List<String> texts = BenchmarkInputs.load(BenchmarkInputs.REPOSITORY, null, MODULE);
        List<String> names = BenchmarkInputs.names(BenchmarkInputs.REPOSITORY, null, MODULE);
        assertTrue(expected > 0);
        assertEquals(expected, texts.size());
        assertEquals(expected, names.size());

        ParseBenchmark.Xtext xtext = new ParseBenchmark.Xtext();
        xtext.createParser();
        int rejected = ParseBenchmark.parseWithXtext(xtext.parser, texts);
        assertEquals(rejected, ParseBenchmark.parseWithAntlr4(texts));
        assertEquals(rejected, ParseBenchmark.parseWithAntlr4TwoStage(texts));

        ParseBenchmark.Walked walkedDefault = ParseBenchmark.walk(texts, false);
        ParseBenchmark.Walked walkedTwoStage = ParseBenchmark.walk(texts, true);
        assertTrue(walkedDefault.nodes() > 0);
        assertEquals(walkedDefault, walkedTwoStage);
        assertEquals(rejected, walkedDefault.rejected());

        Map<String, Object> indexDefault = ParseBenchmark.index(names, texts, false);
        Map<String, Object> indexTwoStage = ParseBenchmark.index(names, texts, true);
        assertEquals(indexDefault, indexTwoStage);
        assertEquals(rejected, ((List<?>) indexDefault.get("skipped")).size());
    }

    private static boolean inSkippedFolder(Path relative) {
        for (Path part : relative) {
            if (List.of("target", "node_modules", ".git").contains(part.toString())) {
                return true;
            }
        }
        return false;
    }

    @Test
    void theBenchmarkIndexOfTheFixtureIsBreakdownPys(@TempDir Path corpus) throws IOException {
        Path fixture = MODULE.resolve("examples/function-breakdown/fixture");
        Files.createDirectories(corpus.resolve("a"));
        Files.copy(fixture.resolve("trade.rosetta"), corpus.resolve("a/trade.rosetta"));
        String expected = Files.readString(fixture.resolve("index.json"), StandardCharsets.UTF_8);
        List<String> texts = BenchmarkInputs.load("a", corpus, MODULE);
        List<String> names = BenchmarkInputs.names("a", corpus, MODULE);
        assertEquals(List.of("trade.rosetta"), names);
        assertEquals(expected, FunctionBreakdown.json(ParseBenchmark.index(names, texts, true)) + "\n");
        assertEquals(expected, FunctionBreakdown.json(ParseBenchmark.index(names, texts, false)) + "\n");
    }

    @Test
    void xtextLinkLinksAcrossFilesAndEqualsItselfAfterTheTearDown(@TempDir Path corpus) throws IOException {
        Files.createDirectories(corpus.resolve("linked"));
        Files.createDirectories(corpus.resolve("missing"));
        String defined = "namespace test.link\n\ntype Foo:\n    x int (1..1)\n";
        Files.writeString(corpus.resolve("linked/a.rosetta"), defined);
        Files.writeString(corpus.resolve("linked/b.rosetta"), "namespace test.link\n\ntype Bar:\n    foo Foo (1..1)\n");
        Files.writeString(corpus.resolve("missing/a.rosetta"), defined);
        Files.writeString(corpus.resolve("missing/b.rosetta"), "namespace test.link\n\ntype Bar:\n    foo Baz (1..1)\n");

        assertEquals(List.of(0, 0, 0, 0), linkTwice("linked", corpus));
        assertEquals(List.of(1, 1, 1, 1), linkTwice("missing", corpus));
    }

    /** Files with errors and unresolved references of two xtextLink operations, the tear-down between them. */
    private static List<Integer> linkTwice(String set, Path corpus) {
        ParseBenchmark.Inputs in = new ParseBenchmark.Inputs();
        in.set = set;
        in.texts = BenchmarkInputs.load(set, corpus, MODULE);
        in.names = BenchmarkInputs.names(set, corpus, MODULE);
        ParseBenchmark.Linking l = new ParseBenchmark.Linking();
        l.setUp(in);
        Blackhole bh = new Blackhole(
                "Today's password is swordfish. I understand instantiating Blackholes directly is dangerous.");
        ParseBenchmark benchmark = new ParseBenchmark();
        benchmark.xtextLink(in, l, bh);
        int firstErrors = in.rejected;
        int firstUnresolved = ParseBenchmark.unresolved(l.last);
        l.clear();
        benchmark.xtextLink(in, l, bh);
        int secondErrors = in.rejected;
        int secondUnresolved = ParseBenchmark.unresolved(l.last);
        l.clear();
        bh.evaporate("Yes, I am Stephen Hawking, and know a thing or two about black holes.");
        return List.of(firstErrors, firstUnresolved, secondErrors, secondUnresolved);
    }

    @Test
    void corpusSetsAreItsSubFoldersAndAllIsTheirUnion(@TempDir Path corpus) throws IOException {
        Files.createDirectories(corpus.resolve("b/nested"));
        Files.createDirectories(corpus.resolve("a"));
        Files.writeString(corpus.resolve("a/one.rosetta"), "namespace a\n");
        Files.writeString(corpus.resolve("b/nested/two.rosetta"), "namespace b\n");
        Files.writeString(corpus.resolve("b/ignored.txt"), "not a model\n");

        assertEquals(List.of("a", "b"), BenchmarkInputs.setNames(corpus));
        assertEquals(List.of("namespace a\n"), BenchmarkInputs.load("a", corpus, MODULE));
        assertEquals(List.of("namespace b\n"), BenchmarkInputs.load("b", corpus, MODULE));
        assertEquals(2, BenchmarkInputs.load(BenchmarkInputs.ALL, corpus, MODULE).size());
        assertEquals(List.of("one.rosetta"), BenchmarkInputs.names("a", corpus, MODULE));
        assertEquals(List.of("nested/two.rosetta"), BenchmarkInputs.names("b", corpus, MODULE));
        assertEquals(List.of("a/one.rosetta", "b/nested/two.rosetta"),
                BenchmarkInputs.names(BenchmarkInputs.ALL, corpus, MODULE));
        assertEquals(1, ParseBenchmark.parseWithAntlr4(List.of("namespace a\n", "namespace")));
        assertEquals(1, ParseBenchmark.parseWithAntlr4TwoStage(List.of("namespace a\n", "namespace")));
    }

    @Test
    void unknownOrEmptySetsFail(@TempDir Path corpus) throws IOException {
        Files.createDirectories(corpus.resolve("empty"));
        assertThrows(IllegalArgumentException.class, () -> BenchmarkInputs.load("missing", corpus, MODULE));
        assertThrows(IllegalArgumentException.class, () -> BenchmarkInputs.load("empty", corpus, MODULE));
        assertThrows(IllegalArgumentException.class, () -> BenchmarkInputs.load("a", null, MODULE));
    }

    @Test
    void anIncludeRegexReplacesTheDefaultInclude() throws Exception {
        String regex = "ParseBenchmark\\.antlr4$";
        assertEquals(List.of(regex), ParseBenchmarkMain.options(new String[] {regex}).getIncludes());
        assertEquals(List.of(ParseBenchmark.class.getName()), ParseBenchmarkMain.options(new String[0]).getIncludes());
    }
}
