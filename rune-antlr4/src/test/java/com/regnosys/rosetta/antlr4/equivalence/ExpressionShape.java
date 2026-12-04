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

import com.regnosys.rosetta.antlr4.RosettaLexer;
import com.regnosys.rosetta.antlr4.RosettaParser;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.tree.ParseTree;
import org.eclipse.emf.common.util.TreeIterator;
import org.eclipse.emf.ecore.EClass;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.xtext.nodemodel.INode;
import org.eclipse.xtext.nodemodel.util.NodeModelUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * Expression shape check: how the operands of every expression group, in Xtext's EMF model and in the ANTLR4
 * parse tree of the same file.
 *
 * <p>Each side gives the set of token spans its expression nodes cover. On the Xtext side these are the EMF objects
 * that are a {@code RosettaExpression} or an {@code InlineFunction}, with the span of their node in the node model.
 * On the ANTLR4 side they are the contexts of the expression rules. Parentheses around a whole span are removed on
 * both sides (Xtext keeps no node for them), and spans are compared as sets, so a wrapper node with the same span as
 * its child counts once. Two files have the same shape when the two sets are equal: every operator then has the same
 * operands on both sides. For messages, a top-level expression is written in one bracketed form, a pair of
 * brackets around every span of more than one token.
 */
public final class ExpressionShape {

    /** The ANTLR4 rules whose contexts are expression nodes. */
    static final Set<String> RULES = Set.of(
            "expressionWithAsKey", "expression", "orOperation", "binaryOperation", "unaryOperation",
            "conditionalOperation", "primaryExpression", "conditionalExpression", "constructorExpression",
            "onlyExistsExpression", "onlyExistsElement", "referenceOrFunctionCall", "listLiteral", "literal",
            "inlineFunction", "implicitInlineFunction", "typeCallArgumentExpression");

    /** A span of default-channel tokens, both ends included. */
    record Span(int first, int last) { }

    static final Comparator<Span> ORDER = Comparator.comparingInt(Span::first).thenComparing(Span::last, Comparator.reverseOrder());

    /** The default-channel tokens of a text: start and stop character offsets (stop included) and types. */
    record Tokens(String text, int[] start, int[] stop, int[] type) {
        static Tokens of(String text) {
            RosettaLexer lexer = new RosettaLexer(CharStreams.fromString(text));
            lexer.removeErrorListeners();
            List<Token> ts = new ArrayList<>();
            for (Token t = lexer.nextToken(); t.getType() != Token.EOF; t = lexer.nextToken()) {
                if (t.getChannel() == Token.DEFAULT_CHANNEL) ts.add(t);
            }
            int n = ts.size();
            int[] start = new int[n], stop = new int[n], type = new int[n];
            for (int i = 0; i < n; i++) {
                start[i] = ts.get(i).getStartIndex();
                stop[i] = ts.get(i).getStopIndex();
                type[i] = ts.get(i).getType();
            }
            return new Tokens(text, start, stop, type);
        }

        String text(int i) { return text.substring(start[i], stop[i] + 1); }
    }

    /** The result for one file. */
    record Shape(SortedSet<Span> xtext, SortedSet<Span> antlr, Tokens tokens) {
        boolean same() { return xtext.equals(antlr); }

        /** The first span that only one side has, with the top-level expression around it in both forms; null when the same. */
        String firstDifference() {
            for (Span s : union()) {
                boolean x = xtext.contains(s), a = antlr.contains(s);
                if (x != a) {
                    Span root = root(s);
                    return (x ? "xtext only" : "antlr4 only") + " [" + render(s, tokens, Set.of()) + "] at line "
                            + line(s.first()) + " | xtext: " + render(root, tokens, xtext) + " | antlr4: " + render(root, tokens, antlr);
                }
            }
            return null;
        }

        SortedSet<Span> union() {
            SortedSet<Span> u = new TreeSet<>(ORDER);
            u.addAll(xtext);
            u.addAll(antlr);
            return u;
        }

        /** The widest span on either side that contains s. */
        Span root(Span s) {
            for (Span r : union()) if (r.first() <= s.first() && r.last() >= s.last()) return r;
            return s;
        }

        int line(int token) {
            int line = 1;
            for (int i = 0; i < tokens.start()[token]; i++) if (tokens.text().charAt(i) == '\n') line++;
            return line;
        }

        /** Every top-level expression of one side, in the bracketed form. */
        List<String> forms(boolean xtextSide) {
            SortedSet<Span> spans = xtextSide ? xtext : antlr;
            List<String> r = new ArrayList<>();
            int end = -1;
            for (Span s : spans) {
                if (s.first() > end) {
                    r.add(render(s, tokens, spans));
                    end = s.last();
                }
            }
            return r;
        }
    }

    private ExpressionShape() { }

    /** Compares the Xtext model (root of a parse without syntax errors) with the ANTLR4 parse tree of the same text. */
    static Shape compare(String text, EObject xtextRoot, ParseTree antlrTree) {
        Tokens t = Tokens.of(text);
        return new Shape(xtextSpans(xtextRoot, t), antlrSpans(antlrTree, t), t);
    }

    static SortedSet<Span> xtextSpans(EObject root, Tokens t) {
        SortedSet<Span> r = new TreeSet<>(ORDER);
        for (TreeIterator<EObject> it = root.eAllContents(); it.hasNext(); ) {
            EObject o = it.next();
            if (!isExpression(o.eClass())) continue;
            INode n = NodeModelUtils.findActualNodeFor(o);
            if (n != null) add(r, t, n.getOffset(), n.getEndOffset() - 1);
        }
        return r;
    }

    static boolean isExpression(EClass c) {
        if (c.getName().equals("RosettaExpression") || c.getName().equals("InlineFunction")) return true;
        for (EClass s : c.getEAllSuperTypes()) if (s.getName().equals("RosettaExpression")) return true;
        return false;
    }

    static SortedSet<Span> antlrSpans(ParseTree tree, Tokens t) {
        SortedSet<Span> r = new TreeSet<>(ORDER);
        collect(tree, t, r);
        return r;
    }

    private static void collect(ParseTree p, Tokens t, SortedSet<Span> r) {
        if (!(p instanceof ParserRuleContext c)) return;
        String rule = RosettaParser.ruleNames[c.getRuleIndex()];
        boolean node = RULES.contains(rule)
                // contains / disjoint / default / join without a left operand, followed by a second one: Xtext
                // makes the first operator the left operand of the second
                || rule.equals("binaryOperator") && c.getParent() instanceof ParserRuleContext b && b.getChild(0) == c;
        if (node && c.getStart() != null && c.getStop() != null && c.getStop().getTokenIndex() >= c.getStart().getTokenIndex()) {
            add(r, t, c.getStart().getStartIndex(), c.getStop().getStopIndex());
        }
        for (int i = 0; i < c.getChildCount(); i++) collect(c.getChild(i), t, r);
    }

    /** Adds the span of characters from..to (both included), as tokens, without enclosing parentheses. */
    private static void add(SortedSet<Span> r, Tokens t, int from, int to) {
        int first = lowerBound(t.start(), from);
        int last = lowerBound(t.stop(), to + 1) - 1;
        while (first < last && t.type()[first] == RosettaLexer.LPAREN && t.type()[last] == RosettaLexer.RPAREN && closes(t, first, last)) {
            first++;
            last--;
        }
        if (first <= last) r.add(new Span(first, last));
    }

    /** The first index whose value is at least v (the values ascend). */
    private static int lowerBound(int[] values, int v) {
        int lo = 0, hi = values.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (values[mid] < v) lo = mid + 1; else hi = mid;
        }
        return lo;
    }

    /** Whether the parenthesis at first is closed at last. */
    private static boolean closes(Tokens t, int first, int last) {
        int depth = 0;
        for (int i = first; i <= last; i++) {
            if (t.type()[i] == RosettaLexer.LPAREN) depth++;
            if (t.type()[i] == RosettaLexer.RPAREN && --depth == 0) return i == last;
        }
        return false;
    }

    /** The tokens of root, with a pair of brackets around every span of more than one token in it. */
    static String render(Span root, Tokens t, Set<Span> spans) {
        StringBuilder sb = new StringBuilder();
        for (int i = root.first(); i <= root.last(); i++) {
            if (i > root.first()) sb.append(' ');
            for (Span s : spans) if (s.first() == i && s.last() > s.first() && s.last() <= root.last()) sb.append('(');
            sb.append(t.text(i));
            for (Span s : spans) if (s.last() == i && s.last() > s.first() && s.first() >= root.first()) sb.append(')');
        }
        return sb.toString();
    }
}
