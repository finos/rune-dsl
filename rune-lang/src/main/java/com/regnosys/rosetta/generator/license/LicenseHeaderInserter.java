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

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import com.regnosys.rosetta.config.RuneLicenseConfiguration;

/**
 * Puts a model's copyright and SPDX licence identifier at the top of a generated file, in the
 * comment syntax its extension calls for. A file whose format has no comments, such as JSON, is
 * returned unchanged.
 */
public class LicenseHeaderInserter {

	private enum CommentStyle {
		SLASH_STAR("/*", " * ", " */"),
		HASH("#", "# ", "#"),
		DOUBLE_DASH("--", "-- ", "--"),
		XML("<!--", "  ", "-->");

		private final String open;
		private final String linePrefix;
		private final String close;

		CommentStyle(String open, String linePrefix, String close) {
			this.open = open;
			this.linePrefix = linePrefix;
			this.close = close;
		}
	}

	private static final Map<String, CommentStyle> STYLE_BY_EXTENSION = Map.ofEntries(
			Map.entry("java", CommentStyle.SLASH_STAR),
			Map.entry("ts", CommentStyle.SLASH_STAR),
			Map.entry("js", CommentStyle.SLASH_STAR),
			Map.entry("scala", CommentStyle.SLASH_STAR),
			Map.entry("kt", CommentStyle.SLASH_STAR),
			Map.entry("cs", CommentStyle.SLASH_STAR),
			Map.entry("go", CommentStyle.SLASH_STAR),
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

	public LicenseHeaderInserter(RuneLicenseConfiguration license) {
		Objects.requireNonNull(license);
		this.lines = List.of(license.getCopyright(), "SPDX-License-Identifier: " + license.getIdentifier());
	}

	/** Returns {@code contents} with the header inserted, or unchanged when the file's format has no comments. */
	public CharSequence insert(String fileName, CharSequence contents) {
		CommentStyle style = styleOf(fileName);
		if (style == null) {
			return contents;
		}
		String text = contents.toString();
		// A shebang or XML declaration has to stay on the first line.
		int insertAt = 0;
		if (text.startsWith("#!") || text.startsWith("<?xml")) {
			int lineEnd = text.indexOf('\n');
			insertAt = lineEnd < 0 ? text.length() : lineEnd + 1;
		}
		String separator = insertAt > 0 && text.charAt(insertAt - 1) != '\n' ? "\n" : "";
		return text.substring(0, insertAt) + separator + header(style) + text.substring(insertAt);
	}

	private String header(CommentStyle style) {
		StringBuilder header = new StringBuilder(style.open).append('\n');
		lines.forEach(line -> header.append(style.linePrefix).append(line).append('\n'));
		return header.append(style.close).append('\n').toString();
	}

	private static CommentStyle styleOf(String fileName) {
		int dot = fileName.lastIndexOf('.');
		if (dot < 0 || dot < fileName.lastIndexOf('/')) {
			return null;
		}
		return STYLE_BY_EXTENSION.get(fileName.substring(dot + 1).toLowerCase(Locale.ROOT));
	}
}
