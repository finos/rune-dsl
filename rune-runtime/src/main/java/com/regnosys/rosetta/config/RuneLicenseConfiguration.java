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

package com.regnosys.rosetta.config;

import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * The licence a model is published under, written as a header into every file generated from it.
 * Configured as {@code model.license} in {@code rune-config.yml}:
 *
 * <pre>
 * model:
 *   name: Common Domain Model
 *   license:
 *     identifier: Apache-2.0
 *     copyright: Copyright 2021 FINOS and CDM Participants
 * </pre>
 */
public class RuneLicenseConfiguration {
	private final String identifier;
	private final String copyright;

	@JsonCreator
	public RuneLicenseConfiguration(
			@JsonProperty("identifier") String identifier,
			@JsonProperty("copyright") String copyright) {
		this.identifier = requireSingleLine(identifier, "identifier");
		this.copyright = requireSingleLine(copyright, "copyright");
	}

	// Each value becomes one line of a comment, so a line break would end the comment early.
	private static String requireSingleLine(String value, String field) {
		Objects.requireNonNull(value, "`model.license` needs a `" + field + "`.");
		String trimmed = value.trim();
		if (trimmed.isEmpty() || trimmed.contains("\n") || trimmed.contains("\r")) {
			throw new IllegalArgumentException(
					"`model.license." + field + "` must be one non-blank line, but was '" + value + "'.");
		}
		return trimmed;
	}

	/** The licence's SPDX identifier, for example {@code Apache-2.0}. */
	public String getIdentifier() {
		return identifier;
	}

	/** The copyright notice, written as given. */
	public String getCopyright() {
		return copyright;
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) {
			return true;
		}
		if (!(o instanceof RuneLicenseConfiguration)) {
			return false;
		}
		RuneLicenseConfiguration that = (RuneLicenseConfiguration) o;
		return identifier.equals(that.identifier) && copyright.equals(that.copyright);
	}

	@Override
	public int hashCode() {
		return Objects.hash(identifier, copyright);
	}
}
