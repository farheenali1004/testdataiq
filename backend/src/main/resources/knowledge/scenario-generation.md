# Scenario Generation and Coverage

Source ID: testdataiq-scenario-generation-v1
Derived from: `backend/src/main/java/com/testdataiq/backend/generation/ScenarioPlanner.java`, `ScenarioCategory.java`, `GenerationRequest.java`, and `docs/KNOWN_LIMITATIONS.md`.

## Categories

Supported categories are POSITIVE, NEGATIVE and BOUNDARY. Names are case-sensitive.

## Planning

1. The planner builds one candidate per requested category and rule. POSITIVE produces a single candidate that satisfies all rules.
2. Each candidate is probed with the validation engine on a single record.
3. A candidate is feasible only when its probe matches its intent. Infeasible candidates are returned as uncovered, with reasons.
4. Feasible scenarios are assigned to records in round-robin order.

## Request limits

- Record count must be from 1 to 100 inclusive.
- Generated text for length-based scenarios is capped at 10,000 characters.
- Money values are held as exact decimals.

## Coverage limitations

- When the record count is smaller than the number of feasible scenarios, only the first scenarios are represented. The rest are reported as uncovered.
- The generator never claims full coverage in that case. Check the coverage section of the result.
- A rule that no value can violate is reported as uncovered, not silently skipped.
- Coverage is limited to the supported fields and operators.

## Why scenario coverage is incomplete

Coverage is incomplete when the generator cannot represent every feasible scenario in the output. Common causes:
1. The record count is smaller than the number of feasible scenarios. Scenarios are assigned to records in round-robin order, so only the first ones appear. The rest are listed as uncovered, each with a reason.
2. A candidate scenario cannot be realized. The planner probes each candidate with the validation engine. If the probe does not match the intended outcome, the candidate is reported as uncovered. Example: a rule that no value can violate.
3. A bound cannot be represented, for example because it is outside the supported numeric range. That boundary point is reported as unavailable.

The generator never claims full coverage in these cases. Read the uncovered list and its reasons in the result.

## Reproducibility

Generation is deterministic for a given rule set, record count, seed and category selection.

## Scope

These statements describe the generator's behavior. They do not describe legal, regulatory or business requirements.
