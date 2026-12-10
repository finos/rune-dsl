# Keeping the ANTLR4 grammar in step with Rosetta.xtext

Xtext stays Rune's parser and reference. The ANTLR4 grammar follows `Rosetta.xtext`, which is the source of
truth. As the module stands, a `Rosetta.xtext` change that the ANTLR4 grammar does not follow fails
`EquivalenceTest` in the normal build when it changes the keyword set, whether a checked file is accepted
or rejected, or the declarations the check compares (step 7). The checked files are the cases under
`equivalence/cases/` and every `.rosetta` file of this repository. The failure message says what to port.
A change to syntax no checked file uses is caught once a case that uses it is added (step 5). The test also
compares how every expression of a checked file groups, in Xtext's EMF model and in the ANTLR4 parse tree
(step 7), so a change to operator precedence or grouping fails when a checked file or a shape case uses it.

These steps are for anyone who changes `Rosetta.xtext`. Paths are from the repository root.

## 1. See what fails

`rune-antlr4` is a module of the root `pom.xml`, so the normal `mvn verify` runs `EquivalenceTest`
against this repository's own `rune-lang`. So does the pull request check, which runs `mvn -B clean package`
with tests (`.github/workflows/check-pr.yml`). To run only this module and what it depends on:

```sh
mvn -pl rune-antlr4 -am test
```

A failure prints the check's report. Its `FAILURE:` lines, and what each one means:

| Report line | Meaning |
|---|---|
| `keyword sets differ`, with `KEYWORDS: ... xtext-only [...] \| antlr4-only [...]` | A keyword was added to or removed from `Rosetta.xtext`. The brackets name it. |
| `<set>: disagreement <file>`, with `DISAGREE xtext-rejects \| xtext: ... \| antlr4: ...` | One parser accepts the file and the other rejects it. The line gives each parser's first error. |
| `<set>: projection mismatch <file>`, with `PROJECTION-MISMATCH at item N: xtext [...] antlr4 [...]` | Both accept, but the declarations differ. The brackets show the first item that differs. |
| `<set>: expected both to accept <file>` (or `reject`) | A positive or negative case no longer holds. |
| `<set>: expression shape mismatch <file>`, with `SHAPE-MISMATCH default mode: xtext only [...] at line N \| xtext: ... \| antlr4: ...` | Both accept, but an expression groups differently. The first brackets hold a span only one side has; then the whole expression from each side, with brackets around every operation. `SLL mode` instead of `default mode`: the SLL tree differs. |
| `ExpressionShapeTest` fails | An expression in its list groups differently from the bracketed form written beside it. |
| `<set>: first errors on different lines <file>` | Both reject a negative case, at different places. |
| `listed difference no longer occurs (...) <file>` | An entry in `equivalence/expected-differences.txt` is stale. Remove it. |

## 2. Find the Xtext change

```sh
git log --oneline 10.16.1..HEAD -- rune-lang/src/main/java/com/regnosys/rosetta/Rosetta.xtext
git show <commit> -- rune-lang/src/main/java/com/regnosys/rosetta/Rosetta.xtext
```

`10.16.1` is the last release this grammar was checked against (see the README). Port one commit at a time,
oldest first.

## 3. Port it

The two `.g4` files are `rune-antlr4/src/main/antlr4/com/regnosys/rosetta/antlr4/RosettaLexer.g4` and
`RosettaParser.g4`. The constructs `Rosetta.xtext` uses map as follows:

| In Rosetta.xtext | In the ANTLR4 grammar |
|---|---|
| A keyword such as `'as'` | A lexer token, `AS : 'as' ;`, placed before `ID`. Rules use the token name. |
| A parser rule, `Condition: ... ;` | A parser rule with a lower-case name, `condition : ... ;`. |
| Assignments (`name=ValidID`), actions (`{AsOperation.argument=current}`), `returns` | Dropped. Only the syntax stays. |
| A cross-reference, `[Type\|ValidID]`, `[Type\|QualifiedName]` or `[Type\|TypeParameterValidID]` | The rule named after the bar: `validID`, `qualifiedName` or `typeParameterValidID`. A bare `[Type]` means `[Type\|ID]`, the `ID` token; `Rosetta.xtext` uses no bare form. |
| `?`, `*`, `+`, `\|`, groups | The same. |
| `fragment` rules and `enum` rules | A parser rule, or the alternatives written in place. |
| Syntactic predicates `=>` and `->` | Nothing. Xtext's predicates choose the greedy path, which is ANTLR4's default for `?` and `*`. ANTLR4 can still take a later alternative that succeeds where an Xtext predicate has committed. One known case: `condition C: [a] -> x exists` (Xtext rejects, ANTLR4 accepts; listed). |
| The expression layers (`OrOperation` down to `UnaryOperation`), with `{X.left=current}` | Left-recursive rules: `orOperation` holds the layers from `*` and `/` (first, tightest) to `or` (last) as labelled alternatives; `unaryOperation` holds `->`, `->>` and the postfix operators, and `conditionalOperation` the same operators after a conditional. `{X.left=current}` becomes an alternative that starts with the rule itself, `orOperation AND orOperation # and`. `binaryOperation` (contains, disjoint, default, join) stays a plain rule. See "Operators and precedence" below. |
| Datatype rules (`QualifiedName`, `BigDecimal`, `Integer`) and their value converters | Parser rules over tokens (`qualifiedName`, `bigDecimal`, `integer`). There is no value conversion: where an Xtext value converter throws, Xtext rejects and ANTLR4 accepts (the listed number-literal differences). |
| Terminals from `org.eclipse.xtext.common.Terminals` | Lexer rules `ID`, `STRING`, `INT_LITERAL`; whitespace and comments go to the hidden channel. |

Keep the grammar action-free: no embedded actions, no semantic predicates, no `@header` or `@members`
blocks. That is what lets it generate a parser for every ANTLR4 target.

### Operators and precedence

In a left-recursive rule ANTLR4 takes the alternatives in order: the first binds tightest. `orOperation`
lists `*` and `/` first and `or` last, as Xtext nests its layers from `MultiplicativeOperation` up to
`OrOperation`. A binary alternative, `orOperation AND orOperation`, groups to the left, as Xtext's
`(op right=X)*` does. A layer's form without a left operand (Xtext's `// Without left parameter:` branch)
is a prefix alternative placed just before its binary one, `AND orOperation # andWithoutLeft`.

To add a binary operator:

1. Find its layer in `Rosetta.xtext`, the rule whose `{X.left=current}` group holds it.
2. Add its token to that layer's alternative in `orOperation` (`(PLUS | MINUS)`), or, for a new layer, add
   a labelled alternative between the layers it sits between in Xtext. A form without a left operand goes
   just before it.
3. Add cases to `ExpressionShapeTest`: the operator against the layer above and below it, and twice in a row;
   for a form without a left operand, also with an operator of a tighter layer in its operand, which pins where
   it sits (`{"> a + b", "(> (a + b))"}`). Each case is an expression and its grouping with brackets, for example
   `{"a or b and c", "(a or (b and c))"}`. The test fails when Xtext or ANTLR4 groups it otherwise.

A postfix operator (Xtext's `UnaryOperation`, `{X.argument=current} operator='...'`) is an alternative of
`unaryOperator`; `unaryOperation` takes it after an operand (`# postfix`) or with none (`# unaryWithoutLeft`),
and `conditionalOperation` after a conditional (`# conditionalPostfix`), so one alternative serves all three.
An operator written into `unaryOperation` itself, as `->` and `->>` are, goes into `conditionalOperation` too.
The comments above `expression` in `RosettaParser.g4` say which Xtext rules could not be written directly
and why.

The conditional (`RosettaCalcConditionalExpression`, a primary expression in Xtext) is exact: the grammar
accepts and groups it as Xtext does. One extra left-recursive rule does it: `conditionalOperation`, the
conditional followed by `unaryOperation`'s operators, used where `binaryOperation` and `binaryOperator` take an
operand. Its cost is in the default prediction mode, which took 1.9 to 3.6 times as long as with a form without
`conditionalOperation`, tried before submission, on CDM, DRR and FpML (all six projects: 29,275.2 ms against
9,886.0 ms); the two-stage mode took 0.93 to 1.04 times as long on each project, and 1.19 times on all six
together. As an alternative of
`primaryExpression` the conditional made the default mode very slow, so keep it in its own rule.

## 4. Two worked examples

### An addition: the `as` operation (#1243, commit `319b48b6`)

The Xtext diff adds one alternative to `UnaryOperation`, with and without a left operand (three places, two shown):

```diff
 			|({WithMetaOperation.argument=current} operator='with-meta' ('{' (entries+=WithMetaEntry (',' entries+=WithMetaEntry)*)? '}')?)
+			|({AsOperation.argument=current} operator='as' type=[SwitchCaseTarget|QualifiedName])
```

```diff
+			|({AsOperation} operator='as' type=[SwitchCaseTarget|QualifiedName])
```

The keyword `'as'` was already in the lexer (`AS : 'as' ;`), so the keyword sets did not change. In
`RosettaParser.g4` one alternative of `unaryOperator` covers both forms, because `unaryOperation` takes
`unaryOperator` with or without an operand before it:

```antlr
    | AS qualifiedName
```

The positive case `equivalence/cases/positive/p03-as-operation.rosetta` uses it.

### A removal: `rule source` narrowed, `value` and `pattern` no longer keywords (#1251, commit `6dd3758f`)

#1244 (`e34db187`) had already taken `synonym source` out of the root element list. #1251 deletes that rule, by then
unreachable, with the rest of the synonym and mapping syntax. Two of its other changes make text that used
to parse fail: a `rule source` takes at most one `extends`, and its body no longer takes `enums`:

```diff
-fragment ExternalAnnotationSource:
-	'{'
-	    (externalClasses+=RosettaExternalClass)*
-	    ('enums' (externalEnums+=RosettaExternalEnum)*)?
-	'}'
-;
```

```diff
 RosettaExternalRuleSource:
-		'rule' 'source' RosettaNamed ('extends' superSources+=[RosettaExternalRuleSource|QualifiedName]  (',' superSources+=[RosettaExternalRuleSource|QualifiedName])* )?
-		ExternalAnnotationSource
+	'rule' 'source' RosettaNamed ('extends' superSource=[RosettaExternalRuleSource|QualifiedName])?
+	'{'
+        (externalClasses+=RosettaExternalClass)*
+    '}'
 ;
```

`value` and `pattern` are no longer keywords, so `ValidID` no longer lists them. They now lex as plain `ID`,
so they stay valid names (positive case `equivalence/cases/positive/p06-former-keywords-as-names.rosetta`):

```diff
 ValidID:
-	ID | 'condition' | 'source' | 'value' | 'version'
-	| 'pattern' | 'scope'
+	ID | 'condition' | 'source' | 'version' | 'scope'
 ;
```

In `RosettaParser.g4` the port made the same two changes to the rule source:

```diff
 rosettaExternalRuleSource
     : RULE SOURCE validID
-      (EXTENDS qualifiedName (COMMA qualifiedName)*)?
+      (EXTENDS qualifiedName)?
       LBRACE
           rosettaExternalClass*
-          (ENUMS rosettaExternalEnum*)?
       RBRACE
     ;
```

It also deleted the `.g4` rules for synonyms, removed the lexer tokens for keywords `Rosetta.xtext` no
longer has (`SYNONYM`, `VALUE`, `PATTERN`, `ENUMS`, `PATH`, `META` and others), and removed `VALUE` and
`PATTERN` from `validID`. Without the token deletions the keyword-set check fails. The two words now lex
as `ID`, which `validID` still accepts. `validID` now reads:

```antlr
validID
    : ID
    | CONDITION
    | SOURCE
    | VERSION
    | SCOPE
    | INGEST
    | ENRICH
    | PROJECTION
    ;
```

(`INGEST`, `ENRICH` and `PROJECTION` came later, with #1259.) The negative cases
`equivalence/cases/negative/n12-rule-source-two-extends.rosetta` (`rule source S extends A, B`) and
`n13-rule-source-enums.rosetta` (`enums` in a rule source body) hold syntax #1251 made invalid, which both
parsers must now reject.

The README's porting table lists all ten commits ported so far.

## 5. Add a case

- New syntax: add a file under `equivalence/cases/positive/` that uses it. Both parsers must accept it.
- Removed syntax: add a file under `equivalence/cases/negative/` that uses it. Both must reject it, with
  the first error in the same place.
- An edge case you are unsure about: add it under `equivalence/cases/probe/`. Both must agree.

Case files carry no licence header: a header would change what the parsers see.

## 6. When to list a difference

Add a line to `equivalence/expected-differences.txt` only when the two parsers cannot agree without
embedding code in the grammar, for example a value-converter exception or an Xtext predicate. The format is
`<path> TAB <xtext-rejects|antlr4-rejects|first-error-line> TAB <reason>`. Never list a difference to make
a failing port pass. The check fails when a listed difference stops occurring, so remove the line when a
later change fixes it.

## 7. Extend the projection for a new construct

For files both parsers accept, `Equivalence.java` (`rune-antlr4/src/test/java/.../equivalence/`) compares a
projection: namespace, version, imports, configurations, then each root element's kind and name, and its
members (attributes with type and cardinality, choice options, enum values, function inputs, output and
aliases, conditions, post-conditions, rule kind, record features, rule-source entries).

For a new root element, add its ANTLR4 rule name and Xtext class name to the `KIND` map. For new members
worth comparing, add a `case` to both `projectXtext` and `projectAntlr`, producing the same lines from each
side. Until `KIND` has the new rule, every file that uses it fails with a projection mismatch.

The shape check (`ExpressionShape.java`, option `--shape`, on in `EquivalenceTest`) compares expressions. Each
side gives the token spans its expression nodes cover: on the Xtext side every `RosettaExpression` and
`InlineFunction` object, through the node model; on the ANTLR4 side the contexts of the rules in its `RULES`
set. Parentheses around a whole span are dropped on both sides. A new expression rule goes into `RULES`; a new
Xtext expression class is found by its super type, `RosettaExpression`.

## 8. Run the check over a model project

To check a model project's `.rosetta` files as well, use `equivalence/check.sh`. It needs a file holding the
`rune-lang` classpath and the ANTLR 4.13.2 tool classpath. One way to write the first, from this
repository's own build:

```sh
mvn -pl rune-antlr4 -am test-compile dependency:build-classpath \
    -Dmdep.includeScope=test -Dmdep.outputFile=$PWD/rune-antlr4/target/test.classpath
```

Then, with `$ANTLR_CP` set to the tool classpath (the `antlr4` 4.13.2 jar and its dependencies):

```sh
rune-antlr4/equivalence/check.sh rune-antlr4/target/test.classpath "$ANTLR_CP" --keywords \
    --set negative=reject:rune-antlr4/equivalence/cases/negative \
    --set positive=accept:rune-antlr4/equivalence/cases/positive \
    --set probe=rune-antlr4/equivalence/cases/probe \
    --set my-project=/path/to/rosetta/folder
```

It prints one `SET` line per set, a `TOTAL` line and `RESULT: PASS` or `RESULT: FAIL`. `--list` prints every
file's verdict. `--strict` also fails when a listed difference is in no set of the run.

## 9. Checklist for a pull request that changes Rosetta.xtext

- [ ] Every keyword added or removed in `Rosetta.xtext` is added to or removed from `RosettaLexer.g4`.
- [ ] Every changed Xtext rule has its matching change in `RosettaParser.g4`, still action-free.
- [ ] New syntax has a positive case; removed syntax has a negative case.
- [ ] `expected-differences.txt` changed only for a difference the grammar cannot remove, with its reason.
- [ ] A new root element is in `Equivalence.java`'s `KIND` map.
- [ ] A new or changed operator has cases in `ExpressionShapeTest`; a new expression rule is in `ExpressionShape.java`'s `RULES`.
- [ ] `mvn -pl rune-antlr4 -am test` passes.
