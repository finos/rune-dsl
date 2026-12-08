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

/**
 * A model's licence and copyright, as its {@code LICENSE.spdx} declares them.
 *
 * @param identifier the SPDX licence identifier, for example {@code Apache-2.0}
 * @param copyright  the copyright notice, for example {@code Copyright 2021 FINOS and CDM Participants}
 */
public record SpdxLicense(String identifier, String copyright) {
	public SpdxLicense {
		Objects.requireNonNull(identifier);
		Objects.requireNonNull(copyright);
	}
}
