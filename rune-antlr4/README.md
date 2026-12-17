# rune-antlr4: an ANTLR4 grammar for Rune, checked against Xtext

Xtext/EMF stays Rune's parser and reference. Outside this folder the module needs only its `<module>` line in the
root `pom.xml`; `CLAUDE.md` has a short note on keeping the grammar in step. The ANTLR4 grammar sits beside `rune-lang`'s Xtext grammar and follows it:
`Rosetta.xtext` (`rune-lang/src/main/java/com/regnosys/rosetta/Rosetta.xtext`) is the source of truth.
To keep it in step when `Rosetta.xtext` changes, see [MAINTAINING.md](MAINTAINING.md).

The point is reach: an action-free ANTLR4 grammar generates a parser for every ANTLR4 target
(Java, Python, C#, TypeScript, Go, C++, ...), so tools outside the JVM can read Rune models.
It is a syntax-only grammar (no linking, no validation), written for Rune 10.16.1. Its expression rules are
left-recursive, so the parse tree has the shape of the expression ([Left recursion](#left-recursion)).

## Layout

| Path | What |
|---|---|
| `src/main/antlr4/com/regnosys/rosetta/antlr4/RosettaLexer.g4` | lexer: same keyword set as Xtext (138), Xtext's common terminals |
| `src/main/antlr4/com/regnosys/rosetta/antlr4/RosettaParser.g4` | parser: one rule per Xtext rule where it matters for accept/reject; the expressions as left-recursive rules, see [Left recursion](#left-recursion) |
| `src/test/java/.../equivalence/Equivalence.java` | the check: Xtext parser vs ANTLR4 parser, file by file |
| `src/test/java/.../equivalence/ExpressionShape.java` | the shape check: how every expression groups, Xtext's EMF model vs the ANTLR4 tree |
| `src/test/java/.../equivalence/EquivalenceTest.java` | the check as a JUnit test (cases + this repository's `.rosetta` files) |
| `src/test/java/.../equivalence/ExpressionShapeTest.java` | 106 expressions with their grouping written out, checked on both parsers, and the known expression difference pinned |
| `examples/function-breakdown/` | a Python example over the left-recursive tree: an index of a project's functions and rules, and what each reads |
| `src/test/java/.../example/FunctionBreakdownTest.java` | the same index in Java, checked against the example's fixture |
| `equivalence/cases/` | `negative/` 9.x syntax deleted in 10.x (both must reject), `positive/` 10.x syntax (both must accept), `probe/` edge cases (must agree, unless listed) |
| `equivalence/expected-differences.txt` | the known differences, by file, with the reason |
| `equivalence/check.sh` | the check without Maven: generate (Java target), `javac`, run over any folders |
| `src/test/java/.../benchmark/` | the benchmark (JMH): Xtext parse and parse + link, ANTLR4 parse, parse + walk and parse + index over the same files, see [Performance](#performance) |
| `src/test/resources/logback-test.xml` | test logging, as in the other modules |
| `pom.xml` | module of the root build: antlr4-maven-plugin 4.13.2 + the JUnit tests against this repository's rune-lang + the `benchmark` profile |

The grammar has no embedded actions, semantic predicates or `@header` blocks; keep it that way.
The `.rosetta` files under `equivalence/cases/` carry no licence header: they are test data, and a
header would change what the parsers see.

## Regenerate for any target

```sh
java -jar antlr-4.13.2-complete.jar -Dlanguage=Python3 -o out \
    src/main/antlr4/com/regnosys/rosetta/antlr4/RosettaLexer.g4 \
    src/main/antlr4/com/regnosys/rosetta/antlr4/RosettaParser.g4
```

Use `-Dlanguage=Java -package com.regnosys.rosetta.antlr4`, `CSharp`, `TypeScript`, `Go`, `Cpp`, ...
as needed. The start rule is `rosettaModel`.

## Left recursion

ANTLR4 accepts rules that are directly left-recursive. Xtext 2.38 generates an ANTLR 3 parser, which cannot, so
`Rosetta.xtext` writes each expression layer as a loop with an assigned action that makes the expression so far
the left operand
([rune-lang/src/main/java/com/regnosys/rosetta/Rosetta.xtext](../rune-lang/src/main/java/com/regnosys/rosetta/Rosetta.xtext), lines 441 to 445):

```
OrOperation returns RosettaExpression:
	AndOperation ( ->({LogicalOperation.left=current} operator='or') right=AndOperation)*
	// Without left parameter:
	| ({LogicalOperation} operator='or' right=AndOperation) (->({LogicalOperation.left=current} operator='or') right=AndOperation)*
;
```

This grammar writes the layers as alternatives of one left-recursive rule, tightest first
([RosettaParser.g4](src/main/antlr4/com/regnosys/rosetta/antlr4/RosettaParser.g4), lines 312 to 316):

```antlr
    | AND orOperation                                                        # andWithoutLeft
    | orOperation AND orOperation                                            # and
    | OR orOperation                                                         # orWithoutLeft
    | orOperation OR orOperation                                             # or
    | binaryOperation                                                        # binary
```

ANTLR4 rewrites the left-recursive rule itself, so the nesting is in the parse tree, with no actions in the
grammar; in Xtext the assigned action builds the same nesting in the EMF model while it parses. So the parse tree
has the shape of the expression, one node per operation. Take `a -> b -> c = 1 and d exists or f`: a `->` chain,
`=` binding tighter than `and`, `and` tighter than `or`, and the postfix `exists`. Its tree from this grammar's
Java parser, each node with its rule and alternative label (a rule node whose only child is a rule node is shown
on one line with it, joined by ` > `):

```
  expression#orExpression > orOperation#or
    orOperation#and
      orOperation#equality
        orOperation#binary > binaryOperation > unaryOperation#featureCall
          unaryOperation#featureCall
            unaryOperation#primary > primaryExpression > referenceOrFunctionCall > qualifiedName > validID 'a'
            '->'
            validID 'b'
          '->'
          validID 'c'
        '='
        orOperation#binary > binaryOperation > unaryOperation#primary > primaryExpression > literal > integer '1'
      'and'
      orOperation#binary > binaryOperation > unaryOperation#postfix
        unaryOperation#primary > primaryExpression > referenceOrFunctionCall > qualifiedName > validID 'd'
        unaryOperator 'exists'
    'or'
    orOperation#binary > binaryOperation > unaryOperation#primary > primaryExpression > referenceOrFunctionCall > qualifiedName > validID 'f'
```

The node for `-> c` has the node for `-> b` as its first child, and the `or` node is at the top. Xtext's EMF
model groups the expression the same way, `(((((a -> b) -> c) = 1) and (d exists)) or f)` for both, and the
shape check compares the two on every expression ([Run the check](#run-the-check)). Five of the 87 parser rules
are left-recursive: `expression`, `orOperation`, `unaryOperation`, `conditionalOperation` and
`onlyExistsElement` (counted from the generated parser).

[examples/function-breakdown](examples/function-breakdown/) uses this tree: a short Python script writes an index
of a project's functions and rules, each expression as steps in the order they run, and which functions and rules
read each attribute. With Xtext the same index needs custom Java code over its EMF model classes, in a JVM.

The name in code after a figure is its row in the cells log ([Sets, scope and logs](#sets-scope-and-logs)): the source (`jmh` for the JMH benchmark; `jproc`, `csproc` and `pyproc` for the Java, C# and Python process measurements), the parser (`xtext`, or `a4two` and `a4def` for ANTLR4 in the two-stage and the default mode), the work and the set.

Building the index on top of the parse, DRR 8.0.0-dev.39 ([Performance](#performance) has every set):

- With / without index, Java warm (JMH), ANTLR4 two-stage, DRR 8.0.0-dev.39: parse + index against parse: 157.6 ms/op (`jmh/a4two/index/drr-8.0.0-dev.39`) against 83.9 ms/op (`jmh/a4two/parse/drr-8.0.0-dev.39`): the first is 1.88 times the second.
- With / without index, Java warm (JMH), ANTLR4 two-stage, DRR 8.0.0-dev.39: parse + index against parse + walk: 157.6 ms/op (`jmh/a4two/index/drr-8.0.0-dev.39`) against 125.1 ms/op (`jmh/a4two/walk/drr-8.0.0-dev.39`): the first is 1.26 times the second.
- With / without index, Python warm, ANTLR4 two-stage, DRR 8.0.0-dev.39: parse + index against parse: 15,103.0 ms (`pyproc/a4two/index/drr-8.0.0-dev.39`) against 16,297.3 ms (`pyproc/a4two/parse/drr-8.0.0-dev.39`): the first is 0.93 times the second.
- With / without index, Python warm, ANTLR4 two-stage, DRR 8.0.0-dev.39: parse + index against parse + walk: 15,103.0 ms (`pyproc/a4two/index/drr-8.0.0-dev.39`) against 16,611.9 ms (`pyproc/a4two/walk/drr-8.0.0-dev.39`): the first is 0.91 times the second.
- With / without index, Python cold, ANTLR4 two-stage, DRR 8.0.0-dev.39: parse + index against parse: 15,219.3 ms (`pyproc/a4two/index/drr-8.0.0-dev.39`) against 15,639.1 ms (`pyproc/a4two/parse/drr-8.0.0-dev.39`): the first is 0.97 times the second.
- With / without index, Python cold, ANTLR4 two-stage, DRR 8.0.0-dev.39: parse + index against parse + walk: 15,219.3 ms (`pyproc/a4two/index/drr-8.0.0-dev.39`) against 15,588.7 ms (`pyproc/a4two/walk/drr-8.0.0-dev.39`): the first is 0.98 times the second.

Python cold is one run and Python warm the median of 2 passes, so a Python ratio below 1 is not a saving.

### The conditional

The grammar accepts and groups the conditional exactly as Xtext does. In `Rosetta.xtext` a conditional is a
primary expression, and its last branch takes every postfix operator it can, so a `->` or `->>` reaches the
conditional itself only after a branch that ends in `join` without a right operand:
`if a then b else c join -> x` is `(if a then b else (c join)) -> x`. One extra left-recursive rule does it,
`conditionalOperation`: the conditional followed by `unaryOperation`'s operators. `ExpressionShapeTest` pins it
with 14 cases.

The cost is in the default prediction mode. Against a form without `conditionalOperation`, tried before submission
(it rejected some of those inputs and grouped others differently), the default mode took 1.9 to 3.6 times as long
on CDM, DRR and FpML (all six projects: 29,275.2 ms against 9,886.0 ms). The two-stage mode took 0.93 to 1.04 times as long on each project, and 1.19 times on all six together (297.4 ± 46.6 ms against 249.6 ± 4.6 ms; the first interval is wide in that run).
As an alternative of `primaryExpression`, where `Rosetta.xtext` has it, the conditional made the default mode take
over 120 s on one FpML file, so it has a rule of its own.

## Run the check

With Maven, from the repository root: `mvn -pl rune-antlr4 -am test` (or the full build). The module is in
the root `<modules>` and its test depends on this repository's own `rune-lang` (`${project.version}`). So a
change to `Rosetta.xtext` that the ANTLR4 grammar does not follow fails `EquivalenceTest` when it changes the
keyword set, whether a checked file is accepted or rejected, or the declarations the check compares (the checked
files are the cases and this repository's `.rosetta` files). A change to syntax no checked file uses is caught
once a case that uses it is added ([MAINTAINING.md](MAINTAINING.md)). The test also compares how every
expression groups (the shape check, below), so a change to operator precedence or grouping fails when a checked
file or one of `ExpressionShapeTest`'s 106 expressions uses it. It also
checks the checker itself (a violated expectation, a stale listed difference, a listed file that does not exist, an empty set
must all fail).

Without Maven, over any folders (for example a model project's `rosetta-source`):

```sh
equivalence/check.sh <file-with-rune-lang-classpath> <antlr-tool-classpath> --keywords \
    --set negative=reject:equivalence/cases/negative --set positive=accept:equivalence/cases/positive \
    --set probe=equivalence/cases/probe --set my-project=/path/to/rosetta/folder
```

`--set name=[accept:|reject:|agree:]path` takes a folder (walked for `*.rosetta`) or a `.txt` list of
paths; `agree` is the default. `--list` prints every file's verdict. `--shape` adds the shape check.

For each file the check takes the Xtext parser's syntax errors (`IParser.parse`: parse result only, no
linking, no validation; value-converter failures count, as they do in Xtext) and the ANTLR4 lexer and
parser errors. For files both accept it compares a structural projection of both results: namespace,
version, imports, configurations, then every top-level declaration (kind + name) and its members
(attribute name, type and cardinality as written, choice options, enum values, function inputs /
output / aliases, conditions, post-conditions, rule kind, record features, rule-source entries).
For files both reject it compares where the first error is (ANTLR4's first error line must lie within
the lines of the Xtext node the first error is attached to).

The shape check (`--shape`) compares the expressions of files both accept. Each side gives the token spans its
expression nodes cover: Xtext's `RosettaExpression` and `InlineFunction` objects (through the node model) and the
ANTLR4 contexts of the expression rules. Parentheses around a whole span are dropped, and the two sets must be
equal, so every operator has the same operands on both sides. It checks the default-mode tree and the SLL tree.

It fails (exit code 1, test failure) on: an unlisted disagreement, a projection mismatch, a shape mismatch, a violated
set expectation (including first errors in different places for `reject` sets), a set with no files,
no set at all, different keyword sets, or a listed difference that no longer occurs.

## Measured result

Measured on 2026-12-04 on the grammar this module was added with, against this repository's `rune-lang` at
10.16.1. After that run the grammar files changed in comments only. The projects are the
`.rosetta` files (sources, plus CDM's test models) of releases built on Rune 10.16.0, whose grammar file is
identical to 10.16.1's. Each file is parsed on its own.

| Input set | Files | Both accept | Both reject | Disagree | Projection mismatches |
|---|---:|---:|---:|---:|---:|
| CDM 7.12.0 | 148 | 145 | 3 | 0 | 0 |
| CDM 8.0.0-dev.17 | 151 | 148 | 3 | 0 | 0 |
| DRR 8.0.0-upg.12 | 300 | 300 | 0 | 0 | 0 |
| DRR 8.0.0-dev.39 | 300 | 300 | 0 | 0 | 0 |
| ISO 20022 2.14.0 | 53 | 53 | 0 | 0 | 0 |
| FpML 3.17.0 | 42 | 42 | 0 | 0 | 0 |
| `.rosetta` files of this repository | 39 | 39 | 0 | 0 | 0 |
| negative cases (both must reject) | 15 | 0 | 15 | 0 | 0 |
| positive cases (both must accept) | 9 | 9 | 0 | 0 | 0 |
| probes | 37 | 18 | 12 | 7 (all listed) | 0 |
| **Total** | **1,094** | **1,054** | **33** | **7** | **0** |

Shape check, same run: in the 1,054 files both accept, 22,472 top-level expressions and 326,437 expression nodes
(325,825 in the six projects), 0 mismatches in the default-mode tree and 0 in the SLL tree.

Keyword sets: Xtext 138, ANTLR4 138, no difference. The first errors of every both-reject file above
are in the same place, except one negative case listed in `expected-differences.txt`
(`n10-rule-as-identifier`: Xtext attaches the error to the enclosing expression node, one line earlier).

The six CDM "both reject" files are three of CDM's own test models, the same three in CDM 7.12.0 and
in CDM 8.0.0-dev.17, rejected by Xtext too:
`tests/.../test-enum.rosetta` (`namespace cdm.test:` with no description before `version`),
`tests/.../test-func.rosetta` and `tests/.../test-type.rosetta` (attributes without a cardinality).

## Known differences

The first two are listed in `equivalence/expected-differences.txt`; the third is pinned by
`ExpressionShapeTest`. None occurs in any project above.

**Number literals.** Xtext's `BigDecimal` and `Integer` are datatype rules. In these cases Xtext's parser
builds the literal and then its value converter throws, which Xtext reports as a syntax error;
the ANTLR4 grammar (which has no value conversion) accepts:

- whitespace between sign and digits, `- 1`: the Integer converter throws a NumberFormatException;
- whitespace inside a decimal, `1 . 5`: the BigDecimal converter throws a NullPointerException;
- a trailing-dot number followed by whitespace, a comment or the end of the input (`1.` then a newline,
  `[1. , 2]`, `1. // note`, `1.` as the last token): the BigDecimal converter throws a NullPointerException.
  A trailing-dot number directly followed by another token is accepted by both (`[1., 2]`, `number(max: 5.)`).

**`[` at the start of a condition body.** In `condition C: [a] -> x exists`, Xtext's
`=>(References|Annotations)*` predicate (Rosetta.xtext, rule `Condition`) commits `[a]` to an annotation
and then fails at `->`; ANTLR4's prediction reads `[a]` as a list literal and accepts. When the rest
parses after an annotation, both read `[a]` as an annotation (`condition C: [a] exists`: both accept).
This is the general difference between Xtext's committed predicates and ANTLR4's adaptive prediction:
ANTLR4 can still take a later-succeeding alternative where Xtext's predicate has committed.

**An operator without a left operand right after another operator.** Xtext allows `or`, `and`, `=`, `<>`, `>`,
`<`, `>=`, `<=`, `*` and `/` without a left operand only at the start of their own layer. In the left-recursive
rule these forms are prefix alternatives, and ANTLR4 lets a prefix alternative start any operand, so it also
accepts one right after an operator of the same or a tighter layer: `a and or b`, `a = = b`, `a * * b` (Xtext
rejects). Ruling these out would need a separate rule per layer again, or a predicate. In every file both
accept in the sets above, and in the 106 cases of `ExpressionShapeTest`, the grouping is the same (the shape check).

## Performance

A JMH benchmark (`src/test/java/.../benchmark/ParseBenchmark.java`, JMH 1.37 as in `rune-profiling`) times both
parsers over the same files. One operation works through every file of an input set once.

```sh
mvn -pl rune-antlr4 -am -Pbenchmark -DskipTests verify -Dbenchmark.corpus=<folder>
```

`<folder>` holds one sub-folder per input set (for example each model project's `.rosetta` sources); each
sub-folder is one set, and `all` is all of them together. Without `-Dbenchmark.corpus` the one set is this
repository's `.rosetta` files. JMH options go in `-Dbenchmark.jmh="..."`; a method regex there runs only those
methods (for example `-Dbenchmark.jmh="ParseBenchmark\.xtextLink$ -f 1 -wi 1 -i 3"`). The benchmark never runs in the
normal build: the normal build only compiles it and runs `ParseBenchmarkSetupTest` (6 tests, about
3 seconds), which checks the set-up, that both modes reject the same files as Xtext and give the same walk
totals and index, that the index of the example fixture is exact, and that `xtextLink` links across files and gives
the same result twice.

The methods, per set, from strings already in memory:

- `xtext`: `IParser.parse` of `rune-lang`, the parse the equivalence check uses (node model and EMF objects, value
  conversion; no resource set, no linking, no validation).
- `xtextLink`: a new `XtextResourceSet` (no index), the two built-in models and every file loaded from strings, then
  `EcoreUtil.resolveAll`; it returns the number of resources with errors. The caches the language server clears per
  request are cleared between operations, outside the timed region.
- `antlr4`, `antlr4TwoStage`: a new lexer, token stream and parser, then `rosettaModel()`, in the default or the
  two-stage mode.
- `antlr4Walk`, `antlr4TwoStageWalk`: the parse, then a walk that counts every node.
- `antlr4Index`, `antlr4TwoStageIndex`: the parse, then the function-breakdown index (in memory; no JSON).

Not timed: reading the files, creating the Xtext injector, JVM start, writing JSON.

### The two prediction modes

ANTLR4 can parse this grammar in two ways. In the default mode it decides each choice with full-context (LL) look-ahead from the start of the file; it always gives the grammar's answer, and it is slow on some inputs (the tables show which sets). In the two-stage mode it first uses a cheaper prediction (SLL) that ignores the calling context, with an error strategy that stops at the first error; only a file that fails is parsed again in the default mode, so a rejected file costs two parses. The two modes agree here: the shape check compares each mode's tree with Xtext's grouping of every expression of the checked files and finds 0 mismatches (see "Measured result"), and in this run the Java index is byte-equal in both modes and the walk node totals are equal in both modes and in Java, C# and Python. Use the two-stage mode for speed (tools, indexers, editors); the default mode is what the equivalence check uses.

### What each measurement does

- Xtext parse: `IParser.parse` of `rune-lang` from a string (node model and EMF objects, value conversion; no resource set, no linking, no validation).
- Xtext parse + link: a new `XtextResourceSet`, the two built-in models (`basictypes.rosetta`, `annotations.rosetta`) and every file of the set loaded from strings, then `EcoreUtil.resolveAll`. This is a plain resource set as `ModelLoaderImpl` in `rune-lang` uses, with no index. Linking with an index, as the builder of `rune-maven-plugin` (`RuneStandaloneBuilder`, on Xtext's `StandaloneBuilder`) and the language server do, is not measured and may take a different time. The caches the language server clears per request are cleared between operations. Xtext load (the parse and the set-up of the resource set) is the load half of this measurement, reported separately; it is never compared with an ANTLR4 parse.
- ANTLR4 parse: a new lexer, token stream and parser, then `rosettaModel()`, in the default or the two-stage mode.
- ANTLR4 parse + walk: the parse, then `ParseTreeWalker.DEFAULT` with a listener whose `enterEveryRule` adds one to a counter (the same listener in Java, C# and Python).
- ANTLR4 parse + index: the parse, then the function-breakdown index of `examples/function-breakdown` (entries and readBy built in memory; writing JSON is not timed). A file with syntax errors is skipped.

Linking and indexing are not the same work: linking resolves every cross-reference across files; the index records names as written (after `->` and `->>`) and who reads them; neither validates. They are put side by side only on the same files.

The CDM sets import `fpml.consolidated` (204 import lines in 43 files in each CDM set, 23 namespaces, all defined in FpML 3.17.0), so Xtext cannot link a CDM set alone. Two union sets, CDM 7.12.0 + FpML 3.17.0 and CDM 8.0.0-dev.17 + FpML 3.17.0 (plain copies of the two folders), are linked instead; a probe before the run found 0 unresolved references in them outside one rejected CDM test file, and 0 in FpML 3.17.0 and ISO 20022 2.14.0 alone. The ANTLR4 index is measured on the same union sets.

### What is timed

JMH times one operation as every file of the set, from strings already in memory; it does not time reading the files, creating the Xtext injector, JVM start or writing JSON. The process measurements time each pass inside the process with a monotonic clock, file reading included; a pass is every file of the set read and parsed (and walked or indexed) once. Process wall time is taken from outside the process and includes start-up. Cold is pass 1 in a new process (JIT and ANTLR4's DFA cache cold); warm is the later passes of the same process. Java cold runs are one pass in a new process; warm Java is JMH. The Xtext process measurements create the injector before pass 1 (1,268 to 1,450 ms in the 33 Xtext processes): its time is outside every pass and inside the process wall time, and its memory is in the baseline. A process drops each pass's result before the next pass and holds the last one. In the Python default mode, one process parses each file, then walks it, then indexes it; its walk figure is the parse time plus the walk listener's time, and its index figure the parse time plus the index listener's time, which includes assembling readBy after the last file; its peak working set is of that one process. The Python default mode is measured on ISO 20022 2.14.0 and CDM 7.12.0 only.

### Repetitions

JMH: average time per operation. Groups with two forks: 2 warm-up and 4 measured iterations of 5 s each (Xtext and ANTLR4 two-stage on every set; ANTLR4 default mode on CDM, DRR and ISO; the link groups). ANTLR4 default mode on FpML and all six, and its index on the union sets: 1 fork, 1 warm-up and 3 measured iterations of 5 s; one operation there takes longer than 5 s, so an iteration is one operation. The same holds for Xtext parse + link on the two union sets (21.1 and 23.8 s an operation on average), which ran with 2 forks, 2 warm-up and 4 measured iterations. Fork options `-Xss64m -Xms4g -Xmx4g`. These settings differ from `ParseBenchmarkMain`'s defaults (3 warm-up and 5 measured iterations of 10 s). Java cold: 3 processes per measurement (1 for the ANTLR4 default mode on FpML, all six and the union sets), 300 s a process. C#: one process of 3 passes per measurement (2 passes for the default mode on FpML and all six), then 2 more processes for the warm repeats, 240 s a process. Python two-stage: one process of 3 passes (2 for all six), 300 s a process. Python default mode: one process, one pass. In this run one measurement went past its time limit: the ANTLR4 default-mode index on the two union sets was stopped at its 1,080 s time limit, but its benchmark JVM ran on for 2 minutes after the stop (until 11:32:35 UTC), beside the first 38 C# warm-repeat processes. So the two default-mode index measurements on the union sets are not measured, and those 38 C# processes are left out: the C# measurements they belong to keep the first process's runs; the n of each figure is in the cells log. Nothing else was dropped or cut short. Each JMH figure has its 99.9% interval. The tables give each process figure as the median of its runs, or the one value where there is one run; the minimum to maximum and n of every figure are in the cells log and in the Cells sheet of the workbook attached to the pull request that added this module (the workbook is not in the repository). Java cold is the median of 3 processes, except the 8 default-mode measurements on FpML 3.17.0, all six and the union sets (one process each). C# cold and Python cold are one run each, except C# cold for the default mode's walk on CDM 7.12.0 and its parse and walk on both DRR sets (median of 3 processes). C# warm is the median of the 2 later passes (6 for those five; 1 for the default mode on FpML 3.17.0 and all six); Python warm of 2 (1 on all six).

### Memory

Allocated per operation (JMH `-prof gc`, `gc.alloc.rate.norm`): every object the operation made, garbage included. Retained heap (Java: `totalMemory - freeMemory` after 3 x `System.gc()`; C#: `GC.GetTotalMemory(true)`) is read three times: before pass 1 (the baseline), after the last pass with its result held, and after the result is dropped (the floor; for Xtext link the resource set is dropped and the request caches cleared). The result (held) is retained minus floor: all that the result keeps alive, which for an ANTLR4 tree includes its tokens and, through them, the lexer and the file text. Floor minus baseline is what stays once the result is dropped: ANTLR4's ATN and DFA cache, and what Xtext keeps after a parse or link. The Xtext processes create the injector, with the grammar, before the baseline is read, so both are in the baseline. Each of the three readings of a measurement is the median of that reading over its processes (the one reading where there is one process), taken separately: held is the median retained heap minus the median floor, and floor minus baseline is the median floor minus the median baseline; neither is the median of each process's own difference. MiB in every table here is the bytes in the cells log divided by 1,048,576 (2^20); the 2 GiB heap limit is 2^31 bytes. Parse and walk measurements hold the trees, index measurements hold the index, Xtext parse holds the parse results and Xtext link holds the resource set. Java processes also print the JVM's own peak heap used (memory pool peaks). Peak working set is read from outside every process; for Java it depends on the heap limit (`-Xss64m -Xmx2g` for ANTLR4 and Xtext alike) and the collector. CPython gives no retained heap figure without tracemalloc, which would change the timing, so Python prints its working set at the end instead.

### Machine and versions

One run on one machine in normal use, with other programs running, on Windows 11. JDK Temurin 21.0.8, Maven 3.9.11, JMH 1.37; ANTLR tool 4.13.2 and the Java runtime 4.13.2; C# runtime Antlr4.Runtime.Standard 4.13.1 on .NET 8.0.22 (the parser generated by the 4.13.2 tool); Python 3.13.5 with antlr4-python3-runtime 4.13.2; Xtext 2.38.0 and EMF Ecore 2.36.0; `rune-lang` is this repository's own build of the measured code.

### Sets, scope and logs

Six model projects, one folder each: CDM 7.12.0 (148 files), CDM 8.0.0-dev.17 (151), DRR 8.0.0-dev.39 (300), DRR 8.0.0-upg.12 (300), FpML 3.17.0 (42), ISO 20022 2.14.0 (53), and all six together; plus the two union sets above. What is not measured is listed with its reason. Comparisons are only between measurements of the same kind on the same set. The figures are measured on the code of the pull request that added this module: between the run of record and the pull request as submitted, only `.md` files and comments in `RosettaParser.g4` changed. Every figure comes from the run of record: its log, the cells log (one row per figure, with the log and line it was read from) and the tables made from the cells log.

### Results

**Run of record**: the code of the pull request that added this module, 2026-12-04, 09:40 to 11:37 UTC (every figure below is a row of the
cells log, and the tables are made from it).

Java warm (JMH), average ms per operation (one operation = every file of the set), ± the 99.9% interval.

| Set | Xtext parse | ANTLR4 two-stage parse | ANTLR4 default parse | two-stage parse + walk | default parse + walk | two-stage parse + index | default parse + index |
|---|---|---|---|---|---|---|---|
| CDM 7.12.0 | 102.7 ± 2.6 | 33.7 ± 1.0 | 1,626.6 ± 937.2 | 60.0 ± 54.3 | 1,672.4 ± 600.4 | 65.3 ± 3.6 | 1,574.8 ± 287.9 |
| CDM 8.0.0-dev.17 | 100.2 ± 3.9 | 33.5 ± 1.4 | 1,908.7 ± 723.2 | 56.9 ± 19.7 | 1,449.4 ± 175.2 | 69.4 ± 33.9 | 1,361.3 ± 39.2 |
| DRR 8.0.0-dev.39 | 285.1 ± 4.6 | 83.9 ± 1.3 | 3,336.0 ± 729.4 | 125.1 ± 37.9 | 3,472.8 ± 1,168.2 | 157.6 ± 9.6 | 3,130.2 ± 57.7 |
| DRR 8.0.0-upg.12 | 296.9 ± 23.1 | 91.6 ± 25.2 | 3,111.2 ± 174.6 | 152.7 ± 81.3 | 3,546.2 ± 721.7 | 178.5 ± 59.6 | 3,224.2 ± 52.1 |
| FpML 3.17.0 | 37.2 ± 3.6 | 18.6 ± 9.4 | 21,014.4 ± 22,991.5 | 22.8 ± 9.1 | 21,075.8 ± 21,966.1 | 19.1 ± 1.9 | 19,932.6 ± 673.9 |
| ISO 20022 2.14.0 | 17.6 ± 1.2 | 9.09 ± 4.72 | 10.6 ± 4.7 | 9.65 ± 0.17 | 11.3 ± 2.2 | 10.2 ± 0.6 | 10.7 ± 0.7 |
| all six | 899.0 ± 162.4 | 266.5 ± 20.7 | 29,879.6 ± 1,839.4 | 364.4 ± 13.0 | 33,383.2 ± 54,565.3 | 494.0 ± 32.5 | 30,579.1 ± 3,500.2 |

Java warm (JMH), ms per operation: Xtext parse + link (every cross-reference resolved) beside ANTLR4 parse + index (names as written, not resolved). Not the same work.

| Set | Xtext parse + link | files with errors | unresolved proxies | ANTLR4 two-stage parse + index | ANTLR4 default parse + index |
|---|---|---|---|---|---|
| CDM 7.12.0 + FpML 3.17.0 | 21,096.7 ± 770.2 | 3 | 4 | 82.6 ± 9.9 | not measured |
| CDM 8.0.0-dev.17 + FpML 3.17.0 | 23,828.2 ± 6,317.5 | 3 | 4 | 81.8 ± 1.6 | not measured |
| FpML 3.17.0 | 1,145.8 ± 120.1 | 0 | 0 | 19.1 ± 1.9 | 19,932.6 ± 673.9 |
| ISO 20022 2.14.0 | 257.2 ± 4.9 | 0 | 0 | 10.2 ± 0.6 | 10.7 ± 0.7 |

Memory. Allocated: JMH -prof gc, MiB allocated per operation (garbage included). Held: Java cold process, retained heap with the result held minus the floor read after the result is dropped, MiB. Peak working set: the process, MiB, from outside (heap limit 2 GiB).

| Set | Work | Producer | allocated per op | held (retained minus floor) | JVM peak heap used | peak working set |
|---|---|---|---|---|---|---|
| CDM 7.12.0 | parse | Xtext | 134.3 | 32.9 | 133.6 | 332.8 |
| CDM 7.12.0 | parse | ANTLR4 two-stage | 68.6 | 49.8 | 94.7 | 275.5 |
| CDM 7.12.0 | parse | ANTLR4 default mode | 2,853.4 | 49.9 | 669.1 | 801.0 |
| CDM 7.12.0 | index | ANTLR4 two-stage | 97.3 | 4.7 | 117.5 | 303.9 |
| CDM 7.12.0 | index | ANTLR4 default mode | 2,881.9 | 4.7 | 623.1 | 792.5 |
| CDM 8.0.0-dev.17 | parse | Xtext | 133.7 | 32.7 | 131.8 | 338.0 |
| CDM 8.0.0-dev.17 | parse | ANTLR4 two-stage | 68.4 | 49.6 | 97.9 | 279.2 |
| CDM 8.0.0-dev.17 | parse | ANTLR4 default mode | 2,860.5 | 49.8 | 666.3 | 801.3 |
| CDM 8.0.0-dev.17 | index | ANTLR4 two-stage | 97.0 | 4.7 | 121.1 | 301.7 |
| CDM 8.0.0-dev.17 | index | ANTLR4 default mode | 2,756.6 | 4.7 | 622.8 | 794.6 |
| DRR 8.0.0-dev.39 | parse | Xtext | 345.5 | 82.8 | 240.1 | 460.4 |
| DRR 8.0.0-dev.39 | parse | ANTLR4 two-stage | 179.5 | 132.4 | 196.5 | 361.9 |
| DRR 8.0.0-dev.39 | parse | ANTLR4 default mode | 5,929.5 | 132.6 | 773.9 | 905.5 |
| DRR 8.0.0-dev.39 | index | ANTLR4 two-stage | 236.8 | 9.2 | 199.6 | 418.6 |
| DRR 8.0.0-dev.39 | index | ANTLR4 default mode | 5,986.4 | 9.2 | 633.7 | 838.0 |
| DRR 8.0.0-upg.12 | parse | Xtext | 345.6 | 82.8 | 243.5 | 456.2 |
| DRR 8.0.0-upg.12 | parse | ANTLR4 two-stage | 179.5 | 132.4 | 198.0 | 367.4 |
| DRR 8.0.0-upg.12 | parse | ANTLR4 default mode | 5,928.0 | 132.7 | 773.3 | 905.5 |
| DRR 8.0.0-upg.12 | index | ANTLR4 two-stage | 236.6 | 9.1 | 219.2 | 427.2 |
| DRR 8.0.0-upg.12 | index | ANTLR4 default mode | 5,984.9 | 9.2 | 636.9 | 844.9 |
| FpML 3.17.0 | parse | Xtext | 59.5 | 16.6 | 132.6 | 277.1 |
| FpML 3.17.0 | parse | ANTLR4 two-stage | 31.0 | 21.3 | 99.8 | 240.9 |
| FpML 3.17.0 | parse | ANTLR4 default mode | 28,234.9 | 21.3 | 641.2 | 753.8 |
| FpML 3.17.0 | link | Xtext | 716.9 | 36.8 | 382.9 | 668.8 |
| FpML 3.17.0 | index | ANTLR4 two-stage | 31.0 | 0.0 | 82.1 | 216.4 |
| FpML 3.17.0 | index | ANTLR4 default mode | 28,235.0 | 0.0 | 627.0 | 750.0 |
| ISO 20022 2.14.0 | parse | Xtext | 36.0 | 10.1 | 126.8 | 278.9 |
| ISO 20022 2.14.0 | parse | ANTLR4 two-stage | 17.4 | 12.2 | 30.7 | 169.5 |
| ISO 20022 2.14.0 | parse | ANTLR4 default mode | 17.4 | 12.2 | 30.7 | 173.6 |
| ISO 20022 2.14.0 | link | Xtext | 210.3 | 22.7 | 145.1 | 351.3 |
| ISO 20022 2.14.0 | index | ANTLR4 two-stage | 17.5 | 0.0 | 30.7 | 164.5 |
| ISO 20022 2.14.0 | index | ANTLR4 default mode | 17.5 | 0.0 | 31.7 | 172.3 |
| all six | parse | Xtext | 1,054.6 | 257.8 | 596.2 | 846.2 |
| all six | parse | ANTLR4 two-stage | 544.4 | 397.4 | 514.0 | 719.0 |
| all six | parse | ANTLR4 default mode | 47,644.0 | 398.7 | 1,079.7 | 1,113.1 |
| all six | index | ANTLR4 two-stage | 713.7 | 13.8 | 618.1 | 873.3 |
| all six | index | ANTLR4 default mode | 47,813.5 | 13.7 | 663.1 | 907.7 |
| CDM 7.12.0 + FpML 3.17.0 | link | Xtext | 11,059.3 | 140.7 | 821.2 | 1,005.3 |
| CDM 7.12.0 + FpML 3.17.0 | index | ANTLR4 two-stage | 128.4 | 4.6 | 183.7 | 391.8 |
| CDM 7.12.0 + FpML 3.17.0 | index | ANTLR4 default mode | not measured | 4.7 | 641.5 | 791.5 |
| CDM 8.0.0-dev.17 + FpML 3.17.0 | link | Xtext | 11,189.2 | 140.5 | 804.1 | 1,008.2 |
| CDM 8.0.0-dev.17 + FpML 3.17.0 | index | ANTLR4 two-stage | 128.1 | 4.6 | 186.5 | 409.4 |
| CDM 8.0.0-dev.17 + FpML 3.17.0 | index | ANTLR4 default mode | not measured | 4.7 | 642.2 | 784.7 |

Across targets, ms per pass over the set (file reading included). Cold = pass 1 in a new process; warm = later passes (median). Java cold is one pass per process; Java warm is JMH (table above). Peak working set in MiB with the passes that process ran.

| Set | Mode | Work | Java cold | C# cold | C# warm | Python cold | Python warm | peak WS Java / C# / Python (passes) |
|---|---|---|---|---|---|---|---|---|
| CDM 7.12.0 | two-stage | parse | 543.4 | 794.8 | 307.8 | 6,077.6 | 6,124.4 | 275.5 (1) / 204.8 (3) / 221.5 (3) |
| CDM 7.12.0 | two-stage | walk | 584.7 | 960.9 | 381.4 | 6,477.2 | 6,451.9 | 286.5 (1) / 204.4 (3) / 222.3 (3) |
| CDM 7.12.0 | two-stage | index | 632.7 | not measured | not measured | 6,628.8 | 6,109.6 | 303.9 (1) / not measured / 86.9 (3) |
| CDM 7.12.0 | default mode | parse | 1,955.8 | 2,932.8 | 1,994.0 | 74,151.5 | not measured | 801.0 (1) / 199.1 (3) / 208.8 (1) |
| CDM 7.12.0 | default mode | walk | 2,065.0 | 3,021.4 | 2,047.5 | 74,351.6 | not measured | 801.9 (1) / 199.3 (3) / 208.8 (1) |
| CDM 7.12.0 | default mode | index | 2,158.5 | not measured | not measured | 74,484.3 | not measured | 792.5 (1) / not measured / 208.8 (1) |
| CDM 8.0.0-dev.17 | two-stage | parse | 523.5 | 783.7 | 327.8 | 6,033.0 | 6,028.0 | 279.2 (1) / 204.6 (3) / 221.2 (3) |
| CDM 8.0.0-dev.17 | two-stage | walk | 551.7 | 949.6 | 338.6 | 6,387.7 | 6,388.7 | 276.5 (1) / 205.7 (3) / 221.6 (3) |
| CDM 8.0.0-dev.17 | two-stage | index | 671.8 | not measured | not measured | 6,561.7 | 6,076.7 | 301.7 (1) / not measured / 84.4 (3) |
| CDM 8.0.0-dev.17 | default mode | parse | 1,991.8 | 2,976.3 | 1,947.6 | not measured | not measured | 801.3 (1) / 177.3 (3) / not measured |
| CDM 8.0.0-dev.17 | default mode | walk | 2,143.4 | 3,065.4 | 1,951.4 | not measured | not measured | 798.2 (1) / 202.4 (3) / not measured |
| CDM 8.0.0-dev.17 | default mode | index | 2,240.9 | not measured | not measured | not measured | not measured | 794.6 (1) / not measured / not measured |
| DRR 8.0.0-dev.39 | two-stage | parse | 727.0 | 1,152.6 | 664.2 | 15,639.1 | 16,297.3 | 361.9 (1) / 320.0 (3) / 495.3 (3) |
| DRR 8.0.0-dev.39 | two-stage | walk | 745.1 | 1,302.2 | 722.9 | 15,588.7 | 16,611.9 | 371.4 (1) / 320.7 (3) / 495.0 (3) |
| DRR 8.0.0-dev.39 | two-stage | index | 915.5 | not measured | not measured | 15,219.3 | 15,103.0 | 418.6 (1) / not measured / 111.0 (3) |
| DRR 8.0.0-dev.39 | default mode | parse | 3,731.6 | 5,743.1 | 5,001.7 | not measured | not measured | 905.5 (1) / 341.5 (3) / not measured |
| DRR 8.0.0-dev.39 | default mode | walk | 3,930.8 | 5,826.9 | 4,999.0 | not measured | not measured | 904.9 (1) / 341.8 (3) / not measured |
| DRR 8.0.0-dev.39 | default mode | index | 4,124.6 | not measured | not measured | not measured | not measured | 838.0 (1) / not measured / not measured |
| DRR 8.0.0-upg.12 | two-stage | parse | 699.0 | 1,153.7 | 673.4 | 14,850.2 | 15,832.8 | 367.4 (1) / 318.2 (3) / 495.7 (3) |
| DRR 8.0.0-upg.12 | two-stage | walk | 726.2 | 1,241.3 | 781.4 | 15,381.6 | 16,560.2 | 357.3 (1) / 317.1 (3) / 495.6 (3) |
| DRR 8.0.0-upg.12 | two-stage | index | 934.9 | not measured | not measured | 15,516.5 | 15,225.1 | 427.2 (1) / not measured / 113.8 (3) |
| DRR 8.0.0-upg.12 | default mode | parse | 3,751.3 | 5,752.9 | 5,048.3 | not measured | not measured | 905.5 (1) / 415.6 (3) / not measured |
| DRR 8.0.0-upg.12 | default mode | walk | 4,013.4 | 5,836.2 | 5,037.6 | not measured | not measured | 903.7 (1) / 415.8 (3) / not measured |
| DRR 8.0.0-upg.12 | default mode | index | 4,107.1 | not measured | not measured | not measured | not measured | 844.9 (1) / not measured / not measured |
| FpML 3.17.0 | two-stage | parse | 432.8 | 400.3 | 138.3 | 2,880.3 | 2,593.0 | 240.9 (1) / 119.6 (3) / 149.0 (3) |
| FpML 3.17.0 | two-stage | walk | 417.1 | 389.2 | 192.8 | 2,994.3 | 2,568.4 | 234.0 (1) / 117.9 (3) / 149.0 (3) |
| FpML 3.17.0 | two-stage | index | 456.4 | not measured | not measured | 2,927.0 | 2,385.7 | 216.4 (1) / not measured / 75.8 (3) |
| FpML 3.17.0 | default mode | parse | 20,716.5 | 29,401.8 | 28,164.9 | not measured | not measured | 753.8 (1) / 120.9 (2) / not measured |
| FpML 3.17.0 | default mode | walk | 20,409.6 | 29,317.7 | 28,342.5 | not measured | not measured | 758.3 (1) / 121.0 (2) / not measured |
| FpML 3.17.0 | default mode | index | 20,684.2 | not measured | not measured | not measured | not measured | 750.0 (1) / not measured / not measured |
| ISO 20022 2.14.0 | two-stage | parse | 309.2 | 180.7 | 112.2 | 1,272.9 | 1,416.5 | 169.5 (1) / 79.0 (3) / 107.5 (3) |
| ISO 20022 2.14.0 | two-stage | walk | 306.4 | 181.2 | 114.0 | 1,324.8 | 1,444.5 | 176.5 (1) / 82.3 (3) / 108.0 (3) |
| ISO 20022 2.14.0 | two-stage | index | 355.9 | not measured | not measured | 1,360.1 | 1,345.8 | 164.5 (1) / not measured / 67.7 (3) |
| ISO 20022 2.14.0 | default mode | parse | 320.0 | 183.2 | 160.5 | 1,376.1 | not measured | 173.6 (1) / 79.2 (3) / 71.6 (1) |
| ISO 20022 2.14.0 | default mode | walk | 323.6 | 197.0 | 177.5 | 1,412.1 | not measured | 171.6 (1) / 79.1 (3) / 71.6 (1) |
| ISO 20022 2.14.0 | default mode | index | 338.9 | not measured | not measured | 1,415.8 | not measured | 172.3 (1) / not measured / 71.6 (1) |
| all six | two-stage | parse | 1,124.1 | 3,028.4 | 2,208.8 | 47,622.4 | 51,298.6 | 719.0 (1) / 1,188.6 (3) / 1,543.8 (2) |
| all six | two-stage | walk | 1,203.8 | 3,113.8 | 2,342.0 | 49,107.4 | 52,504.1 | 700.1 (1) / 1,189.0 (3) / 1,544.0 (2) |
| all six | two-stage | index | 1,545.4 | not measured | not measured | 48,181.0 | 49,135.3 | 873.3 (1) / not measured / 134.7 (2) |
| all six | default mode | parse | 30,689.3 | 43,044.5 | 42,689.1 | not measured | not measured | 1,113.1 (1) / 901.8 (2) / not measured |
| all six | default mode | walk | 29,875.8 | 44,076.6 | 44,008.6 | not measured | not measured | 1,117.7 (1) / 901.8 (2) / not measured |
| all six | default mode | index | 31,102.1 | not measured | not measured | not measured | not measured | 907.7 (1) / not measured / not measured |

The n and the minimum to maximum of each figure above: see Repetitions, the cells log and the Cells sheet of the workbook attached to the pull request that added this module (the workbook is not in the repository).

Not measured, with the reason:

- Xtext parse + walk and parse + index (Java warm, every set): Xtext is measured on parse and on parse + link; an index over its EMF model would be custom Java.
- Xtext parse + link on each CDM set alone (Java warm and cold): CDM imports `fpml.consolidated` (204 import lines in 43 files); see the union sets.
- Xtext parse + link on each DRR set (Java warm and cold): DRR imports `cdm` (451 import lines in DRR 8.0.0-dev.39, 452 in DRR 8.0.0-upg.12), `fpml` (8) and `iso20022` (31), separate projects not loaded in this run; which CDM version DRR builds against is not in its files.
- Xtext parse + link on all six (Java warm and cold): the six sets define the same namespaces twice (two CDM, two DRR), so they are not one model.
- ANTLR4 default-mode parse + index on the two union sets (Java warm): the run was stopped at its 1,080 s time limit, but its benchmark JVM ran on until 11:32:35 UTC beside the next measured process, so no result of the run stands.
- C# parse + index (both modes, every set): no C# port of the index; the Java and Python indexes are measured.
- Python in the default mode on CDM 8.0.0-dev.17, both DRR sets, FpML 3.17.0 and all six: not run for time (CDM 7.12.0 takes 74.5 s in this mode).

What the measurements show, in this run (each ratio is from a comparison line in the Comparisons sheet of the workbook named above):

- Parse, Java warm (JMH): ANTLR4 two-stage takes 0.29 to 0.52 times the time of Xtext's `IParser.parse` on the six sets and all six together, and
  allocates 0.48 to 0.52 times as much per operation. ANTLR4 default mode takes 0.60 times Xtext's time on ISO 20022 2.14.0
  and 10.48 to 565.60 times on the other six sets (the most on FpML 3.17.0).
- Parse, Java cold (one pass in a new process; the Xtext injector is created before the pass, outside its time):
  ANTLR4 two-stage takes 0.53 to 0.97 times Xtext's time on six sets and 1.04 times on FpML 3.17.0; ANTLR4 default
  mode takes 1.01 times on ISO 20022 2.14.0 and 2.56 to 49.76 times on the others.
- ANTLR4 parse + index against Xtext parse + link (a plain resource set with no index) on the same files (not the
  same work, see above), Java warm (JMH), ANTLR4 two-stage: Xtext's time is 25.14 to 291.32 times ANTLR4's, and it
  allocates 12.05 to 87.37 times as much. Java cold (one pass), ANTLR4 two-stage: Xtext's time is 32.04 and 32.08 times
  ANTLR4's on the two union sets; ANTLR4's is 0.17 and 0.25 times Xtext's on FpML 3.17.0 and ISO 20022 2.14.0.
- With and without the index, Java warm (JMH), ANTLR4 two-stage: parse + index takes 1.85 to 2.07 times parse alone on
  the CDM and DRR sets and on all six, and 1.03 and 1.13 times on FpML 3.17.0 and ISO 20022 2.14.0, which hold no functions or rules.
  In Python (two-stage, cold and warm) parse + index takes 0.91 to 1.09 times parse alone or parse + walk. Python cold is one run and Python warm the median of 2
  passes (1 on all six), so a Python ratio below 1 is not a saving.

## How the grammar was ported

It started from an ANTLR4 grammar written for the 9.83.0 language, then followed every commit that
touched `Rosetta.xtext` between tags `9.83.0` and `10.16.1`, one step per commit:

| Commit | Change ported |
|---|---|
| 72219839 (#1207) | `regulatoryReference` removed from document references |
| 8d32d067 (#1208) | deprecated segment names, `using standard`, rule `as "..."`, label `<path> as` removed |
| 319b48b6 (#1243) | `as` operation |
| e34db187 (#1244) | synonyms no longer attach to types, choices, attributes, enums; `synonym source` no longer a root element |
| 6dd3758f (#1251) | synonyms, mapping logic and synonym sources deleted; `rule source` single `extends`, no `enums`; `value` / `pattern` no longer keywords |
| 05dbfd4f (#1252) | no syntax change (`->>` cross-reference type only) |
| 5ed7142f (#1259) | `schema`; the `ingest`, `enrich` and `projection` transform annotations on functions |
| 1f4251cc (#1299) | annotations on `typeAlias` |
| fc6640a2 (#1381) | qualified names in annotation and transform references |
| faa26439 (#1393) | description on `schema` |

Then the check led to two corrections: parts that Xtext requires and the old grammar left optional (namespace
description after `:`, attribute cardinality, rule expression), and the expression rules, number literals and
keyword set, rewritten to follow Xtext's. Last, the expression layers became left-recursive
rules ([Left recursion](#left-recursion)), with the shape check added to compare grouping.
