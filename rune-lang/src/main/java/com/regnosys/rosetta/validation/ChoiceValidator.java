package com.regnosys.rosetta.validation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.common.collect.Iterables;
import jakarta.inject.Inject;

import org.eclipse.xtext.validation.Check;

import com.regnosys.rosetta.rosetta.simple.AnnotationRef;
import com.regnosys.rosetta.rosetta.simple.Attribute;
import com.regnosys.rosetta.rosetta.simple.Choice;
import com.regnosys.rosetta.types.RChoiceOption;
import com.regnosys.rosetta.types.RChoiceType;
import com.regnosys.rosetta.types.RDataType;
import com.regnosys.rosetta.types.RMetaAnnotatedType;
import com.regnosys.rosetta.types.RType;
import com.regnosys.rosetta.types.RObjectFactory;
import com.regnosys.rosetta.types.TypeSystem;
import com.regnosys.rosetta.types.builtin.RBuiltinTypeService;

import static com.regnosys.rosetta.rosetta.RosettaPackage.Literals.*;

public class ChoiceValidator  extends AbstractDeclarativeRosettaValidator {
	@Inject
	private RObjectFactory rObjectFactory;
	@Inject
	private RBuiltinTypeService builtins;
	@Inject
	private TypeSystem typeSystem;
    @Inject
    private CycleValidationHelper cycleValidationHelper;
	
	@Check
	public void checkChoiceHasNoMetadataAnnotations(Choice choice) {
		for (AnnotationRef ann : choice.getAnnotations()) {
			if ("metadata".equals(ann.getAnnotation().getName())) {
				Attribute attr = ann.getAttribute();
				String attrName = attr != null ? attr.getName() : "";
				String label = attrName.isEmpty() ? "[metadata]" : "[metadata " + attrName + "]";
				error(label + " annotations are not allowed on a choice type.", ann, null);
			}
		}
	}

	@Check
	public void checkCyclicOptions(Choice choice) {
        cycleValidationHelper.detectMultipleCycles(
                choice,
                c -> Iterables.filter(c.getOptions(), opt -> opt.getTypeCall().getType() instanceof Choice),
                opt -> (Choice) opt.getTypeCall().getType(),
                "includes",
                (opt, pathMsg) -> error("Cyclic option: " + pathMsg, opt, ROSETTA_NAMED__NAME)
        );
	}
	
	@Check
	public void checkChoiceOptionsDoNotOverlap(Choice choice) {
		RChoiceType t = rObjectFactory.buildRChoiceType(choice);
		Map<RMetaAnnotatedType, RChoiceOption> includedOptions = new HashMap<>();
		for (RChoiceOption opt: t.getOwnOptions()) {
			RType optType = typeSystem.stripFromTypeAliases(opt.getType().getRType());
			if (optType instanceof RChoiceType optChoice) {
				optChoice.getAllOptions().forEach(o -> includedOptions.put(o.getType(), opt));
			}
		}
		for (RChoiceOption opt: t.getOwnOptions()) {
			if (builtins.NOTHING.equals(opt.getType().getRType())) {
				continue;
			}
			RChoiceOption alreadyIncluded = includedOptions.put(opt.getType(), opt);
			if (alreadyIncluded != null) {
				String msg;
				if (alreadyIncluded.getType().equals(opt.getType())) {
					msg = "Duplicate option '" + opt.getType() + "'";
				} else {
					msg = "Option '" + opt.getType() + "' is already included by option '" + alreadyIncluded.getType() + "'";
				}
				error(msg, opt.getEObject(), null);
			}
		}
	}

	@Check
	public void checkNestedChoiceOptionsDoNotShareLeafTypes(Choice choice) {
		RChoiceType t = rObjectFactory.buildRChoiceType(choice);
		Map<Object, RChoiceOption> leafOwners = new HashMap<>();
		for (RChoiceOption opt: t.getOwnOptions()) {
			RType optType = typeSystem.stripFromTypeAliases(opt.getType().getRType());
			if (!(optType instanceof RChoiceType optChoice)) {
				continue;
			}
			for (RChoiceOption nested: optChoice.getAllOptions()) {
				Object serialisedType = getSerialisedType(nested);
				if (serialisedType == null) {
					continue;
				}
				RChoiceOption owner = leafOwners.putIfAbsent(serialisedType, opt);
				// Two options of the same type are already reported as a duplicate.
				if (owner != null && !typeSystem.stripFromTypeAliases(owner.getType().getRType()).equals(optType)) {
					warning("'" + nested.getEObject().getName() + "' is included by both '" + owner.getType() + "' and '" + opt.getType()
							+ "', so deserialisation cannot tell which one it came from", opt.getEObject(), null);
				}
			}
		}
		checkOwnOptionsDoNotShareSerialisedTypeWithNestedOptions(t);
	}

	/**
	 * An own option and an option of a nested choice that are serialised with the same `@type`, such as
	 * `string` and `string [metadata scheme]`, cannot be told apart by the serialiser. In a single choice
	 * the same clash is a duplicate attribute, so it is an error here too. Options of exactly the same
	 * type are skipped, because {@link #checkChoiceOptionsDoNotOverlap(Choice)} already reports them.
	 */
	private void checkOwnOptionsDoNotShareSerialisedTypeWithNestedOptions(RChoiceType t) {
		List<RChoiceOption> nestedChoiceOptions = new ArrayList<>();
		for (RChoiceOption opt: t.getOwnOptions()) {
			if (typeSystem.stripFromTypeAliases(opt.getType().getRType()) instanceof RChoiceType) {
				nestedChoiceOptions.add(opt);
			}
		}
		if (nestedChoiceOptions.isEmpty()) {
			return;
		}
		for (RChoiceOption opt: t.getOwnOptions()) {
			Object serialisedType = getSerialisedType(opt);
			if (serialisedType == null) {
				continue;
			}
			RChoiceOption clashOwner = null;
			RChoiceOption clash = null;
			boolean sameTypeIncluded = false;
			for (RChoiceOption nestedChoiceOpt: nestedChoiceOptions) {
				RChoiceType nestedChoice = (RChoiceType) typeSystem.stripFromTypeAliases(nestedChoiceOpt.getType().getRType());
				for (RChoiceOption nested: nestedChoice.getAllOptions()) {
					if (nested.getType().equals(opt.getType())) {
						sameTypeIncluded = true;
					} else if (clash == null && serialisedType.equals(getSerialisedType(nested))) {
						clashOwner = nestedChoiceOpt;
						clash = nested;
					}
				}
			}
			if (clash != null && !sameTypeIncluded) {
				error("Option '" + opt.getType() + "' and option '" + clash.getType() + "' included by '" + clashOwner.getType()
						+ "' are serialised with the same @type, so they cannot be told apart", opt.getEObject(), null);
			}
		}
	}

	/**
	 * What the serialiser writes as `@type` for an option: the type for a data type, and the option
	 * name otherwise, so aliases of one basic type are told apart while `number(digits: 3)` and
	 * `number(digits: 5)` are not. Returns {@code null} for a nested choice or {@code nothing}.
	 */
	private Object getSerialisedType(RChoiceOption opt) {
		RType type = typeSystem.stripFromTypeAliases(opt.getType().getRType());
		if (type instanceof RChoiceType || builtins.NOTHING.equals(type)) {
			return null;
		}
		return type instanceof RDataType ? type : opt.getEObject().getName();
	}
}
