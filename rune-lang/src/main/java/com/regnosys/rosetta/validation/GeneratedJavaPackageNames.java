package com.regnosys.rosetta.validation;

import java.util.Set;

/**
 * Names that the Java generator uses for the sub-packages it creates inside each namespace,
 * such as {@code <namespace>.functions} for functions and {@code <namespace>.meta} for meta classes.
 * <p>
 * A type or enum with one of these names is generated as a class in {@code <namespace>}, which hides the
 * sub-package of the same name, so javac can no longer resolve imports from it. Keep this list in sync with
 * the {@code child(...)} calls in {@code JavaTypeTranslator}.
 */
public final class GeneratedJavaPackageNames {
	public static final Set<String> RESERVED = Set.of(
			"functions",
			"labels",
			"meta",
			"metafields",
			"reports",
			"util",
			"validation"
	);

	private GeneratedJavaPackageNames() {
	}

	public static boolean isReserved(String name) {
		return name != null && RESERVED.contains(name);
	}

	public static String reservedNameMessage(String kind, String name) {
		return kind + " name '" + name + "' is reserved, because the generated Java code uses it as the name of a package in this namespace";
	}
}
