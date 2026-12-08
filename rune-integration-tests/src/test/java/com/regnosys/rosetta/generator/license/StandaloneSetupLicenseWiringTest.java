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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import org.eclipse.xtext.testing.GlobalRegistries;
import org.eclipse.xtext.testing.GlobalRegistries.GlobalStateMemento;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.google.inject.Binder;
import com.google.inject.Guice;
import com.google.inject.Injector;
import com.regnosys.rosetta.RosettaRuntimeModule;
import com.regnosys.rosetta.RosettaStandaloneSetup;

class StandaloneSetupLicenseWiringTest {

	private GlobalStateMemento stateBeforeSetup;

	@BeforeEach
	void rememberGlobalState() {
		stateBeforeSetup = GlobalRegistries.makeCopyOfGlobalState();
	}

	@AfterEach
	void restoreGlobalState() {
		stateBeforeSetup.restoreGlobalState();
	}

	/** A setup with its own module, as downstream generator setups have. */
	private static final class CustomModuleSetup extends RosettaStandaloneSetup {
		@Override
		public Injector createInjector() {
			return Guice.createInjector(new RosettaRuntimeModule() {
			});
		}
	}

	@Test
	void theLicenceReachesTheGeneratorThroughACustomCreateInjector() {
		SpdxLicense license = new SpdxLicense("Apache-2.0", "Copyright 2021 FINOS");

		Injector injector = new CustomModuleSetup().setLicense(license).createInjectorAndDoEMFRegistration();

		assertEquals(Optional.of(license), injector.getInstance(ModelLicenseHolder.class).get());
	}

	@Test
	void withoutALicenceThereIsNone() {
		Injector injector = new CustomModuleSetup().createInjectorAndDoEMFRegistration();

		assertFalse(injector.getInstance(ModelLicenseHolder.class).get().isPresent());
	}

	@Test
	void aLicenceThatCannotReachTheGeneratorFailsTheSetup() {
		RosettaStandaloneSetup setup = new RosettaStandaloneSetup() {
			@Override
			public Injector createInjector() {
				return Guice.createInjector(new RosettaRuntimeModule() {
					@Override
					public void configure(Binder binder) {
						super.configure(binder);
						binder.bind(ModelLicenseHolder.class).toProvider(ModelLicenseHolder::new);
					}
				});
			}
		};

		IllegalStateException e = assertThrows(IllegalStateException.class,
				() -> setup.setLicense(new SpdxLicense("Apache-2.0", "Copyright 2021 FINOS")).createInjectorAndDoEMFRegistration());
		assertTrue(e.getMessage().contains("ModelLicenseHolder is not bound as a singleton"), e.getMessage());
	}
}
