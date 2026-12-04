# Function breakdown: an index of a Rune project in Python

`breakdown.py` writes a JSON index of a project's `.rosetta` files: each function and each reporting or
eligibility rule, its expressions broken down into steps in the order they run, the attribute names it reads, and
for each attribute the functions and rules that read it. It uses only the Python3 parser generated from this
module's grammar and `antlr4-python3-runtime` 4.13.2. No JVM.

It is short because the expression rules of `RosettaParser.g4` are left-recursive (see the module README,
[Left recursion](../../README.md#left-recursion)). In the parse tree the operand of each step is the step's first
child, past nodes that only wrap one expression: in `a -> b then extract c` the first child of the `then` node
leads to the `-> b` node, whose first child is `a`. So the steps are the nodes down the left edge of the tree,
read from the bottom up, and `steps()` in `breakdown.py` is one `if` per kind of node. With Xtext the same index needs custom Java code over its EMF model classes, in a JVM.

## Run it

From this folder, with the ANTLR 4.13.2 tool jar:

```sh
pip install antlr4-python3-runtime==4.13.2
java -jar antlr-4.13.2-complete.jar -Dlanguage=Python3 -Xexact-output-dir -o gen \
    ../../src/main/antlr4/com/regnosys/rosetta/antlr4/RosettaLexer.g4 \
    ../../src/main/antlr4/com/regnosys/rosetta/antlr4/RosettaParser.g4
python breakdown.py /path/to/rosetta-source index.json
```

A file with syntax errors is left out and listed under `skipped`.

## The index

```
files, skipped                  how many .rosetta files were read; the files left out
entries.<namespace.name>        kind (function, reporting rule, eligibility rule), file, line,
                                reads (the attribute names it reads, sorted), expressions
  expressions[]                 name (alias x, set x, add x, condition c, rule), line, steps
    steps[]                     step number, kind, text, reads
readBy.<attribute>              the entries that read it, sorted
```

A step's kind is `input` (the value a chain starts from), `->` or `->>` (an attribute), the operator's words
(`filter`, `extract`, `only-element`, `exists`, `all =`, `and`, ...), `then` (with the function it applies in
`text`), or `if`. An operation with two operands (`and`, `=`, `contains`, `default`, ...) or a conditional is one
step, with its whole text.

`reads` holds the name after each `->` and `->>`. A name used without an arrow (an input, an alias, an
attribute of the implicit item as in `extract personRole`, a function or an enum value) appears in `text` but not
in `reads`; telling these apart needs the linker, which a syntax-only parser does not have. For the same reason
an enum value written `Enum -> VALUE` is counted as a name read.

The module README's left-recursion example, `a -> b -> c = 1 and d exists or f` as the alias of a one-function
file, gives one step: the top node is `or`, an operation with two operands, so the step is of kind `or` with the
whole text, and its `reads` are `b` and `c`.

`fixture/trade.rosetta` and `fixture/index.json` are a small input and its exact index.
`FunctionBreakdownTest` (in `src/test/java/.../example/`) builds the same index in Java, with a listener over the
Java parser, and fails unless it equals `fixture/index.json`, so the normal build runs it.

## One function from CDM 7.12.0

Lines 348 to 352 of `rosetta-source/src/main/rosetta/event-qualification-func.rosetta` are the body of the alias `beforePriceQuantityRateOnly` of the function `Qualify_OnDemandRateChange`:

```
        beforeTrade -> tradeLot only-element -> priceQuantity
            extract price
            then flatten
            then filter priceType = PriceTypeEnum -> InterestRate
            then extract value
```

Its node in the index (the function starts at line 333; its other ten expressions are left out, marked `...`):

```json
  "cdm.event.qualification.Qualify_OnDemandRateChange": {
   "kind": "function",
   "file": "rosetta-source/src/main/rosetta/event-qualification-func.rosetta",
   "line": 333,
   "reads": ["InterestRate", "after", "before", "collateral", "economicTerms", "instruction", "priceQuantity", "priceType", "product", "trade", "tradeLot"],
   "expressions": [
    ...
    {
     "name": "alias beforePriceQuantityRateOnly",
     "line": 348,
     "steps": [
      {"step": 1, "kind": "input", "text": "beforeTrade", "reads": []},
      {"step": 2, "kind": "->", "text": "tradeLot", "reads": ["tradeLot"]},
      {"step": 3, "kind": "only-element", "text": "only-element", "reads": []},
      {"step": 4, "kind": "->", "text": "priceQuantity", "reads": ["priceQuantity"]},
      {"step": 5, "kind": "extract", "text": "extract price", "reads": []},
      {"step": 6, "kind": "then", "text": "flatten", "reads": []},
      {"step": 7, "kind": "then", "text": "filter priceType = PriceTypeEnum -> InterestRate", "reads": ["InterestRate"]},
      {"step": 8, "kind": "then", "text": "extract value", "reads": []}
     ]
    },
    ...
```

The file writes one value per line; the lists above are joined onto one line to save space. Step 7 reads `InterestRate` because an enum value written `Enum -> VALUE` is counted as a name read (see above).

One query, which functions in `cdm.event.qualification` read `priceQuantity`:

```python
import json
ix = json.load(open("index.json", encoding="utf-8"))
readers = [n for n in ix["readBy"]["priceQuantity"] if n.startswith("cdm.event.qualification.")]
```

Answer: 3 functions (of 48 entries that read it), `cdm.event.qualification.Qualify_IndexTransition`, `cdm.event.qualification.Qualify_OnDemandRateChange` and `cdm.event.qualification.Qualify_StockSplit`. The lookup took under 0.1 ms; loading the index took about 11 ms.

## Figures

The index on the code of the pull request that added this module, from the JSON `breakdown.py` writes:

| Project | Files | Left out | Functions | Reporting rules | Eligibility rules | Steps | Index size |
|---|---:|---:|---:|---:|---:|---:|---:|
| DRR 8.0.0-dev.39 | 300 | 0 | 1,509 | 1,945 | 39 | 8,159 | 4,317,371 bytes |
| CDM 7.12.0 | 148 | 3 | 1,313 | 0 | 0 | 4,414 | 2,178,070 bytes |

The three CDM files left out are CDM test models that Xtext also rejects (module README, Measured result).

Time with and without the index, from the module's run of record on the same code, on one Windows 11 machine
(the module README's [Performance](../../README.md#performance) has the method and every set). Python times each
pass inside one process, file reading included: cold is pass 1 of one new process, warm the median of its 2 later
passes (the minimum to maximum and n of each figure are in the module's cells log). That holds for the two-stage
lines. The two 'Python cold, ANTLR4 default mode' lines come from one process with one pass, which parses each file
once: their parse + walk figure is the time of that parse plus the walk listener's time, and their parse + index
figure is the time of that parse plus the index listener's time, which includes assembling readBy after the last
file (module README, What is timed). Java warm is JMH, from
strings in memory. The name in code after a figure is its row in the module's cells log: the source (`jmh` for the JMH benchmark; `jproc`, `csproc` and `pyproc` for the Java, C# and Python process measurements), the parser (`xtext`, or `a4two` and `a4def` for ANTLR4 in the two-stage and the default mode), the work and the set. Each line names its two measurements:

- With / without index, Java warm (JMH), ANTLR4 two-stage, CDM 7.12.0: parse + index against parse: 65.3 ms/op (`jmh/a4two/index/cdm-7.12.0`) against 33.7 ms/op (`jmh/a4two/parse/cdm-7.12.0`): the first is 1.94 times the second.
- With / without index, Java warm (JMH), ANTLR4 two-stage, CDM 7.12.0: parse + index against parse + walk: 65.3 ms/op (`jmh/a4two/index/cdm-7.12.0`) against 60.0 ms/op (`jmh/a4two/walk/cdm-7.12.0`): the first is 1.09 times the second.
- With / without index, Java warm (JMH), ANTLR4 default mode, CDM 7.12.0: parse + index against parse: 1,574.8 ms/op (`jmh/a4def/index/cdm-7.12.0`) against 1,626.6 ms/op (`jmh/a4def/parse/cdm-7.12.0`): the first is 0.97 times the second.
- With / without index, Java warm (JMH), ANTLR4 default mode, CDM 7.12.0: parse + index against parse + walk: 1,574.8 ms/op (`jmh/a4def/index/cdm-7.12.0`) against 1,672.4 ms/op (`jmh/a4def/walk/cdm-7.12.0`): the first is 0.94 times the second.
- With / without index, Python warm, ANTLR4 two-stage, CDM 7.12.0: parse + index against parse: 6,109.6 ms (`pyproc/a4two/index/cdm-7.12.0`) against 6,124.4 ms (`pyproc/a4two/parse/cdm-7.12.0`): the first is 1.00 times the second.
- With / without index, Python warm, ANTLR4 two-stage, CDM 7.12.0: parse + index against parse + walk: 6,109.6 ms (`pyproc/a4two/index/cdm-7.12.0`) against 6,451.9 ms (`pyproc/a4two/walk/cdm-7.12.0`): the first is 0.95 times the second.
- With / without index, Python cold, ANTLR4 two-stage, CDM 7.12.0: parse + index against parse: 6,628.8 ms (`pyproc/a4two/index/cdm-7.12.0`) against 6,077.6 ms (`pyproc/a4two/parse/cdm-7.12.0`): the first is 1.09 times the second.
- With / without index, Python cold, ANTLR4 two-stage, CDM 7.12.0: parse + index against parse + walk: 6,628.8 ms (`pyproc/a4two/index/cdm-7.12.0`) against 6,477.2 ms (`pyproc/a4two/walk/cdm-7.12.0`): the first is 1.02 times the second.
- With / without index, Python cold, ANTLR4 default mode, CDM 7.12.0: parse + index against parse: 74,484.3 ms (`pyproc/a4def/index/cdm-7.12.0`) against 74,151.5 ms (`pyproc/a4def/parse/cdm-7.12.0`): the first is 1.00 times the second.
- With / without index, Python cold, ANTLR4 default mode, CDM 7.12.0: parse + index against parse + walk: 74,484.3 ms (`pyproc/a4def/index/cdm-7.12.0`) against 74,351.6 ms (`pyproc/a4def/walk/cdm-7.12.0`): the first is 1.00 times the second.
- With / without index, Java warm (JMH), ANTLR4 two-stage, DRR 8.0.0-dev.39: parse + index against parse: 157.6 ms/op (`jmh/a4two/index/drr-8.0.0-dev.39`) against 83.9 ms/op (`jmh/a4two/parse/drr-8.0.0-dev.39`): the first is 1.88 times the second.
- With / without index, Java warm (JMH), ANTLR4 two-stage, DRR 8.0.0-dev.39: parse + index against parse + walk: 157.6 ms/op (`jmh/a4two/index/drr-8.0.0-dev.39`) against 125.1 ms/op (`jmh/a4two/walk/drr-8.0.0-dev.39`): the first is 1.26 times the second.
- With / without index, Java warm (JMH), ANTLR4 default mode, DRR 8.0.0-dev.39: parse + index against parse: 3,130.2 ms/op (`jmh/a4def/index/drr-8.0.0-dev.39`) against 3,336.0 ms/op (`jmh/a4def/parse/drr-8.0.0-dev.39`): the first is 0.94 times the second.
- With / without index, Java warm (JMH), ANTLR4 default mode, DRR 8.0.0-dev.39: parse + index against parse + walk: 3,130.2 ms/op (`jmh/a4def/index/drr-8.0.0-dev.39`) against 3,472.8 ms/op (`jmh/a4def/walk/drr-8.0.0-dev.39`): the first is 0.90 times the second.
- With / without index, Python warm, ANTLR4 two-stage, DRR 8.0.0-dev.39: parse + index against parse: 15,103.0 ms (`pyproc/a4two/index/drr-8.0.0-dev.39`) against 16,297.3 ms (`pyproc/a4two/parse/drr-8.0.0-dev.39`): the first is 0.93 times the second.
- With / without index, Python warm, ANTLR4 two-stage, DRR 8.0.0-dev.39: parse + index against parse + walk: 15,103.0 ms (`pyproc/a4two/index/drr-8.0.0-dev.39`) against 16,611.9 ms (`pyproc/a4two/walk/drr-8.0.0-dev.39`): the first is 0.91 times the second.
- With / without index, Python cold, ANTLR4 two-stage, DRR 8.0.0-dev.39: parse + index against parse: 15,219.3 ms (`pyproc/a4two/index/drr-8.0.0-dev.39`) against 15,639.1 ms (`pyproc/a4two/parse/drr-8.0.0-dev.39`): the first is 0.97 times the second.
- With / without index, Python cold, ANTLR4 two-stage, DRR 8.0.0-dev.39: parse + index against parse + walk: 15,219.3 ms (`pyproc/a4two/index/drr-8.0.0-dev.39`) against 15,588.7 ms (`pyproc/a4two/walk/drr-8.0.0-dev.39`): the first is 0.98 times the second.
