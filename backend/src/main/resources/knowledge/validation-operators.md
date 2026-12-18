# Validation Operators

Source ID: testdataiq-validation-operators-v1
Derived from: `backend/src/main/java/com/testdataiq/backend/validation/Operator.java`, `Rule.java`, `RuleParser.java` and `ValidationEngine.java`.

Operator names are matched exactly (case-sensitive). Only the operators below exist.

## Operators

| Operator | Takes argument | Argument | Behavior |
|---|---|---|---|
| `REQUIRED` | No | None | Fails when the value is null or, for text, blank. |
| `MIN` | Yes | Decimal number | Inclusive lower bound. Value must be >= argument. |
| `MAX` | Yes | Decimal number | Inclusive upper bound. Value must be <= argument. |
| `MIN_LENGTH` | Yes | Whole number, >= 0 | Minimum length in Unicode code points. |
| `MAX_LENGTH` | Yes | Whole number, >= 0 | Maximum length in Unicode code points. |
| `EXACT_LENGTH` | Yes | Whole number, >= 0 | Exact length in Unicode code points. |
| `EMAIL_FORMAT` | No | None | Value must match a basic email pattern. |
| `UNIQUE` | No | None | No two records may hold the same value. Null values are ignored. |
| `DIGITS_ONLY` | No | None | Value must contain only the characters 0-9. |

## Rules

- `MIN` and `MAX` apply to numeric fields only (`age`, `accountBalance`).
- Length operators apply to text fields only.
- `EMAIL_FORMAT` applies to `email` only. `DIGITS_ONLY` applies to `customerId` and `mobileNumber`.
- Null values skip every rule except `REQUIRED`.
- An operator not listed for a field is rejected.

## Operator use by topic

- Adult or minimum age: `MIN` on `age`. Maximum age: `MAX` on `age`. Both are inclusive.
- Email validity: `EMAIL_FORMAT` on `email`. A malformed address fails this operator.
- Required fields: `REQUIRED`. Missing or blank text fails it.

## Examples (illustrations, not mandatory rules)

- `age` with `MIN 18` and `MAX 65` expresses an inclusive range.
- `mobileNumber` with `EXACT_LENGTH 10` and `DIGITS_ONLY` expresses ten digits.
- `customerName` with `MIN_LENGTH 2` expresses a minimum length of two characters.
