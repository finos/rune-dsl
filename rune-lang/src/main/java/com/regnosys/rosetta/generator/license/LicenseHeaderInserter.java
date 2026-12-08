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
		SLASH_STAR("/*", " * ", " */", "*/"),
		// Go ignores a //go:build constraint that follows a block comment.
		DOUBLE_SLASH("//", "// ", "//", null),
		HASH("#", "# ", "#", null),
		DOUBLE_DASH("--", "-- ", "--", null),
		XML("<!--", "  ", "-->", "--");

		private final String open;
		private final String linePrefix;
		private final String close;
		// Text that would end or invalidate the comment early.
		private final String forbidden;

		CommentStyle(String open, String linePrefix, String close, String forbidden) {
			this.open = open;
			this.linePrefix = linePrefix;
			this.close = close;
			this.forbidden = forbidden;
		}
	}

	private static final char BOM = '\uFEFF';
	// PEP 263: an encoding declaration only counts on the first or second line.
	private static final Pattern PYTHON_ENCODING = Pattern.compile("^[ \\t\\f]*#.*?coding[:=]");

	private static final Map<String, CommentStyle> STYLE_BY_EXTENSION = Map.ofEntries(
			Map.entry("java", CommentStyle.SLASH_STAR),
			Map.entry("ts", CommentStyle.SLASH_STAR),
			Map.entry("js", CommentStyle.SLASH_STAR),
			Map.entry("scala", CommentStyle.SLASH_STAR),
			Map.entry("kt", CommentStyle.SLASH_STAR),
			Map.entry("cs", CommentStyle.SLASH_STAR),
			Map.entry("go", CommentStyle.DOUBLE_SLASH),
			Map.entry("groovy", CommentStyle.SLASH_STAR),
			Map.entry("py", CommentStyle.HASH),
			Map.entry("toml", CommentStyle.HASH),
			Map.entry("yml", CommentStyle.HASH),
			Map.entry("yaml", CommentStyle.HASH),
			Map.entry("properties", CommentStyle.HASH),
			Map.entry("sh", CommentStyle.HASH),
			Map.entry("daml", CommentStyle.DOUBLE_DASH),
			Map.entry("xml", CommentStyle.XML),
			Map.entry("xsd", CommentStyle.XML));

	private final List<String> lines;

	public LicenseHeaderInserter(SpdxLicense license) {
		Objects.requireNonNull(license);
		this.lines = List.of(license.copyright(), "SPDX-License-Identifier: " + license.identifier());
	}

	/**
	 * Returns {@code contents} with the header inserted, or unchanged when the file's format has no comments.
	 *
	 * @throws IllegalArgumentException when the licence text would end the file's comment early
	 */
	public CharSequence insert(String fileName, CharSequence contents) {
		CommentStyle style = styleOf(fileName);
		if (style == null) {
			return contents;
		}
		if (style.forbidden != null) {
			lines.stream().filter(line -> line.contains(style.forbidden)).findFirst().ifPresent(line -> {
				throw new IllegalArgumentException("The licence text \"" + line + "\" contains \"" + style.forbidden
						+ "\", which would break the comment header of " + fileName + ".");
			});
		}
		String text = contents.toString();
		String newline = text.contains("\r\n") ? "\r\n" : "\n";
		// A byte order mark, shebang, XML declaration or Python encoding declaration has to stay first.
		int insertAt = !text.isEmpty() && text.charAt(0) == BOM ? 1 : 0;
		if (text.startsWith("<?xml", insertAt)) {
			int declarationEnd = text.indexOf("?>", insertAt);
			insertAt = declarationEnd < 0 ? lineEndAfter(text, insertAt) : skipNewline(text, declarationEnd + 2);
		} else {
			if (text.startsWith("#!", insertAt)) {
				insertAt = lineEndAfter(text, insertAt);
			}
			if (style == CommentStyle.HASH && PYTHON_ENCODING.matcher(text.substring(insertAt)).lookingAt()) {
				insertAt = lineEndAfter(text, insertAt);
			}
		}
		String separator = insertAt > 0 && text.charAt(insertAt - 1) != '\n' && text.charAt(insertAt - 1) != BOM
				? newline : "";
		return text.substring(0, insertAt) + separator + header(style, newline) + text.substring(insertAt);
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
		return header.append(style.close).append(newline).toString();
	}

	private static CommentStyle styleOf(String fileName) {
		return STYLE_BY_EXTENSION.get(Files.getFileExtension(fileName).toLowerCase(Locale.ROOT));
	}
}
