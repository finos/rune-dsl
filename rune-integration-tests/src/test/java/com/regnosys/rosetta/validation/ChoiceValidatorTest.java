package com.regnosys.rosetta.validation;

import java.util.List;

import com.regnosys.rosetta.tests.RosettaTestInjectorProvider;
import org.eclipse.xtext.testing.InjectWith;
import org.eclipse.xtext.testing.extensions.InjectionExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(InjectionExtension.class)
@InjectWith(RosettaTestInjectorProvider.class)
public class ChoiceValidatorTest extends AbstractValidatorTest {

	@Test
	public void testMetadataAnnotationsAreNotAllowedOnChoiceTypes() {
		assertIssues("""
				choice SomeChoice:
					[metadata key]
					OptionA
					OptionB

				type OptionA:

				type OptionB:
				""",
				"""
				ERROR (null) '[metadata key] annotations are not allowed on a choice type.' at 5:2, length 14, on AnnotationRef
				"""
		);
	}

	@Test
	public void testChoiceOptionsDoNotOverlap() {
		assertIssues("""
				choice Foo:
					Opt1
					Nested
				
				type Opt1:
				
				choice Nested:
					Opt1
					Opt2
				
				type Opt2:
				""",
				"""
				ERROR (null) 'Option 'Opt1' is already included by option 'Nested'' at 5:2, length 4, on ChoiceOption
				"""
		);
	}

	@Test
	public void testNestedChoiceOptionsSharingALeafTypeWarns() {
		assertIssues("""
				choice OuterChoice:
					LeftChoice
					RightChoice

				choice LeftChoice:
					Amount
					LeftOnly

				choice RightChoice:
					Amount
					RightOnly

				type Amount:

				type LeftOnly:

				type RightOnly:
				""",
				"""
				WARNING (null) ''Amount' is included by both 'LeftChoice' and 'RightChoice', so deserialisation cannot tell which one it came from' at 6:2, length 11, on ChoiceOption
				"""
		);
	}

	@Test
	public void testDeeplyNestedChoiceOptionsSharingALeafTypeWarns() {
		assertIssues("""
				choice OuterChoice:
					LeftChoice
					RightChoice

				choice LeftChoice:
					Inner
					LeftOnly

				choice Inner:
					Amount

				choice RightChoice:
					Amount

				type Amount:

				type LeftOnly:
				""",
				"""
				WARNING (null) ''Amount' is included by both 'LeftChoice' and 'RightChoice', so deserialisation cannot tell which one it came from' at 6:2, length 11, on ChoiceOption
				"""
		);
	}

	@Test
	public void testNestedChoiceOptionsWithDistinctLeafTypesDoNotWarn() {
		assertNoIssues("""
				choice OuterChoice:
					LeftChoice
					RightChoice

				choice LeftChoice:
					LeftOnly

				choice RightChoice:
					RightOnly

				type LeftOnly:

				type RightOnly:
				""");
	}

	@Test
	public void testNestedChoiceOptionsSharingADataTypeWrittenDifferentlyWarns() {
		assertIssues("""
				import other.*

				choice OuterChoice:
					LeftChoice
					RightChoice

				choice LeftChoice:
					Amount

				choice RightChoice:
					other.Amount
				""",
				List.of("""
					namespace other

					type Amount:
					"""
				),
				"""
				WARNING (null) ''other.Amount' is included by both 'LeftChoice' and 'RightChoice', so deserialisation cannot tell which one it came from' at 8:2, length 11, on ChoiceOption
				"""
		);
	}

	@Test
	public void testNestedChoiceOptionsWithDistinctAliasesOfTheSameTypeDoNotWarn() {
		assertNoIssues("""
				choice OuterChoice:
					LeftChoice
					RightChoice

				choice LeftChoice:
					AliasA

				choice RightChoice:
					AliasB

				typeAlias AliasA: string

				typeAlias AliasB: string
				""");
	}

	@Test
	public void testNestedChoiceOptionsSharingABasicTypeWithDifferentParametersWarns() {
		assertIssues("""
				choice OuterChoice:
					LeftChoice
					RightChoice

				choice LeftChoice:
					number(digits: 3)

				choice RightChoice:
					number(digits: 5)
				""",
				"""
				WARNING (null) ''number' is included by both 'LeftChoice' and 'RightChoice', so deserialisation cannot tell which one it came from' at 6:2, length 11, on ChoiceOption
				"""
		);
	}

	@Test
	public void testOwnOptionAndNestedOptionWithMetadataSharingABasicTypeIsAnError() {
		assertIssues("""
				choice Inner:
					string
					[metadata scheme]
					int

				choice Outer:
					string
					Inner
				""",
				"""
				ERROR (null) 'Option 'string' and option 'string with scheme' included by 'Inner' are serialised with the same @type, so they cannot be told apart' at 10:2, length 6, on ChoiceOption
				"""
		);
	}

	@Test
	public void testOwnOptionWithMetadataAndNestedOptionSharingABasicTypeIsAnError() {
		assertIssues("""
				choice Inner:
					string
					int

				choice Outer:
					string
					[metadata scheme]
					Inner
				""",
				"""
				ERROR (null) 'Option 'string with scheme' and option 'string' included by 'Inner' are serialised with the same @type, so they cannot be told apart' at 9:2, length 25, on ChoiceOption
				"""
		);
	}

	@Test
	public void testOwnOptionAndNestedReferenceOptionSharingADataTypeIsAnError() {
		assertIssues("""
				type Foo:
					[metadata key]
					a string (1..1)

				choice InnerData:
					Foo
					[metadata reference]
					int

				choice OuterData:
					Foo
					InnerData
				""",
				"""
				ERROR (null) 'Option 'Foo with key' and option 'Foo with key, reference' included by 'InnerData' are serialised with the same @type, so they cannot be told apart' at 14:2, length 3, on ChoiceOption
				"""
		);
	}

	@Test
	public void testOwnOptionAndDeeplyNestedOptionSharingASerialisedTypeIsAnError() {
		assertIssues("""
				choice Deepest:
					string
					[metadata scheme]
					int

				choice Middle:
					Deepest
					boolean

				choice Outer:
					string
					Middle
				""",
				"""
				ERROR (null) 'Option 'string' and option 'string with scheme' included by 'Middle' are serialised with the same @type, so they cannot be told apart' at 14:2, length 6, on ChoiceOption
				"""
		);
	}

	@Test
	public void testOwnOptionAliasAndNestedOptionOfTheAliasedBasicTypeDoNotClash() {
		assertNoIssues("""
				choice Inner:
					string
					[metadata scheme]
					int

				choice Outer:
					MyString
					Inner

				typeAlias MyString: string
				""");
	}

	@Test
	void checkReferenceToFullyKeyedChoiceIsValid() {
		assertNoIssues("""
				type A:
					[metadata key]
				
				type B:
					[metadata key]
				
				choice Foo:
					A
					B
				
				type TypeToUse:
					attr Foo (0..1)
						[metadata reference]
				""");
	}

	@Test
	void checkReferenceToChoiceWithUnkeyedLeafIsInvalid() {
		assertIssues("""
				type A:
					[metadata key]
				
				type B:
				
				choice Foo:
					A
					B
				
				type TypeToUse:
					attr Foo (0..1)
						[metadata reference]
				""",
				"""
				ERROR (null) 'Choice 'Foo' cannot be a [metadata reference] target: every option type must be annotated with [metadata key]' at 14:7, length 3, on Attribute
				"""
			);
	}

	@Test
	public void testNoCircularReferenceInChoiceOptions() {
		assertIssues("""
				choice Foo:
					Opt1
					Bar

				type Opt1:

				choice Bar:
					Foo
				""",
			"""
			ERROR (null) 'Option 'Opt1' is already included by option 'Bar'' at 5:2, length 4, on ChoiceOption
			ERROR (null) 'Cyclic option: Foo includes Bar includes Foo' at 6:2, length 3, on ChoiceOption
			ERROR (null) 'Duplicate option 'Bar'' at 6:2, length 3, on ChoiceOption
			ERROR (null) 'Cyclic option: Bar includes Foo includes Bar' at 11:2, length 3, on ChoiceOption
			ERROR (null) 'Duplicate option 'Foo'' at 11:2, length 3, on ChoiceOption
			"""
			);
	}

	@Test
	void testDeepFeatureKeyFailsWhenNotAllLeavesAreKeyed() {
		assertIssues("""
				metaType key string

				type B:
					[metadata key]
					field string (1..1)

				type C:
					field string (1..1)

				choice A:
					B
					C

				func MyFunc:
					inputs:
						a A (1..1)
					output:
						result string (0..1)
					set result:
						a ->> key
				""",
				"""
						ERROR (org.eclipse.xtext.diagnostics.Diagnostic.Linking) 'Couldn't resolve reference to RosettaFeature 'key'.' at 23:9, length 3, on RosettaDeepFeatureCall
						""");
	}

	@Test
	void testDeepFeatureKeyFailsWhenANestedLeafIsUnkeyed() {
		assertIssues("""
				metaType key string

				type B:
					[metadata key]
					field string (1..1)

				type C:
					field string (1..1)

				type D:
					[metadata key]
					field string (1..1)

				choice Inner:
					B
					C

				choice A:
					Inner
					D

				func MyFunc:
					inputs:
						a A (1..1)
					output:
						result string (0..1)
					set result:
						a ->> key
				""",
				"""
						ERROR (org.eclipse.xtext.diagnostics.Diagnostic.Linking) 'Couldn't resolve reference to RosettaFeature 'key'.' at 31:9, length 3, on RosettaDeepFeatureCall
						""");
	}

	@Test
	void testDeepFeatureKeyFailsWhenChoiceIsEmpty() {
		assertIssues("""
				metaType key string

				choice A:

				func MyFunc:
					inputs:
						a A (1..1)
					output:
						result string (0..1)
					set result:
						a ->> key
				""",
				"""
						ERROR (org.eclipse.xtext.diagnostics.Diagnostic.Linking) 'Couldn't resolve reference to RosettaFeature 'key'.' at 14:9, length 3, on RosettaDeepFeatureCall
						""");
	}

	@Test
	void testDeepFeatureCallOnCyclicChoiceProducesLinkingErrorNotStackOverflow() {
		assertIssues("""
				choice CyclicA:
					CyclicB

				choice CyclicB:
					CyclicA

				func MyFunc:
					inputs:
						a CyclicA (1..1)
					output:
						result string (0..1)
					set result:
						a ->> someField
				""", """
				ERROR (null) 'Cyclic option: CyclicA includes CyclicB includes CyclicA' at 5:2, length 7, on ChoiceOption
				ERROR (null) 'Duplicate option 'CyclicB'' at 5:2, length 7, on ChoiceOption
				ERROR (null) 'Cyclic option: CyclicB includes CyclicA includes CyclicB' at 8:2, length 7, on ChoiceOption
				ERROR (null) 'Duplicate option 'CyclicA'' at 8:2, length 7, on ChoiceOption
				ERROR (org.eclipse.xtext.diagnostics.Diagnostic.Linking) 'Couldn't resolve reference to RosettaFeature 'someField'.' at 16:9, length 9, on RosettaDeepFeatureCall
				""");
	}

	@Test
	public void testChoiceAliasOfNestedChoiceOptionsDoNotOverlap() {
		assertIssues("""
				choice Outer:
					InnerAlias
					TargetOpt

				typeAlias InnerAlias: Inner

				choice Inner:
					TargetOpt
					Sibling

				type TargetOpt:

				type Sibling:
				""",
				"""
				ERROR (null) 'Option 'TargetOpt' is already included by option 'InnerAlias'' at 6:2, length 9, on ChoiceOption
				"""
		);
	}

	@Test
	public void supportDeprecatedAnnotationOnChoice() {
		assertIssues("""
			choice FooDeprecated:
			 [deprecated]
				string
				int

			func Foo:
				output:
					result FooDeprecated (1..1)

				set result:
					FooDeprecated { string: "My string", ... }
			""", """
				INFO (null) 'FooDeprecated is deprecated' at 11:10, length 13, on TypeCall
				INFO (null) 'FooDeprecated is deprecated' at 14:3, length 13, on TypeCall
				""");
	}
}
