# TestDataIQ - Known Limitations

Scope: this file has two parts. Part A (system-level, 2026-12-18) covers the whole application as it
stands for the capstone. Part B (entries 1 to 4) covers the validation engine (Milestone 2) and the
deterministic synthetic data generator (Milestone 3).

## Part A: System-level limitations (2026-12-18)

| # | Limitation | Severity | Evidence / note |
|---|---|---|---|
| S1 | No authentication, authorization or CORS configuration on backend or MCP server | High if shared | No security dependency in either `pom.xml`; no CORS code. See [GOVERNANCE.md](GOVERNANCE.md) |
| S2 | No deployment package (no Dockerfile, compose or hosting) | Medium | Repository has none. See [DEPLOYMENT_GUIDE.md](DEPLOYMENT_GUIDE.md) |
| S3 | Live analysis verified with one request on one free model | Medium | Single run on 2026-12-18. See [EVALUATION_REPORT.md](EVALUATION_REPORT.md) |
| S4 | A browser analysis once stayed pending about three minutes; cause not confirmed | Medium | No backend log was kept for that run. See [OBSERVABILITY.md](OBSERVABILITY.md) |
| S5 | RAG knowledge base is four documents (11 chunks); retrieval evaluated on four manually assessed queries | Medium | [RAG_ARCHITECTURE.md](RAG_ARCHITECTURE.md) section 11 |
| S6 | RAG is off by default (`RAG_INDEX_ON_STARTUP=false`); the index is used only when enabled | Low | Documented in README and `application.properties` |
| S7 | MCP client connects on first use, not at startup, so the first analysis carries the connection cost | Low | `spring.ai.mcp.client.initialized=false` |
| S8 | No metrics, tracing or request timing | Medium | Only health endpoint and logs. See [OBSERVABILITY.md](OBSERVABILITY.md) |
| S9 | Backend test run: 383 run, 382 passed, 1 skipped (live-model test is opt-in) | Info | Do not quote "383 passed" without the skip |
| S10 | Local `.env` holds variables the code does not read (`GITHUB_PAT`, `GEMINI_API_KEY`, `ADMIN_TOKEN`, `COACH_*`); a GitHub token is among them | High (credential hygiene) | Not tracked by git. Remove and rotate. See [GOVERNANCE.md](GOVERNANCE.md) |
| S11 | Free-tier model has no service commitment and may rate-limit | Medium | OpenRouter free tier |
| S12 | Live LLM test is not run by default, so model behaviour is not covered by the automated suite | Low | `LiveRequirementAnalysisTest` is gated |

### Submission blockers

1. **Uncommitted work.** The working tree has modified and untracked files (README, generator, new docs and tests).
   Review and commit when approved. Nothing was committed in this pass.
2. **Browser demonstration not verified** in this documentation pass. Run it and record the result before presenting it as verified.
3. **Local credential hygiene (S10).** Remove unused entries from the local `.env` and rotate any token that was shared.
4. **Clean-machine start not tested** (V-5 in the task list).

---

## Part B: Engine and generator limitations (Milestones 2 and 3)

Written for: engineers working on TestDataIQ, including the Milestone 4 (MCP integration) work.

This section records the limitations of the validation engine (Milestone 2) and the deterministic
synthetic data generator (Milestone 3) as they stand before MCP integration begins. Each entry lists
its description, an example, its impact, its severity, a workaround, and a possible future improvement.

Severity scale used below:

- **Low**: documented behavior that is expected; no correct output is affected.
- **Medium**: output is correct for the stated scope, but a caller can misread or misuse it.
- **High**: output can be wrong for a realistic input and should be checked before use.

---

## 1. Scenario coverage when the record count is smaller than the scenario count

**Description**

The generator plans every feasible scenario first, then assigns them to records in round-robin order.
When `recordCount` is smaller than the number of feasible scenarios, only the first `recordCount`
scenarios are represented in the output. The rest are returned in `GenerationResult.uncoveredScenarios()`
with a reason. The generator never claims full coverage in this case.

This is expected behavior, not a defect. The count limit (1..100) is a deliberate request constraint.

**Example**

With the standard rule set (12 rules: name, age, balance, email, and mobile constraints), `POSITIVE`,
`NEGATIVE`, and `BOUNDARY` categories, and seed 42, the planner finds 31 feasible scenarios.
Requesting 6 records returns:

```
matched=6 mismatched=0 uncovered=25
```

Only 6 scenarios are covered (POS-001 and NEG-001 through NEG-005). The 25 others are listed as uncovered.

**Impact**

A small request gives a partial view of the rule set. A caller who reads only the records, without
checking `uncoveredScenarios`, could assume that every rule was exercised.

**Severity**

Low. This is documented behavior, and the uncovered list is always present.

**Workaround**

- Request a count at least equal to the number of scenarios. Check `scenarios().size()` against
  `requestedCount` and `uncoveredScenarios().size()` before relying on the output.
- Treat `uncoveredScenarios()` as part of the result, and report it to the user.

**Potential future improvement**

- Add a coverage summary to the response, such as `coveredScenarios / totalScenarios`.
- Offer a "minimum count" suggestion in the error or response when coverage is partial.
- Allow the caller to pick a subset of scenarios by category or rule, so a small count covers
  what matters.

---

## 2. UNIQUE constraint with repeated boundary values

**Description**

Uniqueness is checked across the whole dataset. Boundary scenarios on a numeric UNIQUE field (for
example `Unique(age)` with `Min 18` and `Max 65`) target specific values such as 17, 18, 19, 64, 65,
and 66. If the record count is large enough to reuse a targeted value, the second record repeats the
value and the engine reports a UNIQUE violation on it.

The generator does not reserve targeted values in a way that avoids every repeat. When a boundary
record repeats a value that another record already uses, the generator records it as a
`MISMATCH`, with a reason that names the unexpected violation. The validation result is correct.
The mismatch is a limitation of the generator's value planning, not of the validator.

Positive records avoid values reserved for other records, but boundary records do not have that
protection once the count exceeds the number of distinct boundary values.

**Example**

Rules: `Min(age, 18)`, `Max(age, 65)`, `Unique(age)`. Request 8 records with `BOUNDARY` categories and
seed 12. The boundary scenarios produce ages 17, 18, 19, 64, 65, 66, and then two repeats:

- Record 6 carries age 17 again. It violates `Min(age, 18)`, as the scenario intended, and also
  `Unique(age)`. The scenario expected only the Min violation, so it is a `MISMATCH`.
- Record 7 carries age 18 again. It violates only `Unique(age)`. A `VALID` expectation is not met,
  so it is a `MISMATCH`.

The test `ValidationMismatchTest.repeatedBoundaryValueOnUniqueFieldIsFlaggedAsMismatchWithAReason`
pins this behavior. `mismatchCount()` is 2 and `matchedCount()` is 6.

**Impact**

- With a count above the number of distinct boundary values, a caller who counts `MISMATCH` results
  as generator failures gets false alarms.
- A caller who trusts `matchedCount()` as the only quality signal could miss the repeats if they do not
  inspect `violatedRuleIds`.
- Records with a unique boundary value still reflect real validation results, so a downstream test
  that uses them will see the same violation the engine reports.

**Severity**

Medium. The mismatch is detected and reported, not hidden, so output is never silently wrong. But the
mismatch count is inflated in this case, and the generator does not pick an unused value to avoid it.

**Workaround**

- Keep the record count at or below the number of distinct boundary values for each UNIQUE field.
  For the age example, that is 6 distinct boundary values.
- Read the `mismatchReason` for each mismatch. A reason that names a UNIQUE rule on a boundary record
  is this known limitation, not a validator bug.
- Drop UNIQUE from fields that are only used to check boundaries, if the scenario does not need it.

**Potential future improvement**

- When a boundary value is already used on a UNIQUE field, choose an unused value within the same
  boundary class (for example, another value above the minimum), and report the substitution in the
  scenario reason. This would avoid the mismatch rather than report it.
- Report the repeat as a dedicated uncovered-scenario reason, so it is separate from a true mismatch.

---

## 3. Email validation uses a pragmatic regex, not full RFC 5322

**Description**

Email checks in `ValidationEngine` and in the generator's feasibility probes use one regex:

```
[A-Za-z0-9._%+-]+@(?:[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?\.)+[A-Za-z]{2,}
```

This matches an ordinary `local@domain.tld` address. It does not implement RFC 5322. As a result it:

- rejects some addresses that RFC 5322 allows (quoted local parts, `!#$&'*/=?^`{|}~` in the local part,
  and internationalized domains), and
- accepts some addresses that RFC 5322 forbids, because the local part only checks the character set,
  not dot placement.

The regex was tightened in Milestone 2 so that `ada@-example.com` is rejected, because a domain label
cannot start with a hyphen.

**Example**

Accepted by the engine but invalid under RFC 5322:

- `.ada@example.com` (leading dot in the local part)
- `ada..lovelace@example.com` (consecutive dots)

Rejected by the engine but valid under RFC 5322:

- `"ada lovelace"@example.com` (quoted local part with a space)
- `ada!lovelace@example.com` (the `!` character is allowed but not in the regex character set)
- `ada@bücher.example` (internationalized domain)

**Impact**

- Test data may include addresses that a stricter downstream system would reject, so an email
  that passes this engine is not guaranteed to be valid elsewhere.
- Negative `EMAIL_FORMAT` scenarios use a malformed address that the regex rejects. A scenario that
  expects an RFC-valid address to be flagged would be wrong.
- Uniqueness on email is case-sensitive, so `Ada@x.io` and `ada@x.io` are distinct, while many mail
  systems treat them as the same mailbox.

**Severity**

Medium. The regex is correct for the stated scope of the product (ordinary addresses). Errors appear
only for unusual addresses, but they can be silent if the caller relies on the result as a full
RFC check.

**Workaround**

- Describe the check in user-facing text as "basic email format", not "RFC-compliant".
- Avoid generating or accepting quoted, internationalized, or unusual local-part addresses in test
  data until the validator supports them.
- If a downstream system needs strict validation, run it separately on the generated addresses.

**Potential future improvement**

- Replace the regex with a documented, RFC-based parser, or a maintained library, and keep the current
  regex as a fast pre-check.
- Add a rule parameter or operator for "strict email" so callers can choose.
- Add tests that pin accepted and rejected address examples, including the cases above.

---

## 4. Default generation ranges when constraints are missing

**Description**

When a numeric or money field has no lower or upper bound in the rule set, the generator uses a
default domain. These defaults come from `FieldConstraints` and are applied only to the missing side:

- **Age (INTEGER)**: default range 18 to 90, inclusive.
  - If only `Min` is given, the top is 90. If `Min` is above 90, the top is `Min` itself.
  - If only `Max` is given, the bottom is 18, or `Max` if `Max` is below 18.
- **Account balance (DECIMAL, stored in cents)**: default range 0.00 to 10,000.00, inclusive
  (0 to 1,000,000 cents).
  - The same rule applies: a missing side takes the default, clamped to the other bound.

The age default is a generation choice, not a validation rule. The validator does not enforce it. A
record with age 95 is valid if no `Max` rule is configured.

The balance default is recorded in code only (`FieldConstraints`). It is not described in
`PRD.md` or `ARCHITECTURE.md`. This document is the first written record of it.

**Example**

Rules: `Min(age, 18)` only. Generated ages fall between 18 and 90. An age of 90 is possible, and
an age of 91 is never generated, even though the validator would accept 91.

Rules: none for balance. Generated balances fall between 0.00 and 10,000.00. The sample output
earlier showed `accountBalance=3779.20` and `accountBalance=8025.24`, both inside that range.

**Impact**

- Unconstrained fields produce values that look realistic but are narrower than the validator would
  accept. A caller testing "very old customers" or "very large balances" will not get them unless the
  rule set states the bounds.
- The defaults are hidden from the caller unless they read the code. A test author who assumes the
  generator covers the full domain will be wrong.
- Balance default is undocumented outside the code, so a reviewer may not know it exists.

**Severity**

Low for typical use. Medium if a test relies on the full domain of an unconstrained field, because
the gap between the generated range and the accepted range is not visible in the output.

**Workaround**

- State the bounds explicitly in the rule set: `Min` and `Max` for age and balance. Explicit bounds
  override the defaults.
- Do not rely on the generator to produce out-of-range values for unconstrained fields. Use a
  NEGATIVE scenario with an explicit bound if that is what is needed.
- Check the defaults in `FieldConstraints` (`DEFAULT_AGE_LOW`, `DEFAULT_AGE_HIGH`,
  `DEFAULT_BALANCE_LOW_CENTS`, `DEFAULT_BALANCE_HIGH_CENTS`) when a test depends on them.

**Potential future improvement**

- Add the default ranges to `docs/ARCHITECTURE.md` (or the request documentation), so they are
  visible to callers.
- Return the effective range for each field in the generation result, so a caller can see what was
  used.
- Make the defaults configurable per request, instead of fixed constants.

---

## Summary

| # | Limitation | Severity | Status |
|---|---|---|---|
| 1 | Partial coverage when count < scenario count | Low | Expected behavior |
| 2 | Repeated boundary values on UNIQUE fields | Medium | Known generator limitation |
| 3 | Pragmatic email regex, not RFC 5322 | Medium | Known validator limitation |
| 4 | Default generation ranges for age and balance | Low (Medium if relied on) | Documented here for the first time |
