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

import org.junit.jupiter.api.Test;

import com.regnosys.rosetta.config.RuneLicenseConfiguration;

class LicenseHeaderInserterTest {

	private final LicenseHeaderInserter inserter =
			new LicenseHeaderInserter(new RuneLicenseConfiguration("Apache-2.0", "Copyright 2021 FINOS"));

	@Test
	void javaGetsABlockComment() {
		assertEquals("/*\n * Copyright 2021 FINOS\n * SPDX-License-Identifier: Apache-2.0\n */\npackage a;\n",
				inserter.insert("a/B.java", "package a;\n").toString());
	}

	@Test
	void pythonGetsHashComments() {
		assertEquals("#\n# Copyright 2021 FINOS\n# SPDX-License-Identifier: Apache-2.0\n#\nx = 1\n",
				inserter.insert("a/b.py", "x = 1\n").toString());
	}

	@Test
	void theHeaderGoesAfterAShebang() {
		assertEquals("#!/bin/sh\n#\n# Copyright 2021 FINOS\n# SPDX-License-Identifier: Apache-2.0\n#\necho\n",
				inserter.insert("run.sh", "#!/bin/sh\necho\n").toString());
	}

	@Test
	void theHeaderGoesAfterAnXmlDeclaration() {
		assertEquals("<?xml version=\"1.0\"?>\n<!--\n  Copyright 2021 FINOS\n  SPDX-License-Identifier: Apache-2.0\n-->\n<a/>",
				inserter.insert("a.xml", "<?xml version=\"1.0\"?>\n<a/>").toString());
	}

	@Test
	void theExtensionIsMatchedWhateverItsCase() {
		assertEquals("/*\n * Copyright 2021 FINOS\n * SPDX-License-Identifier: Apache-2.0\n */\nlet a;",
				inserter.insert("A.TS", "let a;").toString());
	}

	@Test
	void aFormatWithoutCommentsIsLeftAlone() {
		assertEquals("{}", inserter.insert("schema.json", "{}").toString());
		assertEquals("data", inserter.insert("model.xlsx", "data").toString());
		assertEquals("data", inserter.insert("dir.java/README", "data").toString());
	}
}
