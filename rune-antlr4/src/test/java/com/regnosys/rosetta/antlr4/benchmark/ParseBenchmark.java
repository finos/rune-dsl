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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;

import org.antlr.v4.runtime.BailErrorStrategy;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.DefaultErrorStrategy;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
import org.antlr.v4.runtime.atn.PredictionMode;
import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.antlr.v4.runtime.tree.ErrorNode;
import org.antlr.v4.runtime.tree.ParseTreeListener;
import org.antlr.v4.runtime.tree.ParseTreeWalker;
import org.antlr.v4.runtime.tree.TerminalNode;
import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.resource.ResourceSet;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.xtext.parser.IParser;
import org.eclipse.xtext.resource.XtextResource;
import org.eclipse.xtext.resource.XtextResourceSet;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;
import org.openjdk.jmh.infra.BenchmarkParams;
import org.openjdk.jmh.infra.Blackhole;

import com.google.inject.Injector;
import com.regnosys.rosetta.RosettaStandaloneSetup;
import com.regnosys.rosetta.antlr4.RosettaLexer;
import com.regnosys.rosetta.antlr4.RosettaParser;
import com.regnosys.rosetta.antlr4.example.FunctionBreakdown;
import com.regnosys.rosetta.cache.RequestScopedCacheManager;

import jakarta.inject.Provider;

/**
 * Parse, walk, index and link times of the Xtext parser and of the ANTLR4 parser over the same files.
 *
 * <p>One operation handles every file of the input set once, from a string already in memory. What each method
 * times:
 * <ul>
 *   <li>{@code xtext}: {@code IParser.parse} of each file (node model and EMF objects, value conversion; no
 *       linking, no validation), the parse the equivalence check uses;</li>
 *   <li>{@code antlr4} and {@code antlr4TwoStage}: a new lexer, token stream and parser per file and
 *       {@code rosettaModel()}, building the parse tree. {@code antlr4} uses the default prediction mode (full LL,
 *       as the equivalence check parses); {@code antlr4TwoStage} uses SLL prediction with an error strategy that
 *       stops at the first error, and parses a file that fails again in the default mode (ANTLR4 documents that a
 *       successful SLL parse gives the same tree as the default mode);</li>
 *   <li>{@code antlr4Walk} and {@code antlr4TwoStageWalk}: the parse, then a walk of every tree with a listener
 *       that counts the rule nodes;</li>
 *   <li>{@code antlr4Index} and {@code antlr4TwoStageIndex}: the parse, then the function breakdown index of
 *       examples/function-breakdown ({@link FunctionBreakdown}) over every file without syntax errors, entries and
 *       readBy built in memory (no JSON);</li>
 *   <li>{@code xtextLink}: a new {@link XtextResourceSet} (no index, as rune-lang's {@code ModelLoaderImpl} uses);
 *       the two built-in models and every file of the set loaded into it from memory, each load running
 *       {@code XtextResource.doLoad}: {@code IParser.parse}, then the lazy linker's proxy for each
 *       cross-reference ({@code LazyLinkingResource}), and the derived state of {@code RosettaDerivedStateComputer}
 *       ({@code DerivedStateAwareResource}); then {@code EcoreUtil.resolveAll}, which links every cross-reference
 *       across the files. No validation. The caches the language server clears per request are cleared between
 *       operations (not timed).</li>
 * </ul>
 * Not timed: reading the files, creating the Xtext injector, writing JSON. Each method returns or consumes its
 * result so that nothing is optimised away. The number of rejected files (syntax errors; for {@code xtextLink}, files
 * with errors after linking) is printed at the end of each fork. Run it with {@link ParseBenchmarkMain}; see the
 * module README.
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
public class ParseBenchmark {

    /** The files of one input set, read into memory before any timing. */
    @State(Scope.Benchmark)
    public static class Inputs {
        @Param(BenchmarkInputs.REPOSITORY)
        public String set;

        public List<String> texts;

        /** Each file's path relative to the set's root, in the order of {@link #texts}. */
        public List<String> names;

        /** The number of rejected files the last operation returned. */
        public int rejected = -1;

        @Setup(Level.Trial)
        public void load() {
            texts = BenchmarkInputs.load(set, BenchmarkInputs.corpus(), Path.of(""));
            names = BenchmarkInputs.names(set, BenchmarkInputs.corpus(), Path.of(""));
            System.out.printf("%ninput set %s: %d files, %d characters%n", set, texts.size(),
                    texts.stream().mapToLong(String::length).sum());
        }

        @TearDown(Level.Trial)
        public void report(BenchmarkParams params) {
            System.out.printf("%n%s set %s: %d files, %d rejected%n", params.getBenchmark(), set, texts.size(), rejected);
        }
    }

    /** The Xtext parser, from the injector Rune's stand-alone set-up creates (not timed). */
    @State(Scope.Benchmark)
    public static class Xtext {
        public IParser parser;

        @Setup(Level.Trial)
        public void createParser() {
            parser = new RosettaStandaloneSetup().createInjectorAndDoEMFRegistration().getInstance(IParser.class);
        }
    }

    /** What {@code xtextLink} needs, made before any timing: the injector, the built-ins and the files as bytes. */
    @State(Scope.Benchmark)
    public static class Linking {
        public Injector injector;
        public Provider<XtextResourceSet> resourceSets;
        public byte[] basicTypes;
        public byte[] annotations;
        public List<byte[]> contents;

        /** The resource set of the last operation, dropped after each operation. */
        public XtextResourceSet last;

        @Setup(Level.Trial)
        public void setUp(Inputs in) {
            injector = new RosettaStandaloneSetup().createInjectorAndDoEMFRegistration();
            resourceSets = injector.getProvider(XtextResourceSet.class);
            basicTypes = builtin("basictypes.rosetta");
            annotations = builtin("annotations.rosetta");
            contents = new ArrayList<>(in.texts.size());
            for (String text : in.texts) {
                contents.add(text.getBytes(StandardCharsets.UTF_8));
            }
        }

        /** Drops the resource set and clears the caches the language server clears per request (not timed). */
        @TearDown(Level.Invocation)
        public void clear() {
            last = null;
            injector.getInstance(RequestScopedCacheManager.class).clearAll();
        }

        /** One more link of the set (not timed): files with errors, unresolved references, used heap after GC. */
        @TearDown(Level.Trial)
        public void report(Inputs in) {
            XtextResourceSet rs = link(this, in.names);
            int errors = withErrors(rs);
            int unresolved = unresolved(rs);
            rs = null;
            clear();
            System.out.printf("%nxtextLink set %s: %d files, %d with errors, %d unresolved references, "
                    + "used heap after GC %d bytes%n", in.set, in.texts.size(), errors, unresolved, usedHeapAfterGc());
        }

        private static byte[] builtin(String name) {
            try (InputStream s = ParseBenchmark.class.getClassLoader().getResourceAsStream("model/" + name)) {
                if (s == null) {
                    throw new IllegalStateException("built-in model not on the classpath: model/" + name);
                }
                return s.readAllBytes();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    @Benchmark
    public int xtext(Inputs in, Xtext x) {
        in.rejected = parseWithXtext(x.parser, in.texts);
        return in.rejected;
    }

    @Benchmark
    public int antlr4(Inputs in) {
        in.rejected = parseWithAntlr4(in.texts);
        return in.rejected;
    }

    @Benchmark
    public int antlr4TwoStage(Inputs in) {
        in.rejected = parseWithAntlr4TwoStage(in.texts);
        return in.rejected;
    }

    @Benchmark
    public void antlr4Walk(Inputs in, Blackhole bh) {
        Walked w = walk(in.texts, false);
        in.rejected = w.rejected();
        bh.consume(w.nodes());
    }

    @Benchmark
    public void antlr4TwoStageWalk(Inputs in, Blackhole bh) {
        Walked w = walk(in.texts, true);
        in.rejected = w.rejected();
        bh.consume(w.nodes());
    }

    @Benchmark
    public void antlr4Index(Inputs in, Blackhole bh) {
        Map<String, Object> index = index(in.names, in.texts, false);
        in.rejected = ((List<?>) index.get("skipped")).size();
        bh.consume(index);
    }

    @Benchmark
    public void antlr4TwoStageIndex(Inputs in, Blackhole bh) {
        Map<String, Object> index = index(in.names, in.texts, true);
        in.rejected = ((List<?>) index.get("skipped")).size();
        bh.consume(index);
    }

    @Benchmark
    public void xtextLink(Inputs in, Linking l, Blackhole bh) {
        l.last = link(l, in.names);
        in.rejected = withErrors(l.last);
        bh.consume(l.last);
    }

    /** Parses every text with Xtext; returns the number with syntax errors. */
    public static int parseWithXtext(IParser parser, List<String> texts) {
        int rejected = 0;
        for (String text : texts) {
            if (parser.parse(new StringReader(text)).hasSyntaxErrors()) {
                rejected++;
            }
        }
        return rejected;
    }

    /** Parses every text with ANTLR4; returns the number with syntax errors. */
    public static int parseWithAntlr4(List<String> texts) {
        int rejected = 0;
        for (String text : texts) {
            ErrorCount errors = new ErrorCount();
            parseDefault(text, errors);
            if (errors.count > 0) {
                rejected++;
            }
        }
        return rejected;
    }

    /** Parses every text with ANTLR4 in two stages ({@link #parseTwoStage}); returns the number with syntax errors. */
    public static int parseWithAntlr4TwoStage(List<String> texts) {
        int rejected = 0;
        for (String text : texts) {
            ErrorCount errors = new ErrorCount();
            parseTwoStage(text, errors);
            if (errors.count > 0) {
                rejected++;
            }
        }
        return rejected;
    }

    /** Parses one text in the default prediction mode; lexer and parser errors go to {@code errors}. */
    static ParserRuleContext parseDefault(String text, ErrorCount errors) {
        RosettaLexer lexer = new RosettaLexer(CharStreams.fromString(text));
        lexer.removeErrorListeners();
        lexer.addErrorListener(errors);
        RosettaParser parser = new RosettaParser(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(errors);
        return parser.rosettaModel();
    }

    /**
     * Parses one text in two stages: SLL prediction with an error strategy that stops at the first error; on an
     * error, the default prediction mode and error strategy again. Lexer and parser errors go to {@code errors}.
     */
    static ParserRuleContext parseTwoStage(String text, ErrorCount errors) {
        RosettaLexer lexer = new RosettaLexer(CharStreams.fromString(text));
        lexer.removeErrorListeners();
        lexer.addErrorListener(errors);
        CommonTokenStream tokens = new CommonTokenStream(lexer);
        RosettaParser parser = new RosettaParser(tokens);
        parser.removeErrorListeners();
        parser.getInterpreter().setPredictionMode(PredictionMode.SLL);
        parser.setErrorHandler(new BailErrorStrategy());
        try {
            return parser.rosettaModel();
        } catch (ParseCancellationException e) {
            tokens.seek(0);
            parser.reset();
            parser.addErrorListener(errors);
            parser.getInterpreter().setPredictionMode(PredictionMode.LL);
            parser.setErrorHandler(new DefaultErrorStrategy());
            return parser.rosettaModel();
        }
    }

    /** The rule nodes walked over every tree and the number of files with syntax errors. */
    public record Walked(long nodes, int rejected) {
    }

    /** Parses every text (in two stages or the default mode) and walks every tree with {@link NodeCount}. */
    public static Walked walk(List<String> texts, boolean twoStage) {
        long nodes = 0;
        int rejected = 0;
        for (String text : texts) {
            ErrorCount errors = new ErrorCount();
            ParserRuleContext tree = twoStage ? parseTwoStage(text, errors) : parseDefault(text, errors);
            if (errors.count > 0) {
                rejected++;
            }
            NodeCount count = new NodeCount();
            ParseTreeWalker.DEFAULT.walk(count, tree);
            nodes += count.nodes;
        }
        return new Walked(nodes, rejected);
    }

    /**
     * Parses every text (in two stages or the default mode) and builds the function breakdown index, as breakdown.py
     * does: a file with syntax errors goes to {@code skipped} by name, every other file is added.
     */
    public static Map<String, Object> index(List<String> names, List<String> texts, boolean twoStage) {
        Map<String, Object> entries = new TreeMap<>();
        List<String> skipped = new ArrayList<>();
        for (int i = 0; i < texts.size(); i++) {
            ErrorCount errors = new ErrorCount();
            ParserRuleContext tree = twoStage ? parseTwoStage(texts.get(i), errors) : parseDefault(texts.get(i), errors);
            if (errors.count > 0) {
                skipped.add(names.get(i));
            } else {
                FunctionBreakdown.add(names.get(i), tree, entries);
            }
        }
        return FunctionBreakdown.index(texts.size(), skipped, entries);
    }

    /**
     * A new resource set holding the two built-ins (under the URIs RosettaBuiltinsService finds them by) and every
     * file, loaded from memory, then {@code EcoreUtil.resolveAll}.
     */
    static XtextResourceSet link(Linking l, List<String> names) {
        XtextResourceSet rs = l.resourceSets.get();
        load(rs, URI.createURI("classpath:/model/basictypes.rosetta"), l.basicTypes);
        load(rs, URI.createURI("classpath:/model/annotations.rosetta"), l.annotations);
        for (int i = 0; i < names.size(); i++) {
            load(rs, URI.createFileURI("/set/" + names.get(i)), l.contents.get(i));
        }
        EcoreUtil.resolveAll(rs);
        return rs;
    }

    private static void load(ResourceSet rs, URI uri, byte[] content) {
        Resource r = rs.createResource(uri);
        try {
            r.load(new ByteArrayInputStream(content), Map.of(XtextResource.OPTION_ENCODING, "UTF-8"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The number of resources with errors (syntax or linking) in the resource set. */
    static int withErrors(ResourceSet rs) {
        int n = 0;
        for (Resource r : rs.getResources()) {
            if (!r.getErrors().isEmpty()) {
                n++;
            }
        }
        return n;
    }

    /** The number of cross-references still unresolved in the resource set. */
    static int unresolved(ResourceSet rs) {
        return EcoreUtil.UnresolvedProxyCrossReferencer.find(rs).size();
    }

    /** Used heap after three full collections. */
    static long usedHeapAfterGc() {
        for (int i = 0; i < 3; i++) {
            System.gc();
        }
        Runtime r = Runtime.getRuntime();
        return r.totalMemory() - r.freeMemory();
    }

    /** Counts rule nodes: one for each rule entered. */
    static final class NodeCount implements ParseTreeListener {
        long nodes;

        @Override
        public void enterEveryRule(ParserRuleContext ctx) {
            nodes++;
        }

        @Override
        public void exitEveryRule(ParserRuleContext ctx) {
        }

        @Override
        public void visitTerminal(TerminalNode node) {
        }

        @Override
        public void visitErrorNode(ErrorNode node) {
        }
    }

    /** Counts syntax errors instead of printing them (ANTLR4's default listener prints to the console). */
    static final class ErrorCount extends BaseErrorListener {
        int count;

        @Override
        public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line, int column, String msg,
                RecognitionException e) {
            count++;
        }
    }
}
