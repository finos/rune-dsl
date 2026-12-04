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

lexer grammar RosettaLexer;

// NOTE: Hyphenated keywords (e.g., 'post-condition', 'to-date') are single lexer tokens.
// The input 'to-date' matches TO_DATE, while 'to - date' (with spaces) lexes as ID MINUS ID.
// This is by design: Rosetta syntax requires these to be written without spaces.
// Similarly, T+1 through T+5 are single tokens; 'T + 1' with spaces is ID PLUS INT_LITERAL.
//
// The '^' prefix on ID allows keyword escaping: ^type is a valid identifier, not the TYPE keyword.

// ============================================================================
// Keywords: Top-level structure
// ============================================================================

NAMESPACE       : 'namespace' ;
OVERRIDE        : 'override' ;
VERSION         : 'version' ;
SCOPE           : 'scope' ;
IMPORT          : 'import' ;
AS              : 'as' ;

// ============================================================================
// Keywords: Type declarations
// ============================================================================

TYPE            : 'type' ;
EXTENDS         : 'extends' ;
ENUM            : 'enum' ;
CHOICE          : 'choice' ;
BASIC_TYPE      : 'basicType' ;
RECORD_TYPE     : 'recordType' ;
TYPE_ALIAS      : 'typeAlias' ;
META_TYPE       : 'metaType' ;
LIBRARY         : 'library' ;
SCHEMA          : 'schema' ;
INGEST          : 'ingest' ;
ENRICH          : 'enrich' ;
PROJECTION      : 'projection' ;
FUNCTION        : 'function' ;

// ============================================================================
// Keywords: Annotations
// ============================================================================

ANNOTATION      : 'annotation' ;
PREFIX          : 'prefix' ;

// ============================================================================
// Keywords: Attributes
// ============================================================================

DISPLAY_NAME    : 'displayName' ;

// ============================================================================
// Keywords: Functions
// ============================================================================

FUNC            : 'func' ;
INPUTS          : 'inputs' ;
OUTPUT          : 'output' ;
ALIAS           : 'alias' ;
SET             : 'set' ;
ADD             : 'add' ;

// Hyphenated keyword: must be before ID to prevent matching as separate tokens
POST_CONDITION  : 'post-condition' ;

// ============================================================================
// Keywords: Conditions / Control
// ============================================================================

CONDITION       : 'condition' ;
IF              : 'if' ;
THEN            : 'then' ;
ELSE            : 'else' ;
SWITCH          : 'switch' ;
DEFAULT         : 'default' ;
WHEN            : 'when' ;
FROM            : 'from' ;

// ============================================================================
// Keywords: Logic / Comparison operators
// ============================================================================

AND             : 'and' ;
OR              : 'or' ;
IS              : 'is' ;
EXISTS          : 'exists' ;
ABSENT          : 'absent' ;
CONTAINS        : 'contains' ;
DISJOINT        : 'disjoint' ;
ONLY            : 'only' ;
EMPTY           : 'empty' ;

// ============================================================================
// Keywords: Cardinality modifiers
// ============================================================================

ANY             : 'any' ;
ALL             : 'all' ;
SINGLE          : 'single' ;
MULTIPLE        : 'multiple' ;
OPTIONAL        : 'optional' ;
REQUIRED        : 'required' ;

// ============================================================================
// Keywords: List operations (hyphenated keywords first)
// ============================================================================

ONLY_ELEMENT    : 'only-element' ;
ONE_OF          : 'one-of' ;

EXTRACT         : 'extract' ;
FILTER          : 'filter' ;
REDUCE          : 'reduce' ;
SORT            : 'sort' ;
FIRST           : 'first' ;
LAST            : 'last' ;
FLATTEN         : 'flatten' ;
DISTINCT        : 'distinct' ;
REVERSE         : 'reverse' ;
SUM             : 'sum' ;
MIN             : 'min' ;
MAX             : 'max' ;
COUNT           : 'count' ;

// ============================================================================
// Keywords: Conversion operations (all hyphenated)
// ============================================================================

// Longer hyphenated keywords must come before shorter ones
TO_ZONED_DATE_TIME : 'to-zoned-date-time' ;
TO_DATE_TIME    : 'to-date-time' ;
TO_STRING       : 'to-string' ;
TO_NUMBER       : 'to-number' ;
TO_INT          : 'to-int' ;
TO_TIME         : 'to-time' ;
TO_ENUM         : 'to-enum' ;
TO_DATE         : 'to-date' ;

// ============================================================================
// Keywords: Special (hyphenated first)
// ============================================================================

AS_KEY          : 'as-key' ;
WITH_META       : 'with-meta' ;

SUPER           : 'super' ;
ITEM            : 'item' ;
JOIN            : 'join' ;
TRUE            : 'True' ;
FALSE           : 'False' ;

// ============================================================================
// Keywords: Regulatory / Reporting
// ============================================================================

BODY            : 'body' ;
CORPUS          : 'corpus' ;
SEGMENT         : 'segment' ;
REPORT          : 'report' ;
SOURCE          : 'source' ;
RULE            : 'rule' ;
ELIGIBILITY     : 'eligibility' ;
REPORTING       : 'reporting' ;
DOC_REFERENCE   : 'docReference' ;
FOR             : 'for' ;
RATIONALE       : 'rationale' ;
RATIONALE_AUTHOR : 'rationale_author' ;
STRUCTURED_PROVISION : 'structured_provision' ;
PROVISION       : 'provision' ;
REPORTED_FIELD  : 'reportedField' ;
RULE_REFERENCE  : 'ruleReference' ;
LABEL           : 'label' ;
IN              : 'in' ;
WITH            : 'with' ;
ROOT            : 'root' ;

// ============================================================================
// Keywords: Timing (report), hyphenated and special tokens first
// ============================================================================

REAL_TIME       : 'real-time' ;
T_PLUS_1        : 'T+1' ;
T_PLUS_2        : 'T+2' ;
T_PLUS_3        : 'T+3' ;
T_PLUS_4        : 'T+4' ;
T_PLUS_5        : 'T+5' ;
ASATP           : 'ASATP' ;

// ============================================================================
// Keywords: Qualifiable
// ============================================================================

IS_EVENT        : 'isEvent' ;
IS_PRODUCT      : 'isProduct' ;

// ============================================================================
// Keywords: exponent markers of the BigDecimal datatype rule (keywords in Xtext too)
// ============================================================================

E               : 'e' ;
E_UPPER         : 'E' ;

// ============================================================================
// Punctuation / Operators
// ============================================================================

// Multi-character operators MUST come before their single-character prefixes

DEEP_ARROW      : '->>' ;
ARROW           : '->' ;
ELLIPSIS        : '...' ;
DOT_DOT         : '..' ;
NEQ             : '<>' ;
LTE             : '<=' ;
GTE             : '>=' ;

LPAREN          : '(' ;
RPAREN          : ')' ;
LBRACE          : '{' ;
RBRACE          : '}' ;
LBRACK          : '[' ;
RBRACK          : ']' ;
DOT             : '.' ;
COMMA           : ',' ;
COLON           : ':' ;
SEMI            : ';' ;
STAR            : '*' ;
PLUS            : '+' ;
MINUS           : '-' ;
SLASH           : '/' ;
EQ              : '=' ;
LT              : '<' ;
GT              : '>' ;

// ============================================================================
// Literals
// ============================================================================

STRING
    : '"' ( '\\' . | ~["\\] )* '"'
    | '\'' ( '\\' . | ~['\\] )* '\''
    ;

fragment DIGIT : [0-9] ;

// Xtext has no decimal token: BigDecimal is a parser rule over INT, '.' and ID (see the parser rule bigDecimal).
INT_LITERAL     : DIGIT+ ;

// ============================================================================
// Identifiers: MUST come AFTER all keywords
// ============================================================================

ID              : '^'? [a-zA-Z_] [a-zA-Z_0-9]* ;

// ============================================================================
// Whitespace and Comments: sent to HIDDEN channel
// ============================================================================

WS              : [ \t\r\n]+ -> channel(HIDDEN) ;
LINE_COMMENT    : '//' ~[\r\n]* -> channel(HIDDEN) ;
BLOCK_COMMENT   : '/*' .*? '*/' -> channel(HIDDEN) ;
