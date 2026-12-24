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

import com.google.inject.Injector;
import com.regnosys.rosetta.RosettaStandaloneSetup;
import com.regnosys.rosetta.antlr4.RosettaLexer;
import com.regnosys.rosetta.antlr4.RosettaParser;
import org.antlr.v4.runtime.BailErrorStrategy;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.Vocabulary;
import org.antlr.v4.runtime.atn.PredictionMode;
import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.TerminalNode;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EStructuralFeature;
import org.eclipse.xtext.GrammarUtil;
import org.eclipse.xtext.IGrammarAccess;
import org.eclipse.xtext.nodemodel.ILeafNode;
import org.eclipse.xtext.nodemodel.INode;
import org.eclipse.xtext.nodemodel.util.NodeModelUtils;
import org.eclipse.xtext.parser.IParseResult;
import org.eclipse.xtext.parser.IParser;

import java.io.IOException;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Syntax equivalence check: the ANTLR4 grammar in rune-antlr4 against the Xtext parser of rune-lang.
 *
 * <p>For every input file: the Xtext parser's syntax errors (parse only; no linking, no validation; value-converter
 * failures count, as they do in Xtext) against the ANTLR4 lexer + parser errors. For files both accept, a structural
 * projection of each side's result (Xtext EMF model + node model, ANTLR4 parse tree) is compared item by item.
 *
 * <p>Args (paths are resolved against the working directory):
 * <ul>
 * <li>{@code --set name=[accept:|reject:|agree:]path} (repeatable, at least one): a folder walked for
 *     {@code *.rosetta} (skipping {@code target}, {@code node_modules}, {@code .git} and excluded folders) or a
 *     {@code .txt} file listing one path per line. {@code accept}: both parsers must accept every file;
 *     {@code reject}: both must reject every file, with ANTLR4's first error inside the lines of Xtext's first error node; {@code agree} (default):
 *     both must give the same verdict.</li>
 * <li>{@code --expected file}: known differences, one per line: {@code <path relative to the file> <tab>
 *     <xtext-rejects|antlr4-rejects|first-error-line> <tab> <reason>}. A listed file that is checked and no longer
 *     shows that difference fails. {@code first-error-line}: both reject, first errors on different lines.</li>
 * <li>{@code --exclude path}: a folder skipped when walking a folder that contains it.</li>
 * <li>{@code --keywords}: the two keyword sets must be equal.</li>
 * <li>{@code --list}: print every file's verdict, not only the notable ones.</li>
 * <li>{@code --strict}: a listed difference whose file no set checked is a failure, not a note.</li>
 * <li>{@code --shape}: for files both accept, also compare how every expression groups ({@link ExpressionShape}):
 *     Xtext's EMF model against the ANTLR4 parse tree of the default prediction mode, and against the tree of SLL
 *     mode when SLL parses the file. One {@code SHAPE} line per set.</li>
 * </ul>
 * Fails (exit code 1) on: no set, a set without a path or without files, a listed file that does not exist, any unexpected disagreement, any projection mismatch, any violated
 * set expectation, a listed difference that no longer occurs, different keyword sets, with {@code --shape} any expression
 * shape mismatch.
 */
public final class Equivalence {

    /** firstErrorLine..firstErrorEndLine: the lines of the node the first error is attached to (one line for ANTLR4). */
    record Result(List<String> errors, int firstErrorLine, int firstErrorEndLine, List<String> projection, Object tree) {
        boolean accepts() { return errors.isEmpty(); }
    }

    record Expected(String side, String reason) { }

    private Equivalence() { }

    public static void main(String[] args) throws Exception {
        System.exit(run(args, System.out));
    }

    /** Runs the check and prints its report; returns 0 when every check holds, 1 otherwise. */
    public static int run(String[] args, PrintStream out) throws Exception {
        boolean list = false, keywords = false, strict = false, shape = false;
        List<String[]> sets = new ArrayList<>();
        List<Path> excludes = new ArrayList<>();
        Map<Path, Expected> expected = new LinkedHashMap<>();
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--list" -> list = true;
                case "--keywords" -> keywords = true;
                case "--strict" -> strict = true;
                case "--shape" -> shape = true;
                case "--set" -> sets.add(value(args, i++).split("=", 2));
                case "--exclude" -> excludes.add(abs(Paths.get(value(args, i++))));
                case "--expected" -> expected.putAll(readExpected(abs(Paths.get(value(args, i++)))));
                default -> throw new IllegalArgumentException("unknown argument " + args[i]);
            }
        }
        List<String> failures = new ArrayList<>();
        if (sets.isEmpty()) failures.add("no --set given");
        for (Path p : expected.keySet()) {
            if (!Files.isRegularFile(p)) failures.add("listed difference names a file that does not exist: " + p);
        }

        Injector inj = new RosettaStandaloneSetup().createInjectorAndDoEMFRegistration();
        IParser xtext = inj.getInstance(IParser.class);
        if (keywords && !compareKeywords(inj.getInstance(IGrammarAccess.class), out)) failures.add("keyword sets differ");

        Set<Path> expectedSeen = new HashSet<>();
        int[] total = new int[7];
        long[] shapeTotal = new long[6];
        for (String[] set : sets) {
            String name = set[0], spec = set.length > 1 ? set[1] : "", expectation = "agree";
            for (String e : List.of("accept", "reject", "agree")) {
                if (spec.startsWith(e + ":")) { expectation = e; spec = spec.substring(e.length() + 1); }
            }
            if (spec.isBlank()) {
                failures.add("set " + name + " has no path");
                continue;
            }
            List<Path> files = inputs(abs(Paths.get(spec)), excludes);
            if (files.isEmpty()) failures.add("set " + name + " has no files (" + spec + ")");
            int both = 0, none = 0, xOnly = 0, aOnly = 0, projMismatch = 0, known = 0, lineDiff = 0;
            long[] shapeCount = new long[6]; // files, top-level expressions, expression nodes, mismatches, SLL files, SLL mismatches
            List<String> report = new ArrayList<>();
            for (Path f : files) {
                String text = Files.readString(f, StandardCharsets.UTF_8);
                Result x = xtext(xtext, text);
                Result a = antlr(text);
                Expected exp = expected.get(f);
                if (exp != null) expectedSeen.add(f);
                String verdict;
                boolean notable = false;
                if (x.accepts() != a.accepts()) {
                    String side = x.accepts() ? "antlr4-rejects" : "xtext-rejects";
                    if (x.accepts()) aOnly++; else xOnly++;
                    String detail = side + " | xtext: " + (x.accepts() ? "accepts" : x.errors().get(0))
                            + " | antlr4: " + (a.accepts() ? "accepts" : a.errors().get(0));
                    if (exp != null && exp.side().equals(side)) {
                        known++;
                        verdict = "EXPECTED-DIFFERENCE " + detail;
                    } else {
                        verdict = "DISAGREE " + detail;
                        failures.add(name + ": disagreement " + f);
                    }
                    notable = true;
                } else {
                    boolean lineListed = exp != null && exp.side().equals("first-error-line");
                    if (exp != null && !lineListed) failures.add(name + ": listed difference no longer occurs (" + exp.side() + ") " + f);
                    if (x.accepts()) {
                        both++;
                        String diff = firstDifference(x.projection(), a.projection());
                        String shapeDiff = shape ? shape(text, x, a, shapeCount) : null;
                        if (shapeDiff != null) {
                            failures.add(name + ": expression shape mismatch " + f);
                            report.add("  SHAPE-MISMATCH " + shapeDiff + " | " + f);
                        }
                        if (diff == null) {
                            verdict = "BOTH-ACCEPT";
                        } else {
                            projMismatch++;
                            verdict = "BOTH-ACCEPT PROJECTION-MISMATCH " + diff;
                            failures.add(name + ": projection mismatch " + f);
                            notable = true;
                        }
                    } else {
                        none++;
                        // same place: ANTLR4's first error line lies within the lines of Xtext's first error node
                        boolean sameLine = a.firstErrorLine() >= x.firstErrorLine() && a.firstErrorLine() <= x.firstErrorEndLine();
                        if (!sameLine) lineDiff++;
                        verdict = "BOTH-REJECT" + (sameLine ? "" : " FIRST-ERROR-LINE-DIFFERS")
                                + " | xtext: " + x.errors().get(0) + " | antlr4: " + a.errors().get(0);
                        if (lineListed) {
                            if (sameLine) failures.add(name + ": listed difference no longer occurs (first-error-line) " + f);
                            else known++;
                            notable = true;
                        } else if (!sameLine && expectation.equals("reject")) {
                            failures.add(name + ": first errors on different lines " + f);
                            notable = true;
                        }
                    }
                }
                if (expectation.equals("accept") && !(x.accepts() && a.accepts())) {
                    failures.add(name + ": expected both to accept " + f);
                    notable = true;
                }
                if (expectation.equals("reject") && (x.accepts() || a.accepts())) {
                    failures.add(name + ": expected both to reject " + f);
                    notable = true;
                }
                if (list || notable) report.add("  " + verdict + " | " + f);
            }
            out.printf("SET %s [%s] (%s): files %d | both accept %d | both reject %d (first-error line differs %d) | disagree %d (xtext-only reject %d, antlr4-only reject %d) | listed differences seen %d | projection mismatches %d of %d both-accept%n",
                    name, expectation, spec, files.size(), both, none, lineDiff, xOnly + aOnly, xOnly, aOnly, known, projMismatch, both);
            if (shape) {
                out.printf("SHAPE %s: files %d | top-level expressions %d | expression nodes %d | mismatches %d | SLL trees: files %d, mismatches %d%n",
                        name, shapeCount[0], shapeCount[1], shapeCount[2], shapeCount[3], shapeCount[4], shapeCount[5]);
                for (int k = 0; k < 6; k++) shapeTotal[k] += shapeCount[k];
            }
            report.forEach(out::println);
            total[0] += files.size(); total[1] += both; total[2] += none; total[3] += xOnly + aOnly;
            total[4] += known; total[5] += projMismatch; total[6] += lineDiff;
        }
        for (Map.Entry<Path, Expected> e : expected.entrySet()) {
            if (!expectedSeen.contains(e.getKey())) {
                out.println("NOTE: listed difference not checked in this run: " + e.getKey());
                if (strict) failures.add("listed difference not checked in this run (--strict): " + e.getKey());
            }
        }
        out.printf("TOTAL: files %d | both accept %d | both reject %d (first-error line differs %d) | disagree %d | listed differences seen %d | projection mismatches %d%n",
                total[0], total[1], total[2], total[6], total[3], total[4], total[5]);
        if (shape) {
            out.printf("SHAPE TOTAL: files %d | top-level expressions %d | expression nodes %d | mismatches %d | SLL trees: files %d, mismatches %d%n",
                    shapeTotal[0], shapeTotal[1], shapeTotal[2], shapeTotal[3], shapeTotal[4], shapeTotal[5]);
        }
        failures.forEach(f -> out.println("FAILURE: " + f));
        out.println(failures.isEmpty() ? "RESULT: PASS" : "RESULT: FAIL (" + failures.size() + " failures)");
        return failures.isEmpty() ? 0 : 1;
    }

    /**
     * Compares the expression shape of a file both parsers accept: the default-mode tree, then the SLL tree when SLL
     * parses the file. Adds to the counts; returns the first difference, or null.
     */
    static String shape(String text, Result x, Result a, long[] count) {
        ExpressionShape.Shape s = ExpressionShape.compare(text, (EObject) x.tree(), (ParseTree) a.tree());
        count[0]++;
        count[1] += s.forms(true).size();
        count[2] += s.xtext().size();
        String diff = s.same() ? null : "default mode: " + s.firstDifference();
        if (diff != null) count[3]++;
        ParseTree sll = sll(text);
        if (sll != null) {
            count[4]++;
            ExpressionShape.Shape t = ExpressionShape.compare(text, (EObject) x.tree(), sll);
            if (!t.same()) {
                count[5]++;
                if (diff == null) diff = "SLL mode: " + t.firstDifference();
            }
        }
        return diff;
    }

    /** The parse tree in SLL mode, stopping at the first error; null when SLL does not parse the text. */
    static ParseTree sll(String text) {
        RosettaLexer lexer = new RosettaLexer(CharStreams.fromString(text));
        lexer.removeErrorListeners();
        RosettaParser parser = new RosettaParser(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.getInterpreter().setPredictionMode(PredictionMode.SLL);
        parser.setErrorHandler(new BailErrorStrategy());
        try {
            return parser.rosettaModel();
        } catch (ParseCancellationException e) {
            return null;
        }
    }

    /** The value after option args[i]; a usage error when the option is the last argument. */
    static String value(String[] args, int i) {
        if (i + 1 >= args.length) throw new IllegalArgumentException("usage: " + args[i] + " needs a value");
        return args[i + 1];
    }

    static Path abs(Path p) { return p.toAbsolutePath().normalize(); }

    static Map<Path, Expected> readExpected(Path file) throws IOException {
        Map<Path, Expected> r = new LinkedHashMap<>();
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] cols = line.split("\t");
            if (cols.length < 3 || !List.of("xtext-rejects", "antlr4-rejects", "first-error-line").contains(cols[1]))
                throw new IllegalArgumentException("bad line in " + file + ": " + line);
            r.put(abs(file.getParent().resolve(cols[0])), new Expected(cols[1], cols[2]));
        }
        return r;
    }

    static List<Path> inputs(Path p, List<Path> excludes) throws IOException {
        if (p.toString().endsWith(".txt")) {
            List<Path> r = new ArrayList<>();
            for (String s : Files.readAllLines(p, StandardCharsets.UTF_8)) {
                s = s.strip();
                if (!s.isEmpty() && !s.startsWith("#")) r.add(abs(p.getParent().resolve(s)));
            }
            return r;
        }
        if (!Files.isDirectory(p)) return List.of();
        List<Path> r = new ArrayList<>();
        Files.walkFileTree(p, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes attrs) {
                if (d.equals(p)) return FileVisitResult.CONTINUE;
                String n = d.getFileName().toString();
                boolean excluded = excludes.stream().anyMatch(e -> d.equals(e) && !p.startsWith(e));
                return excluded || n.equals("target") || n.equals("node_modules") || n.equals(".git")
                        ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path f, BasicFileAttributes attrs) {
                if (f.toString().endsWith(".rosetta")) r.add(abs(f));
                return FileVisitResult.CONTINUE;
            }
        });
        r.sort(null);
        return r;
    }

    // ------------------------------------------------------------------------------------------------ keywords

    static boolean compareKeywords(IGrammarAccess ga, PrintStream out) {
        TreeSet<String> x = new TreeSet<>(GrammarUtil.getAllKeywords(ga.getGrammar()));
        TreeSet<String> a = new TreeSet<>();
        Vocabulary v = RosettaLexer.VOCABULARY;
        for (int t = 1; t <= v.getMaxTokenType(); t++) {
            String lit = v.getLiteralName(t);
            if (lit != null) a.add(lit.substring(1, lit.length() - 1).replace("\\'", "'"));
        }
        TreeSet<String> xOnly = new TreeSet<>(x); xOnly.removeAll(a);
        TreeSet<String> aOnly = new TreeSet<>(a); aOnly.removeAll(x);
        out.printf("KEYWORDS: xtext %d | antlr4 %d | xtext-only %d %s | antlr4-only %d %s%n",
                x.size(), a.size(), xOnly.size(), xOnly, aOnly.size(), aOnly);
        return xOnly.isEmpty() && aOnly.isEmpty();
    }

    // ------------------------------------------------------------------------------------------------ Xtext side

    static Result xtext(IParser parser, String text) {
        IParseResult r = parser.parse(new StringReader(text));
        List<String> errors = new ArrayList<>();
        int first = -1, firstEnd = -1;
        for (INode n : r.getSyntaxErrors()) {
            if (first < 0) { first = n.getStartLine(); firstEnd = n.getEndLine(); }
            errors.add("line " + n.getStartLine() + ": " + n.getSyntaxErrorMessage().getMessage());
        }
        List<String> proj = new ArrayList<>();
        if (errors.isEmpty()) projectXtext(r.getRootASTElement(), proj);
        return new Result(errors, first, firstEnd, proj, r.getRootASTElement());
    }

    static Object get(EObject o, String feature) {
        EStructuralFeature f = o.eClass().getEStructuralFeature(feature);
        // derived / transient features are computed, not parsed (e.g. the implicit condition of a choice)
        return f == null || f.isDerived() || f.isTransient() ? null : o.eGet(f, false);
    }

    @SuppressWarnings("unchecked")
    static List<EObject> many(EObject o, String feature) {
        Object v = get(o, feature);
        if (v == null) return List.of();
        // only objects the parser created: synthetic objects (e.g. the implicit condition of a choice) have no node
        return ((Collection<EObject>) v).stream().filter(e -> NodeModelUtils.getNode(e) != null).collect(Collectors.toList());
    }

    /** Non-hidden leaf texts of a node, concatenated. */
    static String leaves(INode n) {
        if (n == null) return "";
        StringBuilder sb = new StringBuilder();
        for (ILeafNode l : n.getLeafNodes()) if (!l.isHidden()) sb.append(l.getText());
        return sb.toString();
    }

    static String text(EObject o) { return o == null ? "" : leaves(NodeModelUtils.findActualNodeFor(o)); }

    /** The source text of a feature as written (works for attributes, cross-references and containments). */
    static String text(EObject o, String feature) {
        EStructuralFeature f = o.eClass().getEStructuralFeature(feature);
        if (f == null) return "";
        StringBuilder sb = new StringBuilder();
        for (INode n : NodeModelUtils.findNodesForFeature(o, f)) sb.append(leaves(n));
        return sb.toString();
    }

    static String member(String label, EObject attr) {
        return "  " + label + " " + text(attr, "name") + " " + text((EObject) get(attr, "typeCall")) + " " + text((EObject) get(attr, "card"));
    }

    static void projectXtext(EObject model, List<String> out) {
        out.add("namespace " + text(model, "name"));
        out.add("version " + text(model, "version"));
        for (EObject i : many(model, "imports")) out.add("import " + text(i));
        for (EObject c : many(model, "configurations")) out.add("config " + text(c));
        for (EObject e : many(model, "elements")) {
            String kind = e.eClass().getName();
            out.add(kind + " " + text(e, "name"));
            switch (kind) {
                case "Data", "Annotation" -> many(e, "attributes").forEach(a -> out.add(member("attribute", a)));
                case "Choice" -> many(e, "attributes").forEach(a -> out.add("  option " + text((EObject) get(a, "typeCall"))));
                case "RosettaEnumeration" -> many(e, "enumValues").forEach(v -> out.add("  value " + text(v, "name")));
                case "Function", "FunctionDispatch" -> {
                    many(e, "inputs").forEach(a -> out.add(member("input", a)));
                    EObject o = (EObject) get(e, "output");
                    if (o != null) out.add(member("output", o));
                    many(e, "shortcuts").forEach(s -> out.add("  alias " + text(s, "name")));
                }
                case "RosettaTypeAlias" -> out.add("  type " + text((EObject) get(e, "typeCall")));
                case "RosettaRule" -> out.add("  eligibility " + get(e, "eligibility"));
                case "RosettaRecordType" -> many(e, "features").forEach(f -> out.add("  feature " + text(f, "name") + " " + text((EObject) get(f, "typeCall"))));
                case "RosettaExternalRuleSource" -> many(e, "externalClasses").forEach(c -> {
                    out.add("  class " + text(c, "data"));
                    many(c, "regularAttributes").forEach(r -> out.add("    " + text(r, "operator") + text(r, "attributeRef")));
                });
                default -> { }
            }
            for (EObject c : many(e, "conditions")) out.add("  condition " + text(c, "name"));
            for (EObject c : many(e, "postConditions")) out.add("  post-condition " + text(c, "name"));
        }
    }

    // ------------------------------------------------------------------------------------------------ ANTLR4 side

    static Result antlr(String text) {
        List<String> errors = new ArrayList<>();
        int[] first = {-1};
        BaseErrorListener el = new BaseErrorListener() {
            @Override
            public void syntaxError(Recognizer<?, ?> r, Object sym, int line, int col, String msg, RecognitionException e) {
                if (errors.isEmpty()) first[0] = line;
                errors.add("line " + line + ":" + col + " " + msg);
            }
        };
        RosettaLexer lexer = new RosettaLexer(CharStreams.fromString(text));
        lexer.removeErrorListeners();
        lexer.addErrorListener(el);
        RosettaParser parser = new RosettaParser(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(el);
        ParserRuleContext tree = parser.rosettaModel();
        List<String> proj = new ArrayList<>();
        if (errors.isEmpty()) projectAntlr(tree, proj);
        return new Result(errors, first[0], first[0], proj, tree);
    }

    static String rule(ParseTree t) {
        return t instanceof ParserRuleContext c ? RosettaParser.ruleNames[c.getRuleIndex()] : null;
    }

    static String sym(ParseTree t) {
        return t instanceof TerminalNode n ? RosettaLexer.VOCABULARY.getSymbolicName(n.getSymbol().getType()) : null;
    }

    static List<ParserRuleContext> kids(ParseTree c, String rule) {
        List<ParserRuleContext> r = new ArrayList<>();
        for (int i = 0; i < c.getChildCount(); i++) if (rule.equals(rule(c.getChild(i)))) r.add((ParserRuleContext) c.getChild(i));
        return r;
    }

    static ParserRuleContext kid(ParseTree c, String rule) {
        List<ParserRuleContext> k = kids(c, rule);
        return k.isEmpty() ? null : k.get(0);
    }

    static boolean has(ParseTree c, String symbol) {
        for (int i = 0; i < c.getChildCount(); i++) if (symbol.equals(sym(c.getChild(i)))) return true;
        return false;
    }

    /** Terminal texts under a subtree, concatenated (hidden-channel tokens are never in the tree). */
    static String toks(ParseTree t) {
        if (t == null) return "";
        if (t instanceof TerminalNode n) return n.getSymbol().getType() == Token.EOF ? "" : n.getText();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < t.getChildCount(); i++) sb.append(toks(t.getChild(i)));
        return sb.toString();
    }

    static String member(String label, ParserRuleContext attr) {
        return "  " + label + " " + toks(kid(attr, "validID")) + " " + toks(kid(attr, "typeCall")) + " " + toks(kid(attr, "rosettaCardinality"));
    }

    static final Map<String, String> KIND = Map.ofEntries(
            Map.entry("enumeration", "RosettaEnumeration"), Map.entry("rosettaBody", "RosettaBody"),
            Map.entry("rosettaCorpus", "RosettaCorpus"), Map.entry("rosettaSegment", "RosettaSegment"),
            Map.entry("rosettaBasicType", "RosettaBasicType"), Map.entry("rosettaRecordType", "RosettaRecordType"),
            Map.entry("rosettaLibraryFunction", "RosettaExternalFunction"), Map.entry("rosettaRule", "RosettaRule"),
            Map.entry("rosettaMetaType", "RosettaMetaType"), Map.entry("rosettaExternalRuleSource", "RosettaExternalRuleSource"),
            Map.entry("rosettaReport", "RosettaReport"), Map.entry("rosettaTypeAlias", "RosettaTypeAlias"),
            Map.entry("annotationDecl", "Annotation"), Map.entry("dataType", "Data"), Map.entry("choice", "Choice"),
            Map.entry("function", "Function"), Map.entry("schema", "Schema"));

    static void projectAntlr(ParserRuleContext model, List<String> out) {
        String ns = "";
        for (int i = 0; i < model.getChildCount(); i++)
            if ("NAMESPACE".equals(sym(model.getChild(i)))) ns = toks(model.getChild(i + 1));
        out.add("namespace " + ns);
        ParserRuleContext v = kid(model, "versionDecl");
        out.add("version " + (v == null ? "" : toks(v.getChild(1))));
        for (ParserRuleContext i : kids(model, "importDecl")) out.add("import " + toks(i));
        for (ParserRuleContext c : kids(model, "rosettaQualifiableConfiguration")) out.add("config " + toks(c));
        for (ParserRuleContext re : kids(model, "rootElement")) {
            ParserRuleContext e = (ParserRuleContext) re.getChild(0);
            String r = rule(e);
            String kind = KIND.getOrDefault(r, "?" + r);
            if (r.equals("function") && has(e, "LPAREN")) kind = "FunctionDispatch";
            out.add(kind + " " + toks(kid(e, "validID")));
            switch (r) {
                case "dataType", "annotationDecl" -> kids(e, "attribute").forEach(a -> out.add(member("attribute", a)));
                case "choice" -> kids(e, "choiceOption").forEach(o -> out.add("  option " + toks(kid(o, "typeCall"))));
                case "enumeration" -> kids(e, "rosettaEnumValue").forEach(x -> out.add("  value " + toks(kid(x, "validID"))));
                case "function" -> {
                    String mode = "";
                    for (int i = 0; i < e.getChildCount(); i++) {
                        ParseTree c = e.getChild(i);
                        if ("INPUTS".equals(sym(c))) mode = "input";
                        if ("OUTPUT".equals(sym(c))) mode = "output";
                        if ("attribute".equals(rule(c))) out.add(member(mode, (ParserRuleContext) c));
                    }
                    kids(e, "shortcutDeclaration").forEach(s -> out.add("  alias " + toks(kid(s, "validID"))));
                }
                case "rosettaTypeAlias" -> out.add("  type " + toks(kid(e, "typeCall")));
                case "rosettaRule" -> out.add("  eligibility " + has(e, "ELIGIBILITY"));
                case "rosettaRecordType" -> kids(e, "rosettaRecordFeature").forEach(f -> out.add("  feature " + toks(kid(f, "validID")) + " " + toks(kid(f, "typeCall"))));
                case "rosettaExternalRuleSource" -> kids(e, "rosettaExternalClass").forEach(c -> {
                    out.add("  class " + toks(kid(c, "qualifiedName")));
                    kids(c, "rosettaExternalRegularAttribute").forEach(x -> out.add("    " + toks(x.getChild(0)) + toks(kid(x, "validID"))));
                });
                default -> { }
            }
            for (ParserRuleContext c : kids(e, "condition")) out.add("  condition " + toks(kid(c, "validID")));
            for (ParserRuleContext c : kids(e, "postCondition")) out.add("  post-condition " + toks(kid(c, "validID")));
        }
    }

    // ------------------------------------------------------------------------------------------------ compare

    static String firstDifference(List<String> x, List<String> a) {
        for (int i = 0; i < Math.max(x.size(), a.size()); i++) {
            String xs = i < x.size() ? x.get(i) : "<end>", as = i < a.size() ? a.get(i) : "<end>";
            if (!xs.equals(as)) return "at item " + i + ": xtext [" + xs.strip() + "] antlr4 [" + as.strip() + "]";
        }
        return null;
    }
}
