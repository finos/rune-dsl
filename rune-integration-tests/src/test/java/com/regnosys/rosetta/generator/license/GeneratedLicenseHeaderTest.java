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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.Map;

import javax.inject.Inject;

import org.eclipse.xtext.testing.InjectWith;
import org.eclipse.xtext.testing.extensions.InjectionExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import com.regnosys.rosetta.config.RuneLicenseConfiguration;
import com.regnosys.rosetta.config.RuneModelConfiguration;
import com.regnosys.rosetta.tests.RosettaTestInjectorProvider;
import com.regnosys.rosetta.tests.util.CodeGeneratorTestHelper;
import com.regnosys.rosetta.utils.RuneConfigurationHolder;

@ExtendWith(InjectionExtension.class)
@InjectWith(RosettaTestInjectorProvider.class)
class GeneratedLicenseHeaderTest {

	private static final String MODEL =
			"namespace demo.licence\n"
			+ "\n"
			+ "type Trade:\n"
			+ "    id string (1..1)\n";

	private static final String HEADER =
			"/*\n * Copyright 2021 FINOS and CDM Participants\n * SPDX-License-Identifier: Apache-2.0\n */\n";

	@Inject
	private CodeGeneratorTestHelper generatorTestHelper;
	@Inject
	private RuneConfigurationHolder configuration;

	@Test
	void everyGeneratedJavaFileStartsWithTheModelsLicence() {
		Map<String, String> code;
		try (RuneConfigurationHolder.Scope scope = configuration.overlay(config -> config.toBuilder()
				.model(new RuneModelConfiguration("Demo", Collections.emptyList(), null,
						new RuneLicenseConfiguration("Apache-2.0", "Copyright 2021 FINOS and CDM Participants")))
				.build())) {
			code = generatorTestHelper.generateCode(MODEL);
		}

		assertTrue(code.containsKey("demo.licence.Trade"), code.keySet().toString());
		code.forEach((className, source) ->
				assertTrue(source.startsWith(HEADER), className + " starts:\n" + source.substring(0, Math.min(120, source.length()))));
	}

	@Test
	void withoutALicenceTheGeneratedJavaIsUnchanged() {
		Map<String, String> code = generatorTestHelper.generateCode(MODEL);

		assertTrue(code.containsKey("demo.licence.Trade"), code.keySet().toString());
		code.forEach((className, source) ->
				assertFalse(source.contains("SPDX-License-Identifier"), className));
	}
}
