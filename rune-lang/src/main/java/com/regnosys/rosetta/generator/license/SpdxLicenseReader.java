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
import java.util.List;
import java.util.Set;

/**
 * Reads a model's licence from an SPDX tag-value file such as {@code LICENSE.spdx}: its
 * {@code PackageLicenseDeclared} and {@code PackageCopyrightText}. Other tags are ignored.
 */
public class SpdxLicenseReader {
	private static final String LICENSE_TAG = "PackageLicenseDeclared";
	private static final String COPYRIGHT_TAG = "PackageCopyrightText";

	// SPDX's way of saying a value is not given.
	private static final Set<String> NO_VALUE = Set.of("NOASSERTION", "NONE");

	/**
	 * @throws IllegalArgumentException when the file lacks either tag, gives no value for it, or
	 *                                  gives one over several lines
	 * @throws UncheckedIOException     when the file cannot be read
	 */
	public SpdxLicense read(Path spdxFile) {
		List<String> lines;
		try {
			lines = Files.readAllLines(spdxFile, StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException("Cannot read the licence file " + spdxFile + ".", e);
		}
		return new SpdxLicense(requireTag(lines, LICENSE_TAG, spdxFile), requireTag(lines, COPYRIGHT_TAG, spdxFile));
	}

	private static String requireTag(List<String> lines, String tag, Path spdxFile) {
		String prefix = tag + ":";
		String value = lines.stream()
				.filter(line -> line.startsWith(prefix))
				.map(line -> line.substring(prefix.length()).trim())
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException(
						"The licence file " + spdxFile + " has no " + tag + "."));
		// A <text> value is the only kind that may span lines, and each value becomes one line of a header.
		if (value.startsWith("<text>")) {
			if (!value.endsWith("</text>")) {
				throw new IllegalArgumentException(
						tag + " in " + spdxFile + " spans several lines; a licence header needs it on one.");
			}
			value = value.substring("<text>".length(), value.length() - "</text>".length()).trim();
		}
		if (value.isEmpty() || NO_VALUE.contains(value)) {
			throw new IllegalArgumentException(
					"The licence file " + spdxFile + " gives no value for " + tag + ".");
		}
		return value;
	}
}
