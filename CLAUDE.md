# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

Rune DSL is a domain-specific language (DSL) for modelling data and business logic in the financial markets' industry (used heavily for regulatory reporting). The repo defines the language grammar **and** a code generator that turns a Rune model into executable Java. It is an [Xtext](https://www.eclipse.org/Xtext/) 2.38 project built with EMF/Xcore. The DSL is historically named "Rosetta" — the Java package root is `com.regnosys.rosetta` and the grammar is `Rosetta.xtext`.

## Build & test

Requires **Java 21** strictly (enforced as `[21,22)`). Verify with `mvn -v`.

```bash
mvn clean install              # full build of all modules (runs grammar gen + codegen + tests)
mvn -pl rune-lang -am install  # build one module and its dependencies
mvn -o ...                     # offline, once dependencies are cached
```

Run tests:

```bash
mvn test -pl rune-integration-tests                       # one module's tests (most tests live here)
mvn test -pl rune-integration-tests -Dtest=ClassNameTest  # a single test class
mvn test -pl rune-integration-tests -Dtest=ClassNameTest#methodName  # a single method
```

Checkstyle is enforced during the build (`checkstyle.xml`); a violation fails the build.

### Generated sources — do not edit

Several source roots are **generated and git-ignored**; never edit files under them, edit the grammar/generator inputs instead and rebuild:

- `**/emf-gen/` — EMF model classes generated from the Xcore/`.xtext` model
- `**/src-gen/` — Xtext infrastructure (parser, lexer, scoping stubs)

The grammar lives at `rune-lang/src/main/java/com/regnosys/rosetta/Rosetta.xtext`. It is processed by the MWE2 workflow `GenerateRosetta.mwe2`, which runs automatically in Maven's `generate-sources` phase. After changing the grammar you must rebuild (`mvn -pl rune-lang generate-sources` or a full build) to regenerate the parser and EMF classes.

### The ANTLR4 grammar in rune-antlr4

`rune-antlr4` holds an ANTLR4 grammar that follows `Rosetta.xtext`, which stays the source of truth. When you change `Rosetta.xtext`, make the same change in `rune-antlr4/src/main/antlr4/com/regnosys/rosetta/antlr4/RosettaLexer.g4` (keywords) and `RosettaParser.g4` (rules), with no actions. Add a case under `rune-antlr4/equivalence/cases/`, or in `ExpressionShapeTest` for an operator. Then run:

```bash
mvn -pl rune-antlr4 -am test
```

`EquivalenceTest` fails when the two parsers disagree on a case or on a `.rosetta` file of this repository, and its message says what to port. The steps, the mapping from Xtext to ANTLR4 and a checklist are in `rune-antlr4/MAINTAINING.md`.

## Module layout

- **rune-lang** (artifact `rune-lang`, "Rune DSL SDK") — the core. Grammar, EMF model, plus the meat of the language under `com.regnosys.rosetta`: `validation` (model validators), `scoping` (name resolution), `types` (type system / type inference), `generator/java` (the Java code generator — `object`, `function`, `expression`, `condition`, `enums`, `reports`, etc.), `formatting2` (the auto-formatter), `parsing`, `serialization`, `derivedstate`, `interpreter`.
- **rune-antlr4**: an ANTLR4 grammar that follows `Rosetta.xtext`, and a test that compares the two parsers; see the section above.
- **rune-runtime** — runtime library the generated Java depends on at execution time.
- **rune-testing** — shared test utilities/fixtures for model and generator tests.
- **rune-integration-tests** — where the bulk of tests live (grammar parsing, validation, code generation regression, formatting). Test models/expectations sit under `src/test/resources/` (e.g. `generation-regression-tests/`).
- **rune-ide** — Language Server (LSP) implementation for editor integration.
- **rune-maven-plugin** — Maven plugin that runs Rune code generation in downstream model builds.
- **rune-tools** — standalone scripts.
- **rune-profiling** — profiling harness.
- **rune-xcore-plugin-dependencies** — packaging module supplying Xcore plugin dependencies to the build.

## Notes

- IntelliJ has limited Xtext support: it can't edit `.xtext` or run `GenerateRosetta.mwe2` — let Maven handle those and edit/run regular Java there. The repo carries no Eclipse project configuration. See `README.md` for IntelliJ setup and troubleshooting.
- This is a FINOS project; contributions require a CLA and go through PRs (see `CONTRIBUTING.md`).
- Raise pull requests from a fork: push the branch to your own fork (in a clone of the fork, usually the `origin` remote) and open the PR against `finos/rune-dsl`, never pushing a branch to `finos/rune-dsl` itself. `CONTRIBUTING.md` requires this of everyone, maintainers included — write access does not exempt you, and a PR whose head is `finos/rune-dsl` has to be closed and re-raised.
