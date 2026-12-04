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

import com.regnosys.rosetta.RosettaStandaloneSetup;
import org.antlr.v4.runtime.tree.ParseTree;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.xtext.parser.IParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.SortedSet;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The expression shape check on single expressions: for each one, Xtext's EMF model and the ANTLR4 parse tree must
 * group the operands the same way, and that grouping must be the one written next to it (brackets around every
 * span of more than one token). The cases cover every operator, the precedence pairs, associativity, operators
 * without a left operand and where they sit, chains, {@code then}, the one-binary-operator rule, cardinality
 * modifiers, and operators after a conditional whose last branch ends in {@code join}.
 */
class ExpressionShapeTest {

    private static final String[][] CASES = {
            {"a or b or c", "((a or b) or c)"},
            {"a and b and c", "((a and b) and c)"},
            {"a or b and c", "(a or (b and c))"},
            {"a and b or c", "((a and b) or c)"},
            {"a = b and c <> d", "((a = b) and (c <> d))"},
            {"a = b = c", "((a = b) = c)"},
            {"a > b = c", "((a > b) = c)"},
            {"a = b > c", "(a = (b > c))"},
            {"a < b <= c", "((a < b) <= c)"},
            {"a >= b + c", "(a >= (b + c))"},
            {"a + b > c", "((a + b) > c)"},
            {"a + b - c", "((a + b) - c)"},
            {"a - b + c", "((a - b) + c)"},
            {"a * b + c", "((a * b) + c)"},
            {"a + b * c", "(a + (b * c))"},
            {"a / b * c", "((a / b) * c)"},
            {"a * b contains c", "(a * (b contains c))"},
            {"a contains b * c", "((a contains b) * c)"},
            {"a disjoint b and c", "((a disjoint b) and c)"},
            {"a default b + c", "((a default b) + c)"},
            {"a join b", "(a join b)"},
            {"(a join) -> b", "(( (a join) ) -> b)"},
            {"a -> b exists", "((a -> b) exists)"},
            {"a -> b -> c count", "(((a -> b) -> c) count)"},
            {"a ->> b -> c", "((a ->> b) -> c)"},
            {"a only-element -> b", "((a only-element) -> b)"},
            {"a extract b -> c", "(a extract (b -> c))"},
            {"a extract [ item -> b ] then filter [ item exists ]", "((a extract ([ (item -> b) ])) then (filter ([ (item exists) ])))"},
            {"a filter b = c and d", "(a filter ((b = c) and d))"},
            {"a then extract b then c", "((a then (extract b)) then c)"},
            {"a then then b", "((a then) then b)"},
            {"or a or b", "((or a) or b)"},
            {"and a or b", "((and a) or b)"},
            {"= a and b", "((= a) and b)"},
            {"any = a or b", "((any = a) or b)"},
            {"all <> a", "(all <> a)"},
            {"> a and b", "((> a) and b)"},
            {"any > a", "(any > a)"},
            {"* a * b", "((* a) * b)"},
            {"contains a default b", "((contains a) default b)"},
            {"exists", "exists"},
            {"exists and a", "(exists and a)"},
            {"count > 1", "(count > 1)"},
            {"a any = b and c all <> d", "((a any = b) and (c all <> d))"},
            {"a all >= b", "(a all >= b)"},
            {"if a then b else c or d", "(if a then b else (c or d))"},
            {"if a then if b then c else d", "(if a then (if b then c else d))"},
            {"if a then b default c default d", "((if a then (b default c)) default d)"},
            {"a default if b then c else d", "(a default (if b then c else d))"},
            {"(a or b) and c", "(( (a or b) ) and c)"},
            {"f(a or b, c -> d) -> g", "((f ( (a or b) , (c -> d) )) -> g)"},
            {"[a, b and c] count", "(([ a , (b and c) ]) count)"},
            {"a sort [ x -> y ] first", "((a sort ([ (x -> y) ])) first)"},
            {"a switch 1 then b, default c", "(a switch 1 then b , default c)"},
            {"a with-meta { scheme: \"x\" }", "(a with-meta { scheme : \"x\" })"},
            {"a reduce x, y [ x + y ]", "(a reduce (x , y [ (x + y) ]))"},
            {"a to-enum Colour", "(a to-enum Colour)"},
            {"a single exists", "(a single exists)"},
            {"a is absent and b exists", "((a is absent) and (b exists))"},
            {"a -> b only exists", "((a -> b) only exists)"},
            {"(a -> b, c) only exists", "(( (a -> b) , c ) only exists)"},
            {"a one-of", "(a one-of)"},
            {"a optional choice b, c", "(a optional choice b , c)"},
            {"-1 + 2", "((- 1) + 2)"},
            {"a - 1", "(a - 1)"},
            {"empty count", "(empty count)"},
            {"T { x: a + b, y: c, ... }", "(T { x : (a + b) , y : c , ... })"},
            {"a then [ item + 1 ]", "(a then ([ (item + 1) ]))"},
            {"a to-string + \"x\"", "((a to-string) + \"x\")"},
            {"a min [ item -> b ] -> c", "((a min ([ (item -> b) ])) -> c)"},
            {"a max -> b", "((a max) -> b)"},
            {"a flatten distinct count", "(((a flatten) distinct) count)"},
            {"a reverse last -> b", "(((a reverse) last) -> b)"},
            {"a -> b sum + c", "(((a -> b) sum) + c)"},
            {"a to-number * b to-int", "((a to-number) * (b to-int))"},
            {"a to-time = b", "((a to-time) = b)"},
            {"a to-date > b to-date-time", "((a to-date) > (b to-date-time))"},
            {"a to-zoned-date-time -> b", "((a to-zoned-date-time) -> b)"},
            {"a as T -> b", "((a as T) -> b)"},
            {"a multiple exists or b", "((a multiple exists) or b)"},
            {"a required choice b, c", "(a required choice b , c)"},
            {"T { x: a -> b as-key }", "(T { x : ((a -> b) as-key) })"},
            {"or a and b", "(or (a and b))"},
            {"and a and b", "((and a) and b)"},
            {"= a = b", "((= a) = b)"},
            {"> a > b", "((> a) > b)"},
            {"> a + b", "(> (a + b))"},
            {"= a > b", "(= (a > b))"},
            {"and a = b", "(and (a = b))"},
            {"a or and b and c", "(a or ((and b) and c))"},
            {"a and = b = c", "(a and ((= b) = c))"},
            {"a > * b + c", "(a > ((* b) + c))"},
            {"if a then b else c join -> x", "((if a then b else (c join)) -> x)"},
            {"if a then b join -> x", "((if a then (b join)) -> x)"},
            {"if a then b else c join ->> x", "((if a then b else (c join)) ->> x)"},
            {"if a then b else join -> x", "((if a then b else join) -> x)"},
            {"if a then b else contains c join -> x", "((if a then b else ((contains c) join)) -> x)"},
            {"if a then b else c join -> x -> y", "(((if a then b else (c join)) -> x) -> y)"},
            {"if a then b else c join -> x exists", "(((if a then b else (c join)) -> x) exists)"},
            {"a default if b then c join ->> x", "(a default ((if b then (c join)) ->> x))"},
            {"[if a then b else c join -> x]", "([ ((if a then b else (c join)) -> x) ])"},
            {"a extract if b then c else d join -> x", "(a extract ((if b then c else (d join)) -> x))"},
            {"a extract b + if c then d else f join -> x", "(a extract (b + ((if c then d else (f join)) -> x)))"},
            {"a filter if b then c else d join -> x", "(a filter ((if b then c else (d join)) -> x))"},
            {"a reduce if b then c else d join ->> x", "(a reduce ((if b then c else (d join)) ->> x))"},
            {"a switch 1 then if b then c else d join -> x", "(a switch 1 then ((if b then c else (d join)) -> x))"}
    };

    /** Accepted by the ANTLR4 grammar and rejected by Xtext (README, Known differences). */
    private static final String[] ANTLR4_ONLY = {"a and or b", "a = = b", "a * * b"};

    private static IParser xtext;

    @BeforeAll
    static void setUp() {
        xtext = new RosettaStandaloneSetup().createInjectorAndDoEMFRegistration().getInstance(IParser.class);
    }

    private static String model(String expression) {
        return "namespace test.shape\n\nfunc F:\n    output:\n        r int (1..1)\n    alias res:\n        " + expression + "\n";
    }

    @Test
    void everyCaseGroupsAsXtextGroupsIt() {
        List<String> wrong = new ArrayList<>();
        for (String[] c : CASES) {
            String text = model(c[0]);
            Equivalence.Result x = Equivalence.xtext(xtext, text), a = Equivalence.antlr(text);
            assertTrue(x.accepts() && a.accepts(), c[0] + " | xtext " + x.errors() + " | antlr4 " + a.errors());
            ExpressionShape.Shape s = ExpressionShape.compare(text, (EObject) x.tree(), (ParseTree) a.tree());
            List<String> xf = s.forms(true), af = s.forms(false);
            if (!s.same() || !xf.equals(List.of(c[1])) || !af.equals(List.of(c[1]))) {
                wrong.add(c[0] + " | expected " + c[1] + " | xtext " + xf + " | antlr4 " + af);
            }
        }
        assertTrue(wrong.isEmpty(), String.join("\n", wrong));
        assertTrue(CASES.length >= 40);
    }

    @Test
    void operatorsWithoutLeftOperandAfterATighterOperatorAreAntlr4Only() {
        for (String e : ANTLR4_ONLY) {
            String text = model(e);
            assertFalse(Equivalence.xtext(xtext, text).accepts(), e);
            assertTrue(Equivalence.antlr(text).accepts(), e);
        }
    }

    @Test
    void aDifferentGroupingIsReported() {
        String text = model("a or b and c");
        Equivalence.Result x = Equivalence.xtext(xtext, text), a = Equivalence.antlr(text);
        ExpressionShape.Shape s = ExpressionShape.compare(text, (EObject) x.tree(), (ParseTree) a.tree());
        assertNull(s.firstDifference());
        // regroup the ANTLR4 side as (a or b) and c
        SortedSet<ExpressionShape.Span> regrouped = new TreeSet<>(ExpressionShape.ORDER);
        regrouped.addAll(s.antlr());
        ExpressionShape.Span and = s.antlr().stream().filter(p -> p.last() - p.first() == 2).findFirst().orElseThrow();
        regrouped.remove(and);
        regrouped.add(new ExpressionShape.Span(and.first() - 2, and.last() - 2));
        ExpressionShape.Shape changed = new ExpressionShape.Shape(s.xtext(), regrouped, s.tokens());
        assertFalse(changed.same());
        String d = changed.firstDifference();
        assertNotNull(d);
        assertTrue(d.contains("xtext: (a or (b and c))") && d.contains("antlr4: ((a or b) and c)"), d);
    }

    @Test
    void theSllTreeGroupsAsTheDefaultModeTree() {
        for (String[] c : CASES) {
            String text = model(c[0]);
            Equivalence.Result x = Equivalence.xtext(xtext, text);
            ParseTree sll = Equivalence.sll(text);
            assertNotNull(sll, c[0]);
            assertEquals(List.of(c[1]), ExpressionShape.compare(text, (EObject) x.tree(), sll).forms(false), c[0]);
        }
    }
}
