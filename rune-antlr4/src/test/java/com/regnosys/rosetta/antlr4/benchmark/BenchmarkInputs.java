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
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * The input sets of {@link ParseBenchmark}, read into memory as strings before anything is timed.
 *
 * <p>Set names:
 * <ul>
 *   <li>{@code repository}: every {@code .rosetta} file of this repository outside {@code target/} folders and
 *       outside this module (the same files {@code EquivalenceTest} checks); needs no corpus;</li>
 *   <li>{@code <name>}: the {@code .rosetta} files under the sub-folder {@code <name>} of the corpus folder
 *       (for example one model project's sources);</li>
 *   <li>{@code all}: the files of every sub-folder of the corpus folder together.</li>
 * </ul>
 */
public final class BenchmarkInputs {

    /** System property naming the corpus folder (one sub-folder per input set); empty or unset: no corpus. */
    public static final String CORPUS_PROPERTY = "rune.antlr4.benchmark.corpus";

    public static final String REPOSITORY = "repository";
    public static final String ALL = "all";

    private BenchmarkInputs() {
    }

    /** The corpus folder from {@link #CORPUS_PROPERTY}, or {@code null} when none is given. */
    public static Path corpus() {
        String c = System.getProperty(CORPUS_PROPERTY, "").strip();
        return c.isEmpty() ? null : Path.of(c).toAbsolutePath().normalize();
    }

    /** The sub-folder names of the corpus folder, sorted: one input set each. */
    public static List<String> setNames(Path corpus) {
        try (Stream<Path> s = Files.list(corpus)) {
            return s.filter(Files::isDirectory).map(p -> p.getFileName().toString()).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * The contents of every file of the set, in path order.
     *
     * @param set the set name
     * @param corpus the corpus folder, or {@code null} for none
     * @param module this module's folder (the repository is its parent)
     */
    public static List<String> load(String set, Path corpus, Path module) {
        List<Path> files = files(set, corpus, module);
        if (files.isEmpty()) {
            throw new IllegalArgumentException("input set '" + set + "' has no .rosetta files");
        }
        List<String> texts = new ArrayList<>(files.size());
        for (Path f : files) {
            try {
                texts.add(Files.readString(f, StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return texts;
    }

    /**
     * Each file's path relative to the set's root (the set folder; the corpus folder for {@code all}; the repository
     * for {@code repository}), with forward slashes, in the order of {@link #load}.
     */
    public static List<String> names(String set, Path corpus, Path module) {
        Path root = REPOSITORY.equals(set) ? module.toAbsolutePath().normalize().getParent()
                : ALL.equals(set) ? corpus : corpus.resolve(set);
        List<String> names = new ArrayList<>();
        for (Path f : files(set, corpus, module)) {
            names.add(root.relativize(f).toString().replace('\\', '/'));
        }
        return names;
    }

    static List<Path> files(String set, Path corpus, Path module) {
        Path m = module.toAbsolutePath().normalize();
        if (REPOSITORY.equals(set)) {
            return rosettaFiles(m.getParent(), m);
        }
        if (corpus == null) {
            throw new IllegalArgumentException("input set '" + set + "' needs a corpus folder (-D" + CORPUS_PROPERTY + ")");
        }
        if (ALL.equals(set)) {
            List<Path> r = new ArrayList<>();
            for (String name : setNames(corpus)) {
                r.addAll(rosettaFiles(corpus.resolve(name), null));
            }
            return r;
        }
        Path dir = corpus.resolve(set);
        if (!Files.isDirectory(dir)) {
            throw new IllegalArgumentException("input set '" + set + "': no folder " + dir);
        }
        return rosettaFiles(dir, null);
    }

    private static List<Path> rosettaFiles(Path root, Path excluded) {
        try (Stream<Path> s = Files.walk(root)) {
            return s.filter(p -> p.getFileName().toString().endsWith(".rosetta") && Files.isRegularFile(p))
                    .filter(p -> excluded == null || !p.startsWith(excluded))
                    .filter(p -> !skipped(root.relativize(p)))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean skipped(Path relative) {
        for (Path part : relative) {
            String n = part.toString();
            if (n.equals("target") || n.equals("node_modules") || n.equals(".git")) {
                return true;
            }
        }
        return false;
    }
}
