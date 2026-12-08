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

import java.io.InputStream;

import org.eclipse.emf.common.util.URI;
import org.eclipse.xtext.generator.IFileSystemAccess2;
import org.eclipse.xtext.util.RuntimeIOException;

/**
 * Writes through to another file system access, with the model's licence header added to each text
 * file {@link LicenseHeaderInserter} knows the comment syntax of. Other files are written unchanged.
 */
public class LicenseHeaderFileSystemAccess implements IFileSystemAccess2 {
	private final IFileSystemAccess2 delegate;
	private final LicenseHeaderInserter inserter;

	public LicenseHeaderFileSystemAccess(IFileSystemAccess2 delegate, LicenseHeaderInserter inserter) {
		this.delegate = delegate;
		this.inserter = inserter;
	}

	@Override
	public void generateFile(String fileName, CharSequence contents) {
		delegate.generateFile(fileName, inserter.withHeader(fileName, contents));
	}

	@Override
	public void generateFile(String fileName, String outputConfigurationName, CharSequence contents) {
		delegate.generateFile(fileName, outputConfigurationName, inserter.withHeader(fileName, contents));
	}

	@Override
	public void generateFile(String fileName, InputStream content) throws RuntimeIOException {
		delegate.generateFile(fileName, content);
	}

	@Override
	public void generateFile(String fileName, String outputConfigurationName, InputStream content)
			throws RuntimeIOException {
		delegate.generateFile(fileName, outputConfigurationName, content);
	}

	@Override
	public void deleteFile(String fileName) {
		delegate.deleteFile(fileName);
	}

	@Override
	public void deleteFile(String fileName, String outputConfigurationName) {
		delegate.deleteFile(fileName, outputConfigurationName);
	}

	@Override
	public URI getURI(String fileName) {
		return delegate.getURI(fileName);
	}

	@Override
	public URI getURI(String fileName, String outputConfiguration) {
		return delegate.getURI(fileName, outputConfiguration);
	}

	@Override
	public boolean isFile(String path) throws RuntimeIOException {
		return delegate.isFile(path);
	}

	@Override
	public boolean isFile(String path, String outputConfigurationName) throws RuntimeIOException {
		return delegate.isFile(path, outputConfigurationName);
	}

	@Override
	public InputStream readBinaryFile(String fileName) throws RuntimeIOException {
		return delegate.readBinaryFile(fileName);
	}

	@Override
	public InputStream readBinaryFile(String fileName, String outputConfigurationName) throws RuntimeIOException {
		return delegate.readBinaryFile(fileName, outputConfigurationName);
	}

	@Override
	public CharSequence readTextFile(String fileName) throws RuntimeIOException {
		return delegate.readTextFile(fileName);
	}

	@Override
	public CharSequence readTextFile(String fileName, String outputConfigurationName) throws RuntimeIOException {
		return delegate.readTextFile(fileName, outputConfigurationName);
	}
}
