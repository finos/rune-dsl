# Copyright 2026 REGnosys
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

"""Index of a Rune project: each function and rule, its expressions as steps in run order, the attributes it reads,
and for each attribute the functions and rules that read it. Usage: python breakdown.py <folder> <index.json>"""
import json, os, sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "gen"))
from antlr4 import CommonTokenStream, FileStream, ParserRuleContext, ParseTreeWalker, PredictionMode
from antlr4.error.ErrorStrategy import BailErrorStrategy
from antlr4.error.Errors import ParseCancellationException
from RosettaLexer import RosettaLexer
from RosettaParser import RosettaParser as P
from RosettaParserListener import RosettaParserListener


def parse(path):  # SLL first; the default prediction mode only for a file SLL cannot parse
    parser = P(CommonTokenStream(RosettaLexer(FileStream(path, encoding="utf-8"))))
    parser._interp.predictionMode, default = PredictionMode.SLL, parser._errHandler
    parser._errHandler = BailErrorStrategy()
    try:
        return parser.rosettaModel()
    except ParseCancellationException:
        parser.reset()
        parser._interp.predictionMode, parser._errHandler = PredictionMode.LL, default
        tree = parser.rosettaModel()
        return None if parser.getNumberOfSyntaxErrors() else tree  # a file with syntax errors is left out


def text(c):  # the source text of a node, white space collapsed
    return " ".join(c.start.getInputStream().getText(c.start.start, c.stop.stop).split()) if c else ""


CALLS = (P.FeatureCallContext, P.DeepFeatureCallContext, P.ConditionalFeatureCallContext,
         P.ConditionalDeepFeatureCallContext)  # ->, ->> (after a conditional too)
POSTFIX = (P.PostfixContext, P.ConditionalPostfixContext)  # exists, count, extract, ...: an operator after an operand


def reads(c):  # the attribute names read inside a node, in source order: the name after each -> and ->>
    names = [n for k in c.getChildren() if isinstance(k, ParserRuleContext) for n in reads(k)]
    call = isinstance(c, CALLS + (P.OnlyExistsFeatureCallContext,))
    return names + [c.validID().getText()] if call and c.validID() else names


def step(kind, c):
    return {"kind": kind, "text": text(c), "reads": reads(c) if c else []}


def words(c):  # the operator words of a node: its own tokens and modifiers, not its operands
    modifiers = (P.CardinalityModifierContext, P.ExistsModifierContext)
    return " ".join(k.getText() for k in c.getChildren()
                    if isinstance(k, modifiers) or not isinstance(k, ParserRuleContext) and k.getText() not in ",{}")


def steps(e):
    """The steps of an expression in run order. In the left-recursive tree the operand of a step is its first child,
    so the steps are the nodes down the left edge, read from the bottom up."""
    if isinstance(e, P.ThenContext):
        return steps(e.expression()) + [step("then", e.implicitInlineFunction())]
    if isinstance(e, CALLS):
        name = text(e.validID())
        return steps(e.getChild(0)) + [dict(step(e.getChild(1).getText(), e.validID()), reads=[name] if name else [])]
    if isinstance(e, POSTFIX + (P.UnaryWithoutLeftContext,)):
        operand = steps(e.getChild(0)) if isinstance(e, POSTFIX) else []
        return operand + [step(words(e.unaryOperator()), e.unaryOperator())]
    if isinstance(e, (P.ExpressionWithAsKeyContext, P.OrExpressionContext, P.BinaryContext, P.PrimaryContext,
                      P.ConditionalContext)) \
            or isinstance(e, P.BinaryOperationContext) and e.getChildCount() == 1:
        return steps(e.getChild(0))
    if isinstance(e, P.BinaryOperationContext):
        return [step(e.binaryOperator()[-1].start.text, e)]
    if isinstance(e, P.PrimaryExpressionContext):
        return steps(e.expression()) if e.LPAREN() else [step("input", e)]
    return [step("if" if isinstance(e, P.ConditionalExpressionContext) else words(e), e)]  # and, =, +, ...: one step


class Index(RosettaParserListener):  # adds an entry for each function and rule of one file
    def __init__(self, file, entries):
        self.file, self.entries = file, entries

    def enterRosettaModel(self, m):
        self.namespace = m.qualifiedName().getText() if m.qualifiedName() else m.STRING().getText()[1:-1]

    def add(self, kind, ctx, name, exprs):
        out = [{"name": n, "line": e.start.line, "steps": [dict(step=i + 1, **s) for i, s in enumerate(steps(e))]}
               for n, e in exprs]
        lineage = sorted({r for x in out for s in x["steps"] for r in s["reads"]})
        self.entries[self.namespace + "." + name] = {"kind": kind, "file": self.file, "line": ctx.start.line,
                                                     "reads": lineage, "expressions": out}

    def enterFunction(self, f):
        exprs = [("alias " + a.validID().getText(), a.expression()) for a in f.shortcutDeclaration()]
        exprs += [(" ".join([o.getChild(0).getText(), o.validID().getText(), text(o.segment())]).strip(),
                   o.expressionWithAsKey()) for o in f.operation()]
        exprs += [(("condition " + text(c.validID())).strip(), c.expression()) for c in f.condition() + f.postCondition()]
        self.add("function", f, f.validID(0).getText(), exprs)

    def enterRosettaRule(self, r):
        kind = ("reporting" if r.REPORTING() else "eligibility") + " rule"
        self.add(kind, r, r.validID().getText(), [("rule", r.expression())])


def index(folder):
    files, skipped, entries, read_by = 0, [], {}, {}
    for d, _, names in sorted(os.walk(folder)):
        for f in sorted(x for x in names if x.endswith(".rosetta")):
            path, files = os.path.join(d, f), files + 1
            rel, tree = os.path.relpath(path, folder).replace(os.sep, "/"), parse(path)
            if tree:
                ParseTreeWalker().walk(Index(rel, entries), tree)
            else:
                skipped.append(rel)
    for name in sorted(entries):
        for r in entries[name]["reads"]:
            read_by.setdefault(r, []).append(name)
    return {"files": files, "skipped": skipped, "entries": dict(sorted(entries.items())),
            "readBy": dict(sorted(read_by.items()))}


if __name__ == "__main__":
    with open(sys.argv[2], "w", encoding="utf-8", newline="\n") as out:
        out.write(json.dumps(index(sys.argv[1]), indent=1) + "\n")
