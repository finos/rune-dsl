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

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads a model's licence from an SPDX tag-value file such as {@code LICENSE.spdx}: the
 * {@code PackageLicenseDeclared} and {@code PackageCopyrightText} of its first package. Other tags
 * are ignored. Tags are read as the Python generator's {@code --license-file} reads them.
 */
public class SpdxLicenseReader {
	private static final String LICENSE_TAG = "PackageLicenseDeclared";
	private static final String COPYRIGHT_TAG = "PackageCopyrightText";
	private static final String PACKAGE_TAG = "PackageName";
	private static final String TEXT_OPEN = "<text>";
	private static final String TEXT_CLOSE = "</text>";

	// SPDX's way of saying a value is not given.
	private static final Set<String> NO_VALUE = Set.of("NOASSERTION", "NONE");

	/**
	 * @throws IllegalArgumentException when the file's first package lacks either tag, gives no value
	 *                                  for it, or gives one over several lines
	 * @throws UncheckedIOException     when the file cannot be read
	 */
	public SpdxLicense read(Path spdxFile) {
		List<String> lines;
		try {
			lines = Files.readAllLines(spdxFile, StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException("Cannot read the licence file " + spdxFile + ".", e);
		}
		Map<String, String> values = readFirstPackageValues(lines);
		return new SpdxLicense(readRequiredValue(values, LICENSE_TAG, spdxFile),
				readRequiredValue(values, COPYRIGHT_TAG, spdxFile));
	}

	// The first value of each tag, up to a second package. A <text> value is kept whole, however
	// many lines it spans, so a line inside it is never read as a tag.
	private static Map<String, String> readFirstPackageValues(List<String> lines) {
		Map<String, String> values = new HashMap<>();
		boolean inPackage = false;
		for (int i = 0; i < lines.size(); i++) {
			String line = i == 0 && lines.get(0).startsWith("﻿") ? lines.get(0).substring(1) : lines.get(i);
			int colon = line.indexOf(':');
			if (line.isBlank() || line.stripLeading().startsWith("#") || colon < 0) {
				continue;
			}
			String tag = line.substring(0, colon).strip();
			StringBuilder value = new StringBuilder(line.substring(colon + 1).strip());
			if (value.indexOf(TEXT_OPEN) == 0) {
				while (value.indexOf(TEXT_CLOSE) < 0 && i + 1 < lines.size()) {
					value.append('\n').append(lines.get(++i));
				}
			}
			if (tag.equals(PACKAGE_TAG)) {
				if (inPackage) {
					break;
				}
				inPackage = true;
			}
			values.putIfAbsent(tag, value.toString());
		}
		return values;
	}

	private static String readRequiredValue(Map<String, String> values, String tag, Path spdxFile) {
		String value = values.get(tag);
		if (value == null) {
			throw new IllegalArgumentException("The licence file " + spdxFile + " has no " + tag + ".");
		}
		if (value.startsWith(TEXT_OPEN)) {
			int close = value.indexOf(TEXT_CLOSE);
			if (close < 0) {
				throw new IllegalArgumentException(
						tag + " in " + spdxFile + " has no closing " + TEXT_CLOSE + ".");
			}
			value = value.substring(TEXT_OPEN.length(), close).strip();
		}
		// Each value becomes one line of a header.
		if (value.contains("\n")) {
			throw new IllegalArgumentException(
					tag + " in " + spdxFile + " spans several lines; a licence header needs it on one.");
		}
		if (value.isEmpty() || NO_VALUE.contains(value)) {
			throw new IllegalArgumentException(
					"The licence file " + spdxFile + " gives no value for " + tag + ".");
		}
		return value;
	}
}
