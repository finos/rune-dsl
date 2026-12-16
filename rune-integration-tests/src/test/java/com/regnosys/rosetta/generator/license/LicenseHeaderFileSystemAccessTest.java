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

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.eclipse.xtext.generator.IFileSystemAccess;
import org.eclipse.xtext.generator.InMemoryFileSystemAccess;
import org.junit.jupiter.api.Test;

class LicenseHeaderFileSystemAccessTest {

	private final InMemoryFileSystemAccess target = new InMemoryFileSystemAccess();
	private final LicenseHeaderFileSystemAccess fsa = new LicenseHeaderFileSystemAccess(target,
			new LicenseHeaderInserter(new SpdxLicense("Apache-2.0", "Copyright 2021 FINOS")));

	@Test
	void aFileWrittenToANamedOutputGetsTheHeader() {
		fsa.generateFile("a/B.ts", IFileSystemAccess.DEFAULT_OUTPUT, "let a;");

		assertEquals("/*\n * Copyright 2021 FINOS\n * SPDX-License-Identifier: Apache-2.0\n */\nlet a;",
				target.readTextFile("a/B.ts", IFileSystemAccess.DEFAULT_OUTPUT).toString());
	}

	@Test
	void aFileWrittenToTheDefaultOutputGetsTheHeader() {
		fsa.generateFile("a/B.ts", "let a;");

		assertEquals("/*\n * Copyright 2021 FINOS\n * SPDX-License-Identifier: Apache-2.0\n */\nlet a;",
				target.readTextFile("a/B.ts").toString());
	}
}
