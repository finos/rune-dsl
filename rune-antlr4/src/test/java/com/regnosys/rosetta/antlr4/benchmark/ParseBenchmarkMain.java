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

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.openjdk.jmh.results.format.ResultFormatType;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.options.ChainedOptionsBuilder;
import org.openjdk.jmh.runner.options.CommandLineOptionException;
import org.openjdk.jmh.runner.options.CommandLineOptions;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;
import org.openjdk.jmh.runner.options.TimeValue;

/**
 * Runs {@link ParseBenchmark}, or the methods an include regex given on the command line names. The input sets are {@code repository} when no corpus folder is given, otherwise
 * every sub-folder of the corpus folder ({@code -Drune.antlr4.benchmark.corpus=<folder>}) and {@code all}.
 *
 * <p>Default settings: 2 forks, 3 warm-up iterations of 10 s, 5 measured iterations of 10 s, each fork with
 * {@code -Xss64m -Xms4g -Xmx4g}; results also written as JSON to {@code target/parse-benchmark.json}. Any JMH
 * command-line option given as an argument (for example {@code -f 1 -wi 1 -i 1}) replaces the default.
 */
public final class ParseBenchmarkMain {

    private ParseBenchmarkMain() {
    }

    public static void main(String[] args) throws Exception {
        new Runner(options(args)).run();
    }

    /**
     * The run's options from the command line. ParseBenchmark is the include only when the command line gives none,
     * so that an include regex (for example {@code ParseBenchmark\.antlr4$}) runs only the methods it names.
     */
    static Options options(String[] args) throws CommandLineOptionException {
        CommandLineOptions cli = new CommandLineOptions(args);
        Path corpus = BenchmarkInputs.corpus();
        ChainedOptionsBuilder builder = new OptionsBuilder().parent(cli);
        if (cli.getIncludes().isEmpty()) {
            builder = builder.include(ParseBenchmark.class.getName());
        }
        return builder
                .param("set", cli.getParameter("set").orElse(sets(corpus)).toArray(new String[0]))
                .forks(cli.getForkCount().orElse(2))
                .warmupIterations(cli.getWarmupIterations().orElse(3))
                .warmupTime(cli.getWarmupTime().orElse(TimeValue.seconds(10)))
                .measurementIterations(cli.getMeasurementIterations().orElse(5))
                .measurementTime(cli.getMeasurementTime().orElse(TimeValue.seconds(10)))
                .jvmArgsAppend(forkArgs(corpus))
                .resultFormat(cli.getResultFormat().orElse(ResultFormatType.JSON))
                .result(cli.getResult().orElse("target/parse-benchmark.json"))
                .build();
    }

    /** The input sets: {@code repository} without a corpus, else every corpus sub-folder and {@code all}. */
    static List<String> sets(Path corpus) {
        if (corpus == null) {
            return List.of(BenchmarkInputs.REPOSITORY);
        }
        List<String> sets = new ArrayList<>(BenchmarkInputs.setNames(corpus));
        sets.add(BenchmarkInputs.ALL);
        return sets;
    }

    /** The forked JVMs' options: a deep stack (deep expressions recurse in both parsers), a fixed heap, the corpus. */
    static String[] forkArgs(Path corpus) {
        if (corpus == null) {
            return new String[] {"-Xss64m", "-Xms4g", "-Xmx4g"};
        }
        return new String[] {"-Xss64m", "-Xms4g", "-Xmx4g", "-D" + BenchmarkInputs.CORPUS_PROPERTY + "=" + corpus};
    }
}
