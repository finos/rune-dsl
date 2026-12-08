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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SpdxLicenseReaderTest {

	private final SpdxLicenseReader reader = new SpdxLicenseReader();

	@TempDir
	Path tempDir;

	@Test
	void readsTheLicenceAndCopyrightAndIgnoresOtherTags() throws IOException {
		Path file = write("SPDXVersion: SPDX-2.3\n"
				+ "DataLicense: CC0-1.0\n"
				+ "\n"
				+ "PackageName: common-domain-model\n"
				+ "PackageLicenseConcluded: NOASSERTION\n"
				+ "PackageLicenseDeclared: Apache-2.0\n"
				+ "PackageCopyrightText: Copyright 2021 FINOS and CDM Participants\n");

		assertEquals(new SpdxLicense("Apache-2.0", "Copyright 2021 FINOS and CDM Participants"), reader.read(file));
	}

	@Test
	void aCopyrightInTextTagsIsUnwrapped() throws IOException {
		Path file = write("PackageLicenseDeclared: Apache-2.0\n"
				+ "PackageCopyrightText: <text>Copyright 2021 FINOS</text>\n");

		assertEquals("Copyright 2021 FINOS", reader.read(file).copyright());
	}

	@Test
	void aMissingTagIsNamedInTheError() throws IOException {
		Path file = write("PackageLicenseDeclared: Apache-2.0\n");

		IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> reader.read(file));
		assertTrue(e.getMessage().contains("has no PackageCopyrightText"), e.getMessage());
	}

	@Test
	void noAssertionIsNotALicence() throws IOException {
		Path file = write("PackageLicenseDeclared: NOASSERTION\n"
				+ "PackageCopyrightText: Copyright 2021 FINOS\n");

		IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> reader.read(file));
		assertTrue(e.getMessage().contains("no value for PackageLicenseDeclared"), e.getMessage());
	}

	@Test
	void aCopyrightOverSeveralLinesIsRejected() throws IOException {
		Path file = write("PackageLicenseDeclared: Apache-2.0\n"
				+ "PackageCopyrightText: <text>Copyright 2021 FINOS\n"
				+ "and others</text>\n");

		IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> reader.read(file));
		assertTrue(e.getMessage().contains("spans several lines"), e.getMessage());
	}

	@Test
	void aTagLineInsideAnotherTagsTextIsNotRead() throws IOException {
		Path file = write("PackageComment: <text>Older releases said\n"
				+ "PackageCopyrightText: Copyright 2018 ISDA\n"
				+ "</text>\n"
				+ "PackageLicenseDeclared: Apache-2.0\n"
				+ "PackageCopyrightText: Copyright 2021 FINOS\n");

		assertEquals("Copyright 2021 FINOS", reader.read(file).copyright());
	}

	@Test
	void whitespaceAroundATagIsIgnored() throws IOException {
		Path file = write("  PackageLicenseDeclared : Apache-2.0\n"
				+ "PackageCopyrightText:Copyright 2021 FINOS\n");

		assertEquals(new SpdxLicense("Apache-2.0", "Copyright 2021 FINOS"), reader.read(file));
	}

	@Test
	void theLicenceAndCopyrightComeFromTheFirstPackage() throws IOException {
		Path file = write("PackageName: model\n"
				+ "PackageLicenseDeclared: Apache-2.0\n"
				+ "PackageName: dependency\n"
				+ "PackageLicenseDeclared: MIT\n"
				+ "PackageCopyrightText: Copyright 2020 Someone Else\n");

		IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> reader.read(file));
		assertTrue(e.getMessage().contains("has no PackageCopyrightText"), e.getMessage());
	}

	@Test
	void paddingInsideTextTagsIsTrimmed() throws IOException {
		Path file = write("PackageLicenseDeclared: Apache-2.0\n"
				+ "PackageCopyrightText: <text>  Copyright 2021 FINOS  </text>\n");

		assertEquals("Copyright 2021 FINOS", reader.read(file).copyright());
	}

	@Test
	void aByteOrderMarkIsIgnored() throws IOException {
		Path file = write("\uFEFFPackageLicenseDeclared: Apache-2.0\n"
				+ "PackageCopyrightText: Copyright 2021 FINOS\n");

		assertEquals("Apache-2.0", reader.read(file).identifier());
	}

	@Test
	void aMissingFileFails() {
		assertThrows(UncheckedIOException.class, () -> reader.read(tempDir.resolve("LICENSE.spdx")));
	}

	private Path write(String contents) throws IOException {
		return Files.writeString(tempDir.resolve("LICENSE.spdx"), contents);
	}
}
