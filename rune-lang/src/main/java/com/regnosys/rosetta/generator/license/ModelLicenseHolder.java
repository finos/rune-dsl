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

import java.util.Optional;

import jakarta.inject.Singleton;

/**
 * The licence written as a header into every generated file. Empty unless a licence file was given,
 * see {@link com.regnosys.rosetta.RosettaStandaloneSetup#setLicenseFile}.
 */
@Singleton
public class ModelLicenseHolder {
	private volatile SpdxLicense license;

	public Optional<SpdxLicense> get() {
		return Optional.ofNullable(license);
	}

	/** Sets the licence, or with {@code null} removes it. */
	public void set(SpdxLicense license) {
		this.license = license;
	}
}
