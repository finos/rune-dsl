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
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class LicenseHeaderInserterTest {

	private final LicenseHeaderInserter inserter =
			new LicenseHeaderInserter(new SpdxLicense("Apache-2.0", "Copyright 2021 FINOS"));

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

	@Test
	void theHeaderGoesAfterAnXmlDeclarationOnTheSameLineAsTheRootElement() {
		assertEquals("<?xml version=\"1.0\"?>\n<!--\n  Copyright 2021 FINOS\n  SPDX-License-Identifier: Apache-2.0\n-->\n<a>\n</a>",
				inserter.insert("a.xml", "<?xml version=\"1.0\"?><a>\n</a>").toString());
	}

	@Test
	void aByteOrderMarkStaysFirst() {
		assertEquals("\uFEFF<?xml version=\"1.0\"?>\n<!--\n  Copyright 2021 FINOS\n  SPDX-License-Identifier: Apache-2.0\n-->\n<a/>",
				inserter.insert("a.xml", "\uFEFF<?xml version=\"1.0\"?>\n<a/>").toString());
	}

	@Test
	void aPythonEncodingDeclarationStaysWithinTheFirstTwoLines() {
		assertEquals("#!/usr/bin/env python\n# -*- coding: latin-1 -*-\n#\n# Copyright 2021 FINOS\n# SPDX-License-Identifier: Apache-2.0\n#\nx = 1\n",
				inserter.insert("a.py", "#!/usr/bin/env python\n# -*- coding: latin-1 -*-\nx = 1\n").toString());
	}

	@Test
	void goGetsLineCommentsSoBuildConstraintsStillApply() {
		assertEquals("//\n// Copyright 2021 FINOS\n// SPDX-License-Identifier: Apache-2.0\n//\n//go:build linux\n",
				inserter.insert("a.go", "//go:build linux\n").toString());
	}

	@Test
	void theFilesLineEndingsAreKept() {
		assertEquals("/*\r\n * Copyright 2021 FINOS\r\n * SPDX-License-Identifier: Apache-2.0\r\n */\r\npackage a;\r\n",
				inserter.insert("a/B.java", "package a;\r\n").toString());
	}

	@Test
	void aCopyrightThatWouldEndTheCommentFails() {
		LicenseHeaderInserter closing = new LicenseHeaderInserter(new SpdxLicense("MIT", "Copyright A */ B"));
		assertThrows(IllegalArgumentException.class, () -> closing.insert("a/B.java", "package a;"));
		LicenseHeaderInserter dashes = new LicenseHeaderInserter(new SpdxLicense("MIT", "Copyright 2021--2024 A"));
		assertThrows(IllegalArgumentException.class, () -> dashes.insert("a.xml", "<a/>"));
		assertEquals("#\n# Copyright 2021--2024 A\n# SPDX-License-Identifier: MIT\n#\nx\n", dashes.insert("a.py", "x\n").toString());
	}
}
