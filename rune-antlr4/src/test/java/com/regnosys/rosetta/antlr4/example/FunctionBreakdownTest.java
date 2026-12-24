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

package com.regnosys.rosetta.antlr4.example;

import com.regnosys.rosetta.antlr4.RosettaLexer;
import com.regnosys.rosetta.antlr4.RosettaParser;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The function breakdown of examples/function-breakdown in Java ({@link FunctionBreakdown}): for the fixture its
 * index must be exactly examples/function-breakdown/fixture/index.json, as breakdown.py writes it.
 */
class FunctionBreakdownTest {

    private static final Path FIXTURE = Path.of("examples/function-breakdown/fixture");

    @Test
    void theIndexOfTheFixtureIsExact() throws IOException {
        String expected = Files.readString(FIXTURE.resolve("index.json"), StandardCharsets.UTF_8);
        RosettaParser parser = new RosettaParser(new CommonTokenStream(new RosettaLexer(
                CharStreams.fromPath(FIXTURE.resolve("trade.rosetta")))));
        Map<String, Object> entries = new TreeMap<>();
        FunctionBreakdown.add("trade.rosetta", parser.rosettaModel(), entries);
        assertEquals(expected, FunctionBreakdown.json(FunctionBreakdown.index(1, List.of(), entries)) + "\n");
    }
}
