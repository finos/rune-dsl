package com.regnosys.rosetta.validation.names;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableMap;
import com.regnosys.rosetta.builtin.RosettaBuiltinsService;
import com.regnosys.rosetta.rosetta.RosettaPackage;
import com.regnosys.rosetta.rosetta.RosettaTypeWithConditions;
import com.regnosys.rosetta.rosetta.simple.Condition;
import com.regnosys.rosetta.rosetta.simple.Data;
import com.regnosys.rosetta.rosetta.simple.Function;
import com.regnosys.rosetta.rosetta.simple.SimplePackage;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.eclipse.emf.ecore.EClass;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EStructuralFeature;
import org.eclipse.xtext.resource.IEObjectDescription;
import org.eclipse.xtext.resource.ISelectable;
import org.eclipse.xtext.validation.NamesAreUniqueValidationHelper;
import org.eclipse.xtext.validation.ValidationMessageAcceptor;

import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static com.regnosys.rosetta.resource.RosettaResourceDescriptionStrategy.IN_OVERRIDDEN_NAMESPACE;

@Singleton // Singleton because Xtext's default implementation is a singleton too.
public class RosettaNamesAreUniqueValidationHelper extends NamesAreUniqueValidationHelper {
    /**
     * Object classes that should not be checked for uniqueness.
     */
    // TODO: move into RosettaUniqueNamesConfig
    private static final Set<EClass> IGNORED_TYPES = Set.of(
            RosettaPackage.eINSTANCE.getRosettaModel(),
            RosettaPackage.eINSTANCE.getRosettaMetaType(),
            SimplePackage.eINSTANCE.getFunctionDispatch()
    );
    /**
     * User-friendly labels for each cluster type.
     */
    // TODO: also use these labels for linking diagnostics
    private static final Map<EClass, String> TYPE_LABELS = ImmutableMap.<EClass, String>builder()
            .put(RosettaPackage.eINSTANCE.getRosettaModel(), "namespace")
            .put(RosettaPackage.eINSTANCE.getRosettaRootElement(), "element")
            .put(RosettaPackage.eINSTANCE.getRosettaSynonymSource(), "synonym source")
            .put(RosettaPackage.eINSTANCE.getRosettaExternalRuleSource(), "rule source")
            .put(RosettaPackage.eINSTANCE.getRosettaCallableWithArgs(), "function")
            .put(RosettaPackage.eINSTANCE.getRosettaType(), "type")
            .put(SimplePackage.eINSTANCE.getData(), "type")
            .put(SimplePackage.eINSTANCE.getAnnotation(), "annotation")
            .put(RosettaPackage.eINSTANCE.getRosettaBody(), "body")
            .put(RosettaPackage.eINSTANCE.getRosettaCorpus(), "corpus")
            .put(RosettaPackage.eINSTANCE.getRosettaSegment(), "segment")
            .put(RosettaPackage.eINSTANCE.getRosettaScope(), "scope")
            .put(RosettaPackage.eINSTANCE.getSchema(), "schema")
            .put(SimplePackage.eINSTANCE.getAttribute(), "attribute")
            .put(SimplePackage.eINSTANCE.getCondition(), "condition")
            .build();
    
    private final RosettaUniqueNamesConfig config;
    private final Set<EClass> clusterTypes;
    
    @Inject
    public RosettaNamesAreUniqueValidationHelper(RosettaUniqueNamesConfig config) {
        this.config = config;
        this.clusterTypes = config.getDuplicationClusters().keySet();
    }

    @Override
    protected EClass getClusterType(IEObjectDescription description) {
        EClass associatedType = this.getAssociatedClusterType(description);
        if (associatedType == null) {
            return null;
        }
        DuplicationCluster cluster = config.getDuplicationCluster(associatedType);
        if (cluster != null && cluster.clusterScope().acceptCluster(description, associatedType)) {
            return associatedType;
        }
        return null;
    }

    protected EClass getAssociatedClusterType(IEObjectDescription description) {
        if (IGNORED_TYPES.contains(description.getEClass()) || isInOverriddenNamespace(description)) {
            return null;
        }
        return clusterTypes.stream()
                .filter(clusterType -> isPartOfCluster(description, clusterType))
                .findFirst()
                .orElse(null);
    }
    
    protected boolean isPartOfCluster(IEObjectDescription description, EClass clusterType) {
        return clusterType.isSuperTypeOf(description.getEClass()) && config.getDuplicationCluster(clusterType).clusterScope().acceptCluster(description, clusterType);
    }
    
    @Override
    protected void doCheckUniqueIn(IEObjectDescription description, Context context,
                                   ValidationMessageAcceptor acceptor) {
        EObject object = description.getEObjectOrProxy();
        Preconditions.checkArgument(!object.eIsProxy());

        EClass clusterType = getClusterType(description);
        if (clusterType == null) {
            return;
        }
        ISelectable validationScope = context.getValidationScope(description, clusterType);
        if (validationScope.isEmpty()) {
            return;
        }
        boolean caseSensitive = context.isCaseSensitive(object, clusterType);
        Iterable<IEObjectDescription> sameNames = validationScope.getExportedObjects(clusterType, description.getName(),
                !caseSensitive);
        if (sameNames instanceof Collection<?>) {
            if (((Collection<?>) sameNames).size() <= 1) {
                return;
            }
        }
        for (IEObjectDescription candidate : sameNames) {
            EObject otherObject = candidate.getEObjectOrProxy();
            if (object != otherObject && isPartOfCluster(candidate, clusterType)
                && !otherObject.eIsProxy() || !candidate.getEObjectURI().equals(description.getEObjectURI())) {
                if (isDuplicate(description, candidate)) {
                    createDuplicateNameError(description, clusterType, acceptor);
                    return;
                }
            }
        }
    }
    
    @Override
    protected boolean isDuplicate(IEObjectDescription description, IEObjectDescription candidate) {
        if (isInOverriddenNamespace(candidate)) {
            return false;
        }
        // The built-in models (basictypes, annotations) may be present in more than one jar on the
        // classpath (e.g. a dependency jar alongside a shaded fat jar that bundles it). The same built-in
        // element across those copies is one logical element, not a genuine duplicate, so don't report it.
        // TODO: this is a symptom-mask, not a root fix. The duplication comes from the classpath scan
        //  indexing every physical copy of a builtin '.rosetta' (Xtext StandaloneBuilder for the Maven path;
        //  BspModelUtils#getRosettaModels for BSP), keyed by physical URI. The cleaner fix is to contribute
        //  the builtins exactly once under their canonical 'classpath:' URI (see RosettaBuiltinsService) and
        //  exclude their physical copies from the scan in both discovery paths, so the index never holds two
        //  copies. That would also drop the RosettaBuiltinsService#getModel filename-scan workaround and,
        //  unlike this check, cover non-builtin models duplicated across jars (which this does NOT handle).
        return !(isBuiltin(description) && isBuiltin(candidate));
    }

    private boolean isBuiltin(IEObjectDescription description) {
        return RosettaBuiltinsService.isBuiltinResource(description.getEObjectURI());
    }
    
    private boolean isInOverriddenNamespace(IEObjectDescription description) {
        return "true".equals(description.getUserData(IN_OVERRIDDEN_NAMESPACE));
    }

    @Override
    protected void createDuplicateNameError(IEObjectDescription description, EClass clusterType,
                                             ValidationMessageAcceptor acceptor) {
        DuplicationCluster cluster = config.getDuplicationCluster(clusterType);
        if (cluster != null && cluster.severity() == DuplicationCluster.Severity.WARNING) {
            EObject object = description.getEObjectOrProxy();
            EStructuralFeature feature = getNameFeature(object);
            acceptor.acceptWarning(getDuplicateNameErrorMessage(description, clusterType, feature), object, feature,
                    ValidationMessageAcceptor.INSIGNIFICANT_INDEX, cluster.issueCode());
            return;
        }
        super.createDuplicateNameError(description, clusterType, acceptor);
    }

    @Override
    public String getDuplicateNameErrorMessage(IEObjectDescription description, EClass clusterType,
                                               EStructuralFeature feature) {
        EObject object = description.getEObjectOrProxy();
        if (object instanceof Condition condition) {
            String message = getDuplicateConditionMessage(condition);
            if (message != null) {
                return message;
            }
        }
        return super.getDuplicateNameErrorMessage(description, clusterType, feature);
    }

    private String getDuplicateConditionMessage(Condition condition) {
        String name = condition.getName();
        EObject container = condition.eContainer();
        if (container instanceof Function function) {
            String kind = condition.isPostCondition() ? "post-condition" : "condition";
            return "Duplicate " + kind + " '" + name + "' in function '" + function.getName() + "'";
        }
        if (!(container instanceof RosettaTypeWithConditions type)) {
            return null;
        }
        Optional<Condition> sibling = findConditionNamed(type, name, condition);
        if (sibling.isPresent()) {
            String otherName = sibling.get().getName();
            if (otherName.equals(name)) {
                return "Duplicate condition '" + name + "' in type '" + type.getName()
                        + "': only one of them is evaluated";
            }
            return "Conditions '" + otherName + "' and '" + name + "' in type '" + type.getName()
                    + "' differ only in case: their generated classes clash on case-insensitive file systems";
        }
        if (type instanceof Data data) {
            Set<Data> visited = new HashSet<>();
            visited.add(data);
            for (Data superType = data.getSuperType(); superType != null && visited.add(superType); superType = superType.getSuperType()) {
                Optional<Condition> inherited = findConditionNamed(superType, name, condition);
                if (inherited.isPresent()) {
                    String inheritedName = inherited.get().getName();
                    String clash = inheritedName.equals(name)
                            ? "has the same name as a condition"
                            : "differs only in case from condition '" + inheritedName + "'";
                    return "Condition '" + name + "' " + clash + " inherited from type '" + superType.getName()
                            + "': it does not override it, both are evaluated";
                }
            }
        }
        return null;
    }

    private Optional<Condition> findConditionNamed(RosettaTypeWithConditions type, String name, Condition exclude) {
        return type.getConditions().stream()
                .filter(other -> other != exclude && name.equalsIgnoreCase(other.getName()))
                .findFirst();
    }

    @Override
    protected String getTypeLabel(EClass clusterType) {
        String label = TYPE_LABELS.get(clusterType);
        return label != null ? label : super.getTypeLabel(clusterType);
    }
}
