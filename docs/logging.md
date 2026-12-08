# Logging strategy

AAS4J uses SLF4J as a facade. Applications own the logging provider and thresholds;
the library must not install a production provider or change application-wide
configuration. Changing a threshold must not change results, serialized content,
fallback decisions, or exception propagation.

## Choose a level by outcome

First decide who owns a failure. An exception propagated to the caller is
caller-owned: do not add ERROR immediately before rethrowing it. For a problem
handled locally, distinguish a failed internal operation from a recoverable
anomaly. Otherwise classify the normal activity by its usefulness to users.

| Level | Definition | Library example |
| --- | --- | --- |
| ERROR | An unexpected, locally handled failure prevents an internal operation from completing | Restoring a temporarily modified field, or setting up/writing XML namespace metadata fails |
| WARN | Processing continues, but an input, configuration, compatibility, or omitted-content anomaly requires caller attention | Legacy AASX relationship namespace, conflicting content type, missing supplementary file, unresolved mapping, empty XML item recovery |
| INFO | A meaningful normal operation milestone useful without troubleshooting | Completion of a significant normal operation, if a future feature needs such an event; this audit requires no new INFO milestones |
| DEBUG | Troubleshooting decisions and expected unsuccessful fallback attempts | Model interface selection, discovered implementations/mixins, rejected embedded-data-specification candidates |
| TRACE | Fine-grained, repeated internal activity | Writing each embedded AASX file |

A caught exception alone does not determine severity. Rejected candidates are
normal control flow when trying supported alternatives, so retain DEBUG even
when a candidate throws. A final rejection propagated to the caller must not
gain a duplicate ERROR event. At INFO, DEBUG and TRACE should be suppressed,
while WARN and ERROR remain eligible for output.

## Message and cause conventions

Identify the failed operation, affected field/type, element, file, or namespace,
and explain the recovery consequence where applicable. Use parameterized
messages instead of concatenation or using diagnostic text as a log template:

```java
logger.warn("Cannot add supplementary file {}; continuing without it", path, exception);
logger.error("Cannot restore field {} on {}", fieldName, typeName, exception);
logger.debug("Selected model interface {}", modelInterface);
```

When a locally handled failure needs its cause preserved, pass the original
exception as the trailing throwable argument. Do not print stack traces or
diagnostics directly to stdout/stderr. Avoid new raw document/payload logging.
Cheap DEBUG arguments need no guard; retain `isDebugEnabled()` guards for
expensive argument construction. Logger-declaration cleanup is not a
prerequisite for a diagnostic change.

An ERROR for field restoration or XML metadata writing describes the failed
**internal operation**, not a newly introduced whole-request failure. Preserve
the existing catch, continuation, return, and throw behavior.

## Core examples

- DEBUG: `using default implementation class 'DefaultProperty' for interface ...`
  records discovery. The multiple-interface selection message for
  `DefaultAnnotatedRelationshipElement` is also DEBUG; it still selects
  `AnnotatedRelationshipElement`. These messages are suppressed at INFO.
- WARN: `could not find interface realized by default implementation class ...`
  and `could not auto-resolve target class for mixin ...` identify unresolved
  mappings while discovery continues. Both existing warnings are retained.
- ERROR: `Could not restore field 'VALUES' on type '...'` includes the original
  `IllegalAccessException` in the controlled restoration probe. The runnable
  continues without throwing. Normal restoration returns the same original
  list instance. This ERROR reports only the failed internal restoration; it
  does not change the caller's exception contract.

## AASX examples

- WARN: `AASX contains wrong Relationship namespace ... Future compatibility ...`
  describes acceptance of a legacy package relationship and its future
  compatibility concern. The environment is still deserialized and cached.
- WARN: `File '/shared.bin' already exists with different content type
  (existing: image/png, requested: application/pdf)` identifies a conflict.
  The existing part keeps its type and bytes; a duplicate part is not created.
- WARN: `Could not add File '/absent.txt'. It was not contained in given
  InMemoryFiles.` retains the original exception while package creation
  continues without that content. `Loading file /absent.txt failed and will
  not be included.` retains the read failure while omitting that file from
  the returned list. Present files and the environment are unchanged.
- TRACE: `Writing file '/present.txt' to .aasx.` records per-file activity.
  INFO and DEBUG suppress it without affecting package content.

These recoverable events do not introduce whole-package failure contracts.
The regression probes cover both XML and JSON package content.

## XML examples

- WARN: `Found empty qualifiers element ('<qualifiers />') in XML; recovering
  with an empty qualifiers list.` names the recovery. The unwrapped-list
  counterpart names the affected element, for example `preferredName`, and
  returns the same empty list as before.
- ERROR: `Could not set XML namespace prefixes for ...` retains the original
  `XMLStreamException`. `Could not write XML namespaces/schema location
  'https://admin-shell.io/aas/3/1 AAS.xsd' for 'https://admin-shell.io/aas/3/1'`
  covers namespace or schema-location writing failures. These report failed
  internal metadata operations; the existing serializer continuation remains.
- DEBUG: `Failed to deserialize field 'dataSpecificationIec61360' as ...`
  and `Failed to deserialize node as ...` are expected candidate rejections.
  Deterministic probes confirm successful fallback and unchanged terminal
  `DatabindException` propagation, without a duplicate ERROR. INFO suppresses
  these messages; DEBUG and TRACE expose them.

## Diagnostic compatibility

Legacy AASX relationships, conflicting embedded content types, and XML empty-item
recovery change from INFO to WARN. Consumers filtering at WARN may therefore
see additional recoverable-anomaly events; recovery and package/list results
remain unchanged. Existing core restoration and XML metadata stack traces change
from direct stderr output to contextual SLF4J ERROR events with the original
cause, so provider and threshold filtering now applies to them. Test diagnostic
printing likewise moves to outcome-based logging or assertion context.

No API, data-format, production-provider, or global-threshold migration is
required. Applications continue to choose their own provider and thresholds.

## Test diagnostics

- Routine fixture progress and deliberately invalid input: optional DEBUG.
  Expected validation errors are not WARN or ERROR.
- Unexpected errors when valid output was expected: ERROR with file context,
  or a failing assertion message containing the errors. Preserve the assertion.
- Caught fixture-enumeration/setup failures: ERROR with the original throwable.
  Preserve existing empty-fixture fallbacks and assumption/skip checks.

### Test examples

- Positive JSON fixtures: `Unexpected validation errors for <file>: <errors>`
  supplies assertion context. Routine `Validating file ...` events are DEBUG.
- Negative JSON/XML fixtures: expected validation errors are DEBUG only. The
  XML message `Expected invalid XML fixture ...` does not use the positive
  fixture ERROR helper. Existing counts, assertions, and assumptions remain.
- Unexpected serialized JSON output: `Unexpected serialized JSON validation
  errors: ...` is a parameterized ERROR and also failing assertion context.
  Unexpected XML output uses `Unexpected validation error for file ...` at
  ERROR. Fault-injection tests deliberately exercise these failure-reporting
  paths and confirm that the original validation assertion still fails; they
  are distinct from negative-input schema fixtures.
- Caught setup failure: `Could not enumerate XML fixtures in
  'target/test-classes/examples'` (or its JSON counterpart) is ERROR with the
  original `IOException`; the empty-array fallback is unchanged.
- AASX validation: `Unexpected AASX validation errors for <file>: <errors>`
  appears in a failing assertion rather than unconditional console printing.

A validator shared by positive and negative tests must not indiscriminately log
all nonempty validation results at ERROR. Determine the expected outcome at the
test/assertion site. Logging probes configure a test-only provider in isolated
child JVMs before logger initialization, rather than mutating shared parent-JVM
thresholds or stderr.
