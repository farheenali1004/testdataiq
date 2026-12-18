# Supported Customer Fields

Source ID: testdataiq-supported-fields-v1
Derived from: `backend/src/main/java/com/testdataiq/backend/validation/Field.java` and `CustomerRecord.java`.

Field names are matched exactly and are case-sensitive. A rule may only use a field listed here.

## Fields

| Field name | Type | Meaning |
|---|---|---|
| `customerId` | TEXT | Customer identifier |
| `customerName` | TEXT | Customer's name |
| `age` | INTEGER | Customer's age as a whole number |
| `email` | TEXT | Customer's email address |
| `mobileNumber` | TEXT | Customer's mobile phone number |
| `accountBalance` | DECIMAL | Account balance, held as an exact decimal (not floating point) |

## Operators per field

- `customerId`: REQUIRED, MIN_LENGTH, MAX_LENGTH, EXACT_LENGTH, DIGITS_ONLY, UNIQUE
- `customerName`: REQUIRED, MIN_LENGTH, MAX_LENGTH, EXACT_LENGTH, UNIQUE
- `age`: REQUIRED, MIN, MAX, UNIQUE
- `email`: REQUIRED, MIN_LENGTH, MAX_LENGTH, EXACT_LENGTH, EMAIL_FORMAT, UNIQUE
- `mobileNumber`: REQUIRED, MIN_LENGTH, MAX_LENGTH, EXACT_LENGTH, DIGITS_ONLY, UNIQUE
- `accountBalance`: REQUIRED, MIN, MAX, UNIQUE

## Absence

A null value means the field is absent. Only REQUIRED reports absence. For text fields, a blank value also counts as missing for REQUIRED.

## Notes

- Any field not listed above is unsupported. Requirements about other fields cannot be expressed as rules.
- Field meanings above are descriptions of the data model, not business or regulatory rules.
