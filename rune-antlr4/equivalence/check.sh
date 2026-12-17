#!/usr/bin/env bash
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

# Generate the ANTLR4 parser (Java target), compile the equivalence check with javac and run it.
# Usage: equivalence/check.sh <file holding the rune-lang classpath> <ANTLR 4.13.2 tool classpath> [Equivalence args...]
# --set / --exclude paths are resolved against the caller's working directory. The known differences in
# equivalence/expected-differences.txt are always passed. Generated and compiled files go to equivalence/local/.
# Exit code: 0 when every check holds, 1 otherwise.
set -euo pipefail
xcp=$(tr -d '\r\n' < "$1"); tcp=$2; shift 2
abspath() { (cd "$1" && (pwd -W 2>/dev/null || pwd)); }
here=$(abspath "$(dirname "$0")")
module=$(abspath "$here/..")
case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) sep=';' ;; *) sep=':' ;; esac
g=$module/src/main/antlr4/com/regnosys/rosetta/antlr4
out=$here/local
rm -rf "$out/gen" "$out/classes" && mkdir -p "$out/gen" "$out/classes"
echo "ANTLR tool output (warnings and errors; empty when clean):"
java -cp "$tcp" org.antlr.v4.Tool -Xexact-output-dir -o "$out/gen" -package com.regnosys.rosetta.antlr4 "$g/RosettaLexer.g4" "$g/RosettaParser.g4" 2>&1
echo "ANTLR tool: done"
javac -nowarn -encoding UTF-8 -d "$out/classes" -cp "$xcp$sep$tcp" "$out"/gen/*.java \
    "$module/src/test/java/com/regnosys/rosetta/antlr4/equivalence/Equivalence.java" \
    "$module/src/test/java/com/regnosys/rosetta/antlr4/equivalence/ExpressionShape.java"
java -Xss64m -cp "$out/classes$sep$xcp$sep$tcp" com.regnosys.rosetta.antlr4.equivalence.Equivalence \
    --expected "$here/expected-differences.txt" "$@"
