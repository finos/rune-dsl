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

package com.regnosys.rosetta.generator.license;

import com.google.common.io.Files;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Puts a model's copyright and SPDX licence identifier at the top of a generated file, in the
 * comment syntax its extension calls for. A file whose format has no comments, such as JSON, is
 * returned unchanged.
 */
public class LicenseHeaderInserter {

	private enum CommentStyle {
		SLASH_STAR("/*", " * ", " */"),
		DOUBLE_SLASH("//", "// ", "//"),
		HASH("#", "# ", "#"),
		DOUBLE_DASH("--", "-- ", "--"),
		ANGLE_BANG("<!--", "  ", "-->");

		private final String open;
		private final String linePrefix;
		private final String close;

		CommentStyle(String open, String linePrefix, String close) {
			this.open = open;
			this.linePrefix = linePrefix;
			this.close = close;
		}
	}

	/** A file type's comment style, and the text that would end or invalidate its comment early. */
	private record Syntax(CommentStyle style, List<String> commentBreakers) {
		static Syntax of(CommentStyle style, String... commentBreakers) {
			return new Syntax(style, List.of(commentBreakers));
		}
	}

	private static final char BOM = '\uFEFF';
	// PEP 263: an encoding declaration only counts on the first or second line.
	private static final Pattern PYTHON_ENCODING = Pattern.compile("[ \\t\\f]*#.*?coding[:=]");

	private static final Map<String, Syntax> SYNTAX_BY_EXTENSION = Map.ofEntries(
			// javac reads unicode escapes inside comments.
			Map.entry("java", Syntax.of(CommentStyle.SLASH_STAR, "*/", "\\u")),
			Map.entry("ts", Syntax.of(CommentStyle.SLASH_STAR, "*/")),
			Map.entry("js", Syntax.of(CommentStyle.SLASH_STAR, "*/")),
			// Scala and Kotlin block comments nest.
			Map.entry("scala", Syntax.of(CommentStyle.SLASH_STAR, "*/", "/*")),
			Map.entry("kt", Syntax.of(CommentStyle.SLASH_STAR, "*/", "/*")),
			Map.entry("cs", Syntax.of(CommentStyle.SLASH_STAR, "*/")),
			// Go ignores a //go:build constraint that follows a block comment.
			Map.entry("go", Syntax.of(CommentStyle.DOUBLE_SLASH)),
			Map.entry("groovy", Syntax.of(CommentStyle.SLASH_STAR, "*/")),
			Map.entry("py", Syntax.of(CommentStyle.HASH)),
			Map.entry("toml", Syntax.of(CommentStyle.HASH)),
			Map.entry("yml", Syntax.of(CommentStyle.HASH)),
			Map.entry("yaml", Syntax.of(CommentStyle.HASH)),
			Map.entry("properties", Syntax.of(CommentStyle.HASH)),
			Map.entry("sh", Syntax.of(CommentStyle.HASH)),
			Map.entry("daml", Syntax.of(CommentStyle.DOUBLE_DASH)),
			Map.entry("xml", Syntax.of(CommentStyle.ANGLE_BANG, "--")),
			Map.entry("xsd", Syntax.of(CommentStyle.ANGLE_BANG, "--")));

	private final List<String> lines;

	public LicenseHeaderInserter(SpdxLicense license) {
		Objects.requireNonNull(license);
		this.lines = List.of(license.copyright(), "SPDX-License-Identifier: " + license.identifier());
	}

	/**
	 * Returns {@code contents} with the header inserted, or unchanged when the file's type is not one
	 * this class knows the comment syntax of.
	 *
	 * @throws IllegalArgumentException when the licence text would end the file's comment early
	 */
	public CharSequence withHeader(String fileName, CharSequence contents) {
		Syntax syntax = SYNTAX_BY_EXTENSION.get(Files.getFileExtension(fileName).toLowerCase(Locale.ROOT));
		if (syntax == null) {
			return contents;
		}
		for (String breaker : syntax.commentBreakers()) {
			lines.stream().filter(line -> line.contains(breaker)).findFirst().ifPresent(line -> {
				throw new IllegalArgumentException("The licence text \"" + line + "\" contains \"" + breaker
						+ "\", which would break the comment header of " + fileName + ".");
			});
		}
		CommentStyle style = syntax.style();
		String text = contents.toString();
		String newline = text.contains("\r\n") ? "\r\n" : "\n";
		// A byte order mark, shebang, XML declaration or Python encoding declaration has to stay first.
		int firstLine = !text.isEmpty() && text.charAt(0) == BOM ? 1 : 0;
		int secondLine = lineEndAfter(text, firstLine);
		int insertAt = firstLine;
		if (text.startsWith("<?xml", firstLine)) {
			int declarationEnd = text.indexOf("?>", firstLine);
			insertAt = declarationEnd < 0 ? secondLine : skipNewline(text, declarationEnd + 2);
		} else if (style == CommentStyle.HASH && isPythonEncoding(text, secondLine)) {
			insertAt = lineEndAfter(text, secondLine);
		} else if (text.startsWith("#!", firstLine) || style == CommentStyle.HASH && isPythonEncoding(text, firstLine)) {
			insertAt = secondLine;
		}
		String separator = insertAt > firstLine && text.charAt(insertAt - 1) != '\n' ? newline : "";
		return text.substring(0, insertAt) + separator + header(style, newline) + text.substring(insertAt);
	}

	private static boolean isPythonEncoding(String text, int lineStart) {
		return PYTHON_ENCODING.matcher(text).region(lineStart, lineEndAfter(text, lineStart)).lookingAt();
	}

	private static int lineEndAfter(String text, int from) {
		int lineEnd = text.indexOf('\n', from);
		return lineEnd < 0 ? text.length() : lineEnd + 1;
	}

	private static int skipNewline(String text, int at) {
		if (text.startsWith("\r\n", at)) {
			return at + 2;
		}
		return text.startsWith("\n", at) ? at + 1 : at;
	}

	private String header(CommentStyle style, String newline) {
		StringBuilder header = new StringBuilder(style.open).append(newline);
		lines.forEach(line -> header.append(style.linePrefix).append(line).append(newline));
		header.append(style.close).append(newline);
		// Go reads a comment directly above the package clause as the package's documentation.
		if (style == CommentStyle.DOUBLE_SLASH) {
			header.append(newline);
		}
		return header.toString();
	}
}
