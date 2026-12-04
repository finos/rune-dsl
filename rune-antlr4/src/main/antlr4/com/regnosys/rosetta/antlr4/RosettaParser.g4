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

parser grammar RosettaParser;

options { tokenVocab = RosettaLexer; }

// ============================================================================
// Model structure
// ============================================================================

rosettaModel
    : OVERRIDE? NAMESPACE (qualifiedName | STRING) (COLON definable)?
      rosettaScope?
      versionDecl?
      importDecl*
      rosettaQualifiableConfiguration*
      rootElement*
      EOF
    ;

qualifiedName
    : validID (DOT validID)*
    ;

qualifiedNameWithWildcard
    : qualifiedName (DOT STAR)?
    ;

importDecl
    : IMPORT qualifiedNameWithWildcard (AS validID)?
    ;

rosettaScope
    : SCOPE validID definable?
    ;

versionDecl
    : VERSION STRING
    ;

// ============================================================================
// Identifiers (soft-keyword pattern)
// ============================================================================

validID
    : ID
    | CONDITION
    | SOURCE
    | VERSION
    | SCOPE
    | INGEST
    | ENRICH
    | PROJECTION
    ;

typeParameterValidID
    : validID
    | MIN
    | MAX
    ;

// ============================================================================
// Common fragments (regular rules in ANTLR4)
// ============================================================================

definable
    : LT STRING GT
    ;

// ============================================================================
// Annotations
// ============================================================================

annotationDecl
    : ANNOTATION validID COLON definable?
      (LBRACK PREFIX validID RBRACK)?
      attribute*
    ;

annotationRef
    : LBRACK qualifiedName (validID annotationQualifier*)? RBRACK
    ;

annotationQualifier
    : STRING EQ (STRING | rosettaAttributeReference)
    ;

// ============================================================================
// Data model
// ============================================================================

dataType
    : TYPE validID (EXTENDS qualifiedName)? COLON definable?
      (docReference | annotationRef)*
      attribute*
      condition*
    ;

choice
    : CHOICE validID COLON definable?
      annotationRef*
      choiceOption*
    ;

choiceOption
    : typeCall definable?
      (docReference | annotationRef | labelAnnotation | ruleReferenceAnnotation)*
    ;

attribute
    : OVERRIDE? validID typeCall rosettaCardinality definable?
      (docReference | annotationRef | labelAnnotation | ruleReferenceAnnotation)*
    ;

// ============================================================================
// Enums
// ============================================================================

enumeration
    : ENUM validID (EXTENDS qualifiedName)? COLON definable?
      (docReference | annotationRef)*
      rosettaEnumValue*
    ;

rosettaEnumValue
    : validID (DISPLAY_NAME STRING)? definable?
      (docReference | annotationRef)*
    ;

// ============================================================================
// Types
// ============================================================================

typeCall
    : qualifiedName (LPAREN typeCallArgument (COMMA typeCallArgument)* RPAREN)?
    ;

typeCallArgument
    : typeParameterValidID COLON typeCallArgumentExpression
    ;

typeCallArgumentExpression
    : typeParameterValidID
    | literal
    ;

// ============================================================================
// Cardinality
// ============================================================================

rosettaCardinality
    : LPAREN INT_LITERAL DOT_DOT (INT_LITERAL | STAR) RPAREN
    ;

// ============================================================================
// Root element dispatch
// ============================================================================

rootElement
    : enumeration
    | rosettaBody
    | rosettaCorpus
    | rosettaSegment
    | rosettaBasicType
    | rosettaRecordType
    | rosettaLibraryFunction
    | rosettaRule
    | rosettaMetaType
    | rosettaExternalRuleSource
    | rosettaReport
    | rosettaTypeAlias
    | annotationDecl
    | dataType
    | choice
    | function
    | schema
    // rosettaQualifiableConfiguration is handled in rosettaModel, not here (matches Xtext)
    ;

// ============================================================================
// Functions, Conditions, Operations
// ============================================================================

function
    : FUNC validID (LPAREN validID COLON enumValueReference RPAREN)?
      (EXTENDS qualifiedName)? COLON definable?
      (transformAnnotation | docReference | annotationRef)*
      (INPUTS COLON attribute+)?
      (OUTPUT COLON attribute)?
      shortcutDeclaration*
      condition*
      operation*
      postCondition*
    ;

schema
    : SCHEMA validID validID definable?
      annotationRef*
    ;

transformKind
    : INGEST
    | ENRICH
    | PROJECTION
    ;

transformAnnotation
    : LBRACK transformKind qualifiedName? RBRACK
    ;

enumValueReference
    : qualifiedName ARROW validID
    ;

shortcutDeclaration
    : ALIAS validID COLON definable? expression
    ;

condition
    : CONDITION validID? COLON definable?
      (docReference | annotationRef)*
      expression
    ;

postCondition
    : POST_CONDITION validID? COLON definable? expression
    ;

operation
    : (SET | ADD) validID segment? COLON definable? expressionWithAsKey
    ;

segment
    : ARROW validID segment?
    ;

expressionWithAsKey
    : expression AS_KEY?
    ;

// ============================================================================
// Expressions
// ============================================================================
//
// ANTLR4 accepts rules that are directly left-recursive. Rosetta.xtext
// cannot: Xtext 2.38 generates an ANTLR 3 parser, so it writes each
// expression layer (ThenOperation, OrOperation, ..., UnaryOperation) as a
// repetition with an assigned action,
// `AndOperation ({LogicalOperation.left=current} 'or'
// right=AndOperation)*`. Here the layers are the alternatives of
// left-recursive rules, ordered by precedence: the first alternative binds
// tightest. The parse tree has the shape of the expression, one node per
// operator: `a -> b -> c` is a feature call whose receiver is the feature
// call `a -> b`, and `a and b or c` is an `or` whose left operand is the
// `and`. Every binary operator is left-associative, as in Xtext.
//
// Five rules are left-recursive:
//   expression            then (ThenOperation)
//   orOperation           or, and, = <>, > < >= <=, + -, * / (OrOperation
//                         down to MultiplicativeOperation)
//   unaryOperation        -> ->> and the postfix operators (UnaryOperation)
//   conditionalOperation  the same operators after a conditional (below)
//   onlyExistsElement     -> before `only exists` (RosettaOnlyExistsElement)
//
// `then` has a rule of its own because the function after it is an
// OrOperation (ImplicitInlineFunction), and a rule cannot call a
// left-recursive rule at one of its precedence levels; the same holds for
// the bodies of extract, filter and reduce. contains, disjoint, default and
// join are a plain rule, binaryOperation, because Xtext allows at most one of
// them in a row (`a contains b contains c` is a syntax error) and a
// left-recursive alternative repeats.
//
// Operators without a left operand (Xtext's "Without left parameter", the
// implicit input) are prefix alternatives, each placed just above its
// operator's binary alternative: the operand then takes only the tighter
// operators, as Xtext's right operand does, and `or a or b` groups as
// `(or a) or b`. One difference follows. ANTLR4 lets a prefix alternative
// start any operand, so this grammar also accepts `or`, `and`, `=`, `<>`,
// `>`, `<`, `>=`, `<=`, `*` or `/` without a left operand right after an
// operator of the same or a tighter level (`a and or b`, `a = = b`,
// `a * * b`), which Xtext rejects. Ruling that out inside one left-recursive
// rule needs semantic predicates, which this grammar does not use. Xtext's
// `->` and `=>` predicates choose the greedy path, which is ANTLR4's default.

expression
    : expression THEN implicitInlineFunction?                                # then
    | orOperation                                                            # orExpression
    ;

orOperation
    : (STAR | SLASH) binaryOperation                                         # multiplicativeWithoutLeft
    | orOperation (STAR | SLASH) orOperation                                 # multiplicative
    | orOperation (PLUS | MINUS) orOperation                                 # additive
    | cardinalityModifier? (GTE | LTE | GT | LT) orOperation                 # comparisonWithoutLeft
    | orOperation cardinalityModifier? (GTE | LTE | GT | LT) orOperation     # comparison
    | cardinalityModifier? (EQ | NEQ) orOperation                            # equalityWithoutLeft
    | orOperation cardinalityModifier? (EQ | NEQ) orOperation                # equality
    | AND orOperation                                                        # andWithoutLeft
    | orOperation AND orOperation                                            # and
    | OR orOperation                                                         # orWithoutLeft
    | orOperation OR orOperation                                             # or
    | binaryOperation                                                        # binary
    ;

// At most one binary operator with a left operand; without a left operand,
// one operator optionally followed by one more (as in Rosetta.xtext).
// The conditional is an operand here and of binaryOperator, through
// conditionalOperation (below), not a primaryExpression.
binaryOperation
    : unaryOperation binaryOperator?
    | conditionalOperation binaryOperator?
    | binaryOperator binaryOperator?
    ;

binaryOperator
    : CONTAINS (unaryOperation | conditionalOperation)
    | DISJOINT (unaryOperation | conditionalOperation)
    | DEFAULT (unaryOperation | conditionalOperation)
    | JOIN (unaryOperation | conditionalOperation)?
    ;

// A conditional and the operators after it, grouped as Xtext groups them. In
// Rosetta.xtext the conditional is a PrimaryExpression, so UnaryOperation's
// `->`, `->>` and postfix operators can follow it. Its last branch is an
// OrOperation, which takes every such operator it can, so they reach the
// conditional itself only when that branch ends in `join` without a right
// operand and the next token is `->` or `->>`: `if a then b else c join -> x`
// is `(if a then b else (c join)) -> x`, and an operator after `-> x` applies
// to that feature call. This rule has unaryOperation's operators after a
// conditional, so the same inputs parse and group the same way. It is a rule
// of its own, not an alternative of primaryExpression, because that placement
// made ANTLR4's default prediction mode very slow on long nested conditions.
// It costs time in ANTLR4's default prediction mode; the module README has
// the figures.
conditionalOperation
    : conditionalOperation ARROW validID?                                    # conditionalFeatureCall
    | conditionalOperation DEEP_ARROW validID?                               # conditionalDeepFeatureCall
    | conditionalOperation unaryOperator                                     # conditionalPostfix
    | conditionalExpression                                                  # conditional
    ;

cardinalityModifier : ANY | ALL ;
existsModifier : SINGLE | MULTIPLE ;
necessity : OPTIONAL | REQUIRED ;

switchCaseOrDefault
    : DEFAULT expression
    | switchCaseGuard THEN expression
    ;

switchCaseGuard
    : literal
    | qualifiedName
    ;

withMetaEntry
    : validID COLON expression
    ;

unaryOperation
    : unaryOperation ARROW validID?                                          # featureCall
    | unaryOperation DEEP_ARROW validID?                                     # deepFeatureCall
    | unaryOperation unaryOperator                                           # postfix
    | primaryExpression                                                      # primary
    | unaryOperator                                                          # unaryWithoutLeft
    ;

// The operations that follow an expression, or start one without a left
// operand.
unaryOperator
    : existsModifier? EXISTS
    | IS ABSENT
    | ONLY_ELEMENT
    | COUNT
    | FLATTEN
    | DISTINCT
    | REVERSE
    | FIRST
    | LAST
    | SUM
    | ONE_OF
    | necessity CHOICE validID (COMMA validID)*
    | TO_STRING
    | TO_NUMBER
    | TO_INT
    | TO_TIME
    | TO_ENUM qualifiedName
    | TO_DATE
    | TO_DATE_TIME
    | TO_ZONED_DATE_TIME
    | SWITCH (switchCaseOrDefault (COMMA switchCaseOrDefault)*)?
    | WITH_META (LBRACE (withMetaEntry (COMMA withMetaEntry)*)? RBRACE)?
    | AS qualifiedName
    | (SORT | MIN | MAX) inlineFunction?
    | (REDUCE | FILTER | EXTRACT) (inlineFunction | implicitInlineFunction)?
    ;

closureParameter
    : ID
    ;

inlineFunction
    : (closureParameter (COMMA closureParameter)*)? LBRACK expression RBRACK
    ;

implicitInlineFunction
    : orOperation
    ;

primaryExpression
    : constructorExpression
    | onlyExistsExpression
    | referenceOrFunctionCall
    | literal
    | EMPTY
    | listLiteral
    | LPAREN expression RPAREN
    ;

constructorExpression
    : typeCall LBRACE
      ( constructorKeyValuePair (COMMA constructorKeyValuePair)* (COMMA | COMMA ELLIPSIS)?
      | ELLIPSIS
      )?
      RBRACE
    ;

constructorKeyValuePair
    : validID COLON expressionWithAsKey
    ;

conditionalExpression
    : IF orOperation THEN orOperation (ELSE orOperation)?
    ;

onlyExistsExpression
    : (onlyExistsElement | LPAREN onlyExistsElement (COMMA onlyExistsElement)* RPAREN) ONLY EXISTS
    ;

onlyExistsElement
    : onlyExistsElement ARROW validID                                        # onlyExistsFeatureCall
    | (qualifiedName | ITEM)                                                 # onlyExistsRoot
    ;

referenceOrFunctionCall
    : (SUPER | qualifiedName) (LPAREN (expression (COMMA expression)*)? RPAREN)?
    | ITEM
    ;

listLiteral
    : LBRACK (expression (COMMA expression)*)? RBRACK
    ;

// RosettaLiteral. Numbers are built from INT_LITERAL, DOT and ID tokens exactly
// like the Xtext datatype rules BigDecimal and Integer (which carry the sign).
literal
    : TRUE
    | FALSE
    | STRING
    | bigDecimal
    | integer
    ;

bigDecimal
    : (PLUS | MINUS)? (DOT INT_LITERAL | INT_LITERAL DOT | INT_LITERAL DOT INT_LITERAL) ((E | E_UPPER) (PLUS | MINUS) INT_LITERAL | ID)?
    ;

integer
    : (PLUS | MINUS)? INT_LITERAL
    ;

// ============================================================================
// Attribute Reference (Xtext: RosettaDataReference, RosettaAttributeReference)
// ============================================================================

// Chained data->attribute reference: DataType -> attr1 -> attr2
rosettaAttributeReference
    : qualifiedName (ARROW validID)+
    ;

// ============================================================================
// External rule sources (Xtext: RosettaExternalRuleSource, RosettaExternalClass, RosettaExternalRegularAttribute)
// ============================================================================

// External rule source with extends and body
rosettaExternalRuleSource
    : RULE SOURCE validID
      (EXTENDS qualifiedName)?
      LBRACE
          rosettaExternalClass*
      RBRACE
    ;

// External class mapping with attribute mappings
rosettaExternalClass
    : qualifiedName COLON
      rosettaExternalRegularAttribute*
    ;

// +/- attribute with rule references
rosettaExternalRegularAttribute
    : (PLUS | MINUS) validID
      ruleReferenceAnnotation*
    ;

// ============================================================================
// Regulatory: Body, Corpus, Segment (Xtext: RosettaBody, RosettaCorpus, RosettaSegment)
// ============================================================================

// body Authority ESMA <"European Securities and Markets Authority">
rosettaBody
    : BODY ID validID definable?
    ;

// corpus Regulation ESMA "MiFIR" MiFIR_RTS <"...">
rosettaCorpus
    : CORPUS ID qualifiedName? STRING? validID definable?
    ;

// segment article
rosettaSegment
    : SEGMENT validID
    ;

// ============================================================================
// Document References (Xtext: RosettaDocReference, RegulatoryDocumentReference, RosettaSegmentRef, DocumentRationale)
// ============================================================================

// [docReference ESMA MiFIR_RTS article "1" section "2"
//     rationale "..." rationale_author "..." provision "..."]
docReference
    : LBRACK DOC_REFERENCE
      (FOR annotationPathExpression)?
      regulatoryDocumentReference
      documentRationale*
      (STRUCTURED_PROVISION STRING)?
      (PROVISION STRING)?
      REPORTED_FIELD?
      RBRACK
    ;

// body corpusList+ segmentRef*
regulatoryDocumentReference
    : qualifiedName qualifiedName+ rosettaSegmentRef*
    ;

// segment "value"
rosettaSegmentRef
    : qualifiedName STRING
    ;

// rationale "..." (rationale_author "...")? | rationale_author "..." (rationale "...")?
documentRationale
    : RATIONALE STRING (RATIONALE_AUTHOR STRING)?
    | RATIONALE_AUTHOR STRING (RATIONALE STRING)?
    ;

// ============================================================================
// Label and Rule-Reference Annotations (Xtext: LabelAnnotation, RuleReferenceAnnotation, AnnotationPathExpression)
// ============================================================================

// [label "Trade ID"]  or  [label for item -> name "Party Name"]
labelAnnotation
    : LBRACK LABEL
      (FOR annotationPathExpression)?
      STRING
      RBRACK
    ;

// [ruleReference TradeIdRule]  or  [ruleReference empty]
ruleReferenceAnnotation
    : LBRACK RULE_REFERENCE
      (FOR annotationPathExpression)?
      (qualifiedName | EMPTY)
      RBRACK
    ;

// Annotation path: item -> name  or  parties ->> name
// PrimaryAnnotationPath is validID or ITEM, then chained with -> or ->>
annotationPathExpression
    : (validID | ITEM) (ARROW validID | DEEP_ARROW validID)*
    ;

// ============================================================================
// Reporting (Xtext: RosettaReport, RosettaRule)
// ============================================================================

// report ESMA MiFIR_RTS in T+1 from Trade when IsReportable with type TradeReport
rosettaReport
    : REPORT regulatoryDocumentReference
      IN (REAL_TIME | T_PLUS_1 | T_PLUS_2 | T_PLUS_3 | T_PLUS_4 | T_PLUS_5 | ASATP)
      FROM typeCall
      WHEN qualifiedName (AND qualifiedName)*
      WITH TYPE qualifiedName
      (WITH SOURCE qualifiedName)?
    ;

// reporting rule TradeIdRule from Trade: <"..."> extract item -> tradeId
// eligibility rule IsReportable from Trade: <"..."> extract item -> isActive
rosettaRule
    : (REPORTING | ELIGIBILITY) RULE validID (FROM typeCall)? COLON
      definable?
      docReference*
      expression
    ;

// ============================================================================
// Qualifiable Configuration (Xtext: RosettaQualifiableConfiguration)
// ============================================================================

// isEvent root MyEvent;  or  isProduct root MyProduct;
rosettaQualifiableConfiguration
    : (IS_EVENT | IS_PRODUCT) ROOT qualifiedName SEMI
    ;

// ============================================================================
// Built-in Types (Xtext: RosettaBasicType, RosettaRecordType, RosettaLibraryFunction, RosettaTypeAlias, RosettaMetaType)
// ============================================================================

// basicType myBool <"A boolean.">
// basicType myNum(digits int, fractionalDigits int) <"A number.">
rosettaBasicType
    : BASIC_TYPE validID typeParameters? definable?
    ;

// Parenthesized type parameter list: (digits int, fractionalDigits int)
typeParameters
    : LPAREN typeParameter (COMMA typeParameter)* COMMA? RPAREN
    ;

// Single type parameter: digits int <"Number of digits.">
typeParameter
    : typeParameterValidID typeCall definable?
    ;

// recordType myRecord { <"A record."> field1 int  field2 string }
rosettaRecordType
    : RECORD_TYPE validID LBRACE definable? rosettaRecordFeature* RBRACE
    ;

// field1 int
rosettaRecordFeature
    : validID typeCall
    ;

// library function MyFunc(x number, y number) number <"Add two numbers.">
rosettaLibraryFunction
    : LIBRARY FUNCTION validID
      LPAREN (rosettaParameter (COMMA rosettaParameter)*)? RPAREN
      typeCall definable?
    ;

// x number  or  items number[]
rosettaParameter
    : validID typeCall (LBRACK RBRACK)?
    ;

// typeAlias posInt: <"Positive integer."> number(fractionalDigits: 0, min: 0)
rosettaTypeAlias
    : TYPE_ALIAS validID typeParameters? COLON definable? typeCall annotationRef* condition*
    ;

// metaType myMeta string
rosettaMetaType
    : META_TYPE validID typeCall
    ;
