package com.regnosys.rosetta.validation;

import com.regnosys.rosetta.tests.RosettaTestInjectorProvider;
import org.eclipse.xtext.testing.InjectWith;
import org.eclipse.xtext.testing.extensions.InjectionExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(InjectionExtension.class)
@InjectWith(RosettaTestInjectorProvider.class)
public class ConditionValidatorTest extends AbstractValidatorTest {
    @Test
    void shouldGenerateNoConditionNameWarning() {
        assertIssues("""
				type Foo:
					x string (0..1)

					condition:
						x exists
				""", """
                WARNING (RosettaIssueCodes.invalidName) 'Condition name should be specified' at 7:2, length 21, on Condition
                """);
    }

    @Test
    void shouldGenerateConditionNameInvalidCaseWarning() {
        assertIssues("""
				type Foo:
					x string (0..1)

					condition xExists:
						x exists
				""", """
                WARNING (RosettaIssueCodes.invalidCase) 'Condition name should start with a capital' at 7:12, length 7, on Condition
                """);
    }

	@Test
	void shouldGenerateConditionNameInvalidCaseWarningCanBeSuppressed() {
		assertNoIssues("""
				type Foo:
					x string (0..1)

					condition xExists:
					  [suppressWarnings capitalisation]
						x exists
				""");
	}

	@Test
	void shouldGenerateDuplicateConditionNameWarningForType() {
		assertIssues("""
				type Foo:
					x string (0..1)
					y string (0..1)

					condition Bar:
						x exists

					condition Bar:
						y exists
				""", """
				WARNING (RosettaIssueCodes.duplicateConditionName) 'Duplicate condition 'Bar' in type 'Foo': only one of them is evaluated' at 8:12, length 3, on Condition
				WARNING (RosettaIssueCodes.duplicateConditionName) 'Duplicate condition 'Bar' in type 'Foo': only one of them is evaluated' at 11:12, length 3, on Condition
				""");
	}

	@Test
	void shouldGenerateDuplicateConditionNameWarningForNamesThatDifferOnlyInCase() {
		assertIssues("""
				type Foo:
					x string (0..1)
					y string (0..1)

					condition Bar:
						x exists

					condition BAR:
						y exists
				""", """
				WARNING (RosettaIssueCodes.duplicateConditionName) 'Conditions 'BAR' and 'Bar' in type 'Foo' differ only in case: their generated classes clash on case-insensitive file systems' at 8:12, length 3, on Condition
				WARNING (RosettaIssueCodes.duplicateConditionName) 'Conditions 'Bar' and 'BAR' in type 'Foo' differ only in case: their generated classes clash on case-insensitive file systems' at 11:12, length 3, on Condition
				""");
	}

	@Test
	void shouldGenerateDuplicateConditionNameWarningForChoiceAndOtherConditionInSameType() {
		assertIssues("""
				type Foo:
					x string (0..1)
					y string (0..1)

					condition Choice:
						one-of

					condition Choice:
						x exists
				""", """
				WARNING (RosettaIssueCodes.duplicateConditionName) 'Duplicate condition 'Choice' in type 'Foo': only one of them is evaluated' at 8:12, length 6, on Condition
				WARNING (RosettaIssueCodes.duplicateConditionName) 'Duplicate condition 'Choice' in type 'Foo': only one of them is evaluated' at 11:12, length 6, on Condition
				""");
	}

	@Test
	void shouldGenerateDuplicateConditionNameWarningForTypeAlias() {
		assertIssues("""
				typeAlias Foo: string

					condition Bar:
						item count > 1

					condition Bar:
						item count < 5
				""", """
				WARNING (RosettaIssueCodes.duplicateConditionName) 'Duplicate condition 'Bar' in type 'Foo': only one of them is evaluated' at 6:12, length 3, on Condition
				WARNING (RosettaIssueCodes.duplicateConditionName) 'Duplicate condition 'Bar' in type 'Foo': only one of them is evaluated' at 9:12, length 3, on Condition
				""");
	}

	@Test
	void shouldGenerateDuplicateConditionNameWarningForFunction() {
		assertIssues("""
				func Foo:
					inputs:
						x string (0..1)
					output:
						result string (0..1)

					condition Bar:
						x exists

					condition Bar:
						x exists

					set result:
						x
				""", """
				WARNING (RosettaIssueCodes.duplicateConditionName) 'Duplicate condition 'Bar' in function 'Foo'' at 10:12, length 3, on Condition
				WARNING (RosettaIssueCodes.duplicateConditionName) 'Duplicate condition 'Bar' in function 'Foo'' at 13:12, length 3, on Condition
				""");
	}

	@Test
	void shouldGenerateDuplicateConditionNameWarningForFunctionPostCondition() {
		assertIssues("""
				func Foo:
					inputs:
						x string (0..1)
					output:
						result string (0..1)

					set result:
						x

					post-condition Bar:
						result exists

					post-condition Bar:
						result exists
				""", """
				WARNING (RosettaIssueCodes.duplicateConditionName) 'Duplicate post-condition 'Bar' in function 'Foo'' at 13:17, length 3, on Condition
				WARNING (RosettaIssueCodes.duplicateConditionName) 'Duplicate post-condition 'Bar' in function 'Foo'' at 16:17, length 3, on Condition
				""");
	}

	@Test
	void shouldNotGenerateDuplicateConditionNameWarningForConditionAndPostConditionWithSameName() {
		assertNoIssues("""
				func Foo:
					inputs:
						x string (0..1)
					output:
						result string (0..1)

					condition Bar:
						x exists

					set result:
						x

					post-condition Bar:
						result exists
				""");
	}

	@Test
	void shouldGenerateDuplicateConditionNameWarningWhenShadowingInheritedCondition() {
		assertIssues("""
				type Foo:
					x string (0..1)

					condition Bar:
						x exists

				type Sub extends Foo:
					y string (0..1)

					condition Bar:
						y exists
				""", """
				WARNING (RosettaIssueCodes.duplicateConditionName) 'Condition 'Bar' has the same name as a condition inherited from type 'Foo': it does not override it, both are evaluated' at 13:12, length 3, on Condition
				""");
	}

	@Test
	void shouldGenerateDuplicateConditionNameWarningWhenShadowingConditionOfIndirectSuperType() {
		assertIssues("""
				type Foo:
					x string (0..1)

					condition Bar:
						x exists

				type Middle extends Foo:

				type Sub extends Middle:
					y string (0..1)

					condition BAR:
						y exists
				""", """
				WARNING (RosettaIssueCodes.duplicateConditionName) 'Condition 'BAR' differs only in case from condition 'Bar' inherited from type 'Foo': it does not override it, both are evaluated' at 15:12, length 3, on Condition
				""");
	}

	@Test
	void shouldGenerateDuplicateConditionNameWarningWhenShadowingInheritedChoiceCondition() {
		assertIssues("""
				type Foo:
					x string (0..1)
					y string (0..1)

					condition Choice:
						optional choice x, y

				type Sub extends Foo:
					z string (0..1)
					w string (0..1)

					condition Choice:
						optional choice z, w
				""", """
				WARNING (RosettaIssueCodes.duplicateConditionName) 'Condition 'Choice' has the same name as a condition inherited from type 'Foo': it does not override it, both are evaluated' at 15:12, length 6, on Condition
				""");
	}

	@Test
	void shouldNotGenerateDuplicateConditionNameWarningForUnrelatedTypes() {
		assertNoIssues("""
				type Foo:
					x string (0..1)

					condition Bar:
						x exists

				type Other:
					y string (0..1)

					condition Bar:
						y exists
				""");
	}
}
