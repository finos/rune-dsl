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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

class RuneLicenseConfigurationTest {

	private final RuneConfigurationService service = new RuneConfigurationService();

	@Test
	void licenceIsReadFromTheModelSectionAndSurvivesARoundtrip() throws IOException {
		RuneConfiguration config = service.readString(
				"model:\n"
				+ "  name: DEMO\n"
				+ "  license:\n"
				+ "    identifier: Apache-2.0\n"
				+ "    copyright: Copyright 2021 FINOS and CDM Participants\n");

		RuneLicenseConfiguration license = config.getModel().getLicense();
		assertEquals("Apache-2.0", license.getIdentifier());
		assertEquals("Copyright 2021 FINOS and CDM Participants", license.getCopyright());
		assertEquals(license, service.readString(service.writeString(config)).getModel().getLicense());
	}

	@Test
	void aModelWithoutALicenceHasNoneAndWritesNone() throws IOException {
		RuneConfiguration config = service.readString("model:\n  name: DEMO\n");

		assertNull(config.getModel().getLicense());
		assertFalse(service.writeString(config).contains("license"));
	}

	@Test
	void aLicenceWithoutACopyrightIsRejected() {
		IOException e = assertThrows(IOException.class, () -> service.readString(
				"model:\n"
				+ "  name: DEMO\n"
				+ "  license:\n"
				+ "    identifier: Apache-2.0\n"));

		assertTrue(e.getMessage().contains("`model.license` needs a `copyright`"), e.getMessage());
	}

	@Test
	void aValueSpanningSeveralLinesIsRejected() {
		assertThrows(IllegalArgumentException.class,
				() -> new RuneLicenseConfiguration("Apache-2.0", "Copyright 2021\nSomeone else"));
	}
}
