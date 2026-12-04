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

import com.regnosys.rosetta.antlr4.RosettaParser;
import com.regnosys.rosetta.antlr4.RosettaParserBaseListener;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.misc.Interval;
import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.ParseTreeWalker;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The function breakdown of examples/function-breakdown in Java: a listener over the ANTLR4 parse tree builds the
 * same index as breakdown.py. The steps of an expression are the nodes down the left edge of its tree, read from the
 * bottom up, because the left-recursive rules make the operand of each step its first child.
 *
 * <p>Use: {@link #add} for each parsed file, then {@link #index} once, then {@link #json} to write it.
 */
public final class FunctionBreakdown {

    private FunctionBreakdown() {
    }

    /** Adds an entry for each function and rule of one parsed file; an entry of the same name is replaced. */
    public static void add(String file, ParserRuleContext tree, Map<String, Object> entries) {
        ParseTreeWalker.DEFAULT.walk(new Index(file, entries), tree);
    }

    /**
     * The index as breakdown.py returns it: files, skipped, entries sorted by name, and readBy (for each name read,
     * the entries that read it, in entry order).
     */
    public static Map<String, Object> index(int files, List<String> skipped, Map<String, Object> entries) {
        Map<String, Object> sorted = new TreeMap<>(entries);
        Map<String, Object> readBy = new TreeMap<>();
        sorted.forEach((entry, e) -> lineage(e).forEach(r -> list(readBy, r).add(entry)));
        Map<String, Object> index = new LinkedHashMap<>();
        index.put("files", files);
        index.put("skipped", skipped);
        index.put("entries", sorted);
        index.put("readBy", readBy);
        return index;
    }

    /** JSON as Python's json.dumps(value, indent=1) writes it. */
    public static String json(Object v) {
        return json(v, "");
    }

    /** Adds an entry for each function and rule of one file. */
    private static final class Index extends RosettaParserBaseListener {
        private final String file;
        private final Map<String, Object> entries;
        private String namespace;

        Index(String file, Map<String, Object> entries) {
            this.file = file;
            this.entries = entries;
        }

        @Override
        public void enterRosettaModel(RosettaParser.RosettaModelContext m) {
            namespace = m.qualifiedName() != null ? m.qualifiedName().getText() : m.STRING().getText().replace("\"", "");
        }

        @Override
        public void enterFunction(RosettaParser.FunctionContext f) {
            List<Object[]> exprs = new ArrayList<>();
            f.shortcutDeclaration().forEach(a -> exprs.add(new Object[] {"alias " + a.validID().getText(), a.expression()}));
            f.operation().forEach(o -> exprs.add(new Object[] {(o.getChild(0).getText() + " " + o.validID().getText() + " "
                    + text(o.segment())).strip(), o.expressionWithAsKey()}));
            f.condition().forEach(c -> exprs.add(new Object[] {("condition " + text(c.validID())).strip(), c.expression()}));
            f.postCondition().forEach(c -> exprs.add(new Object[] {("condition " + text(c.validID())).strip(), c.expression()}));
            add("function", f, f.validID(0).getText(), exprs);
        }

        @Override
        public void enterRosettaRule(RosettaParser.RosettaRuleContext r) {
            List<Object[]> exprs = new ArrayList<>();
            exprs.add(new Object[] {"rule", r.expression()});
            add((r.REPORTING() != null ? "reporting" : "eligibility") + " rule", r, r.validID().getText(), exprs);
        }

        private void add(String kind, ParserRuleContext ctx, String name, List<Object[]> exprs) {
            List<Object> out = new ArrayList<>();
            for (Object[] x : exprs) {
                ParserRuleContext e = (ParserRuleContext) x[1];
                List<Object> steps = new ArrayList<>();
                for (Map<String, Object> s : steps(e)) {
                    Map<String, Object> numbered = new LinkedHashMap<>();
                    numbered.put("step", steps.size() + 1);
                    numbered.putAll(s);
                    steps.add(numbered);
                }
                out.add(map("name", x[0], "line", e.getStart().getLine(), "steps", steps));
            }
            Map<String, Object> entry = map("kind", kind, "file", file, "line", ctx.getStart().getLine());
            entry.put("reads", null);
            entry.put("expressions", out);
            entry.put("reads", new ArrayList<>(lineage(entry)));
            entries.put(namespace + "." + name, entry);
        }
    }

    /** The steps of an expression in run order. */
    static List<Map<String, Object>> steps(ParseTree e) {
        List<Map<String, Object>> r = new ArrayList<>();
        if (e instanceof RosettaParser.ThenContext t) {
            r.addAll(steps(t.expression()));
            r.add(step("then", t.implicitInlineFunction()));
        } else if (isCall(e)) {
            ParserRuleContext c = (ParserRuleContext) e, id = c.getRuleContext(RosettaParser.ValidIDContext.class, 0);
            r.addAll(steps(c.getChild(0)));
            Map<String, Object> s = step(c.getChild(1).getText(), id);
            s.put("reads", id == null ? List.of() : List.of(text(id)));
            r.add(s);
        } else if (e instanceof RosettaParser.PostfixContext p) {
            r.addAll(steps(p.unaryOperation()));
            r.add(step(words(p.unaryOperator()), p.unaryOperator()));
        } else if (e instanceof RosettaParser.ConditionalPostfixContext p) {
            r.addAll(steps(p.conditionalOperation()));
            r.add(step(words(p.unaryOperator()), p.unaryOperator()));
        } else if (e instanceof RosettaParser.UnaryWithoutLeftContext u) {
            r.add(step(words(u.unaryOperator()), u.unaryOperator()));
        } else if (e instanceof RosettaParser.ExpressionWithAsKeyContext || e instanceof RosettaParser.OrExpressionContext
                || e instanceof RosettaParser.BinaryContext || e instanceof RosettaParser.PrimaryContext
                || e instanceof RosettaParser.ConditionalContext
                || e instanceof RosettaParser.BinaryOperationContext b && b.getChildCount() == 1) {
            r.addAll(steps(e.getChild(0)));
        } else if (e instanceof RosettaParser.BinaryOperationContext b) {
            r.add(step(b.binaryOperator(b.binaryOperator().size() - 1).getStart().getText(), b));
        } else if (e instanceof RosettaParser.PrimaryExpressionContext p) {
            if (p.LPAREN() != null) r.addAll(steps(p.expression())); else r.add(step("input", p));
        } else {
            ParserRuleContext c = (ParserRuleContext) e;
            r.add(step(c instanceof RosettaParser.ConditionalExpressionContext ? "if" : words(c), c));
        }
        return r;
    }

    static Map<String, Object> step(String kind, ParserRuleContext c) {
        return map("kind", kind, "text", text(c), "reads", c == null ? List.of() : reads(c));
    }

    /** The attribute names read inside a node, in source order: the name after each -> and ->>. */
    static List<Object> reads(ParserRuleContext c) {
        List<Object> names = new ArrayList<>();
        for (int i = 0; i < c.getChildCount(); i++) {
            if (c.getChild(i) instanceof ParserRuleContext k) names.addAll(reads(k));
        }
        boolean call = isCall(c) || c instanceof RosettaParser.OnlyExistsFeatureCallContext;
        ParserRuleContext id = c.getRuleContext(RosettaParser.ValidIDContext.class, 0);
        if (call && id != null) names.add(id.getText());
        return names;
    }

    /** A {@code ->} or {@code ->>} node, after any operand or after a conditional. */
    static boolean isCall(ParseTree e) {
        return e instanceof RosettaParser.FeatureCallContext || e instanceof RosettaParser.DeepFeatureCallContext
                || e instanceof RosettaParser.ConditionalFeatureCallContext
                || e instanceof RosettaParser.ConditionalDeepFeatureCallContext;
    }

    /** The operator words of a node: its own tokens and modifiers, not its operands. */
    static String words(ParserRuleContext c) {
        List<String> w = new ArrayList<>();
        for (int i = 0; i < c.getChildCount(); i++) {
            ParseTree k = c.getChild(i);
            boolean modifier = k instanceof RosettaParser.CardinalityModifierContext || k instanceof RosettaParser.ExistsModifierContext;
            if (modifier || !(k instanceof ParserRuleContext) && !",{}".contains(k.getText())) w.add(k.getText());
        }
        return String.join(" ", w);
    }

    /** The source text of a node, white space collapsed. */
    static String text(ParserRuleContext c) {
        if (c == null) return "";
        String s = c.getStart().getInputStream().getText(Interval.of(c.getStart().getStartIndex(), c.getStop().getStopIndex()));
        return String.join(" ", s.strip().split("\\s+"));
    }

    @SuppressWarnings("unchecked")
    private static TreeSet<String> lineage(Object entry) {
        TreeSet<String> r = new TreeSet<>();
        for (Object x : (List<Object>) ((Map<String, Object>) entry).get("expressions")) {
            for (Object s : (List<Object>) ((Map<String, Object>) x).get("steps")) {
                ((List<Object>) ((Map<String, Object>) s).get("reads")).forEach(n -> r.add((String) n));
            }
        }
        return r;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Map<String, Object> m, String key) {
        return (List<Object>) m.computeIfAbsent(key, k -> new ArrayList<>());
    }

    private static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    /** JSON as Python's json.dumps(value, indent=1) writes it. */
    private static String json(Object v, String indent) {
        if (v instanceof Map<?, ?> m) {
            if (m.isEmpty()) return "{}";
            List<String> items = new ArrayList<>();
            m.forEach((k, x) -> items.add(indent + " " + quote((String) k) + ": " + json(x, indent + " ")));
            return "{\n" + String.join(",\n", items) + "\n" + indent + "}";
        }
        if (v instanceof List<?> l) {
            if (l.isEmpty()) return "[]";
            List<String> items = new ArrayList<>();
            l.forEach(x -> items.add(indent + " " + json(x, indent + " ")));
            return "[\n" + String.join(",\n", items) + "\n" + indent + "]";
        }
        return v instanceof String s ? quote(s) : String.valueOf(v);
    }

    private static String quote(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                case '\b' -> b.append("\\b");
                case '\f' -> b.append("\\f");
                default -> b.append(c < 0x20 || c > 0x7f ? String.format("\\u%04x", (int) c) : String.valueOf(c));
            }
        }
        return b.append('"').toString();
    }
}
