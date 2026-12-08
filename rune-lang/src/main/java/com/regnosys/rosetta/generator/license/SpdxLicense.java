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

import java.util.Objects;

/** A model's licence and copyright, as its {@code LICENSE.spdx} declares them. */
public final class SpdxLicense {
	private final String identifier;
	private final String copyright;

	/**
	 * @param identifier the SPDX licence identifier, for example {@code Apache-2.0}
	 * @param copyright  the copyright notice, for example {@code Copyright 2021 FINOS and CDM Participants}
	 */
	public SpdxLicense(String identifier, String copyright) {
		this.identifier = Objects.requireNonNull(identifier);
		this.copyright = Objects.requireNonNull(copyright);
	}

	public String getIdentifier() {
		return identifier;
	}

	public String getCopyright() {
		return copyright;
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) {
			return true;
		}
		if (!(o instanceof SpdxLicense)) {
			return false;
		}
		SpdxLicense that = (SpdxLicense) o;
		return identifier.equals(that.identifier) && copyright.equals(that.copyright);
	}

	@Override
	public int hashCode() {
		return Objects.hash(identifier, copyright);
	}

	@Override
	public String toString() {
		return identifier + ", " + copyright;
	}
}
