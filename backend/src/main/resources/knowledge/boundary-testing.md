# Positive, Negative and Boundary Test Design

Source ID: testdataiq-boundary-testing-v1
Derived from: `backend/src/main/java/com/testdataiq/backend/generation/ScenarioPlanner.java` and `validation/ValidationEngine.java`.

## Definitions

- **Positive**: a record that satisfies every configured rule.
- **Negative**: a record that violates exactly one configured rule.
- **Boundary**: a record whose target value sits on or just beside a configured bound.

## Boundary points

For a `MIN` bound, the planner produces an invalid point just below the bound and a valid point at the bound. Integer and decimal fields use different step sizes (whole units for `age`, cents for `accountBalance`). Each point is labeled with the rule it tests.

For `MIN_LENGTH`, the planner uses a point one below the length (invalid, when the length is at least 1), a point at the length (valid), and a point one above (valid).

For `EXACT_LENGTH`, the planner uses one below (invalid), at (valid), and one above (invalid).

## Example (illustration, not a mandatory rule)

Rules: `age` `MIN 18`, `age` `MAX 65`.

- Boundary, invalid: age 17 (just below MIN 18).
- Boundary, valid: age 18 (at MIN 18).
- Negative, invalid: an age that violates MAX 65, such as 66.
- Positive: an age that satisfies both rules, such as 30.

## Feasibility

A candidate is kept only when the existing validation engine confirms it. Valid candidates must violate nothing. Invalid candidates must violate exactly their target rule. Candidates that fail this check are reported as uncovered, with a reason.

## Adult customer age

The validation engine has no built-in "adult" concept. A requirement such as "customers must be adults" maps to an age minimum: `age` with `MIN 18`. Under that rule:
- age 18 is valid (at the minimum),
- age 17 is invalid (just below the minimum).

The number 18 is an example of how such a requirement is expressed. Whether 18 is the correct threshold is a requirement decision, not a rule of the engine.

## Minimum and maximum age boundaries

For an `age` field with both `MIN` and `MAX`, the planner tests these points:
- at MIN: valid (for example, 18 with MIN 18),
- just below MIN: invalid (for example, 17),
- just below MAX: valid (for example, 64 with MAX 65),
- at MAX: valid (65),
- just above MAX: invalid (66).

Minimum and maximum ages are inclusive: a value equal to a bound passes.

## Invalid email test cases

`EMAIL_FORMAT` accepts a value only when the whole text matches a basic pattern: a local part of letters, digits, dots, underscores, percent, plus or hyphen signs; exactly one `@`; and a domain of dot-separated labels ending in a top-level label of at least two letters.

Examples of invalid addresses for negative tests:
- `customer.example.com` (no `@`)
- `@example.com` (empty local part)
- `customer@` (empty domain)
- `customer@example` (no dot, so no top-level domain)
- `customer@example.c` (top-level label shorter than two letters)
- `customer name@example.com` (contains a space)
- `customer@@example.com` (two `@` signs)

Example of a valid address: `customer@example.com`.

The generator also produces malformed addresses for negative `EMAIL_FORMAT` scenarios.

## Scope

Boundary points are derived from the rules supplied. They do not add rules, and they do not define what a correct business boundary is.
