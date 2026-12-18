/** The fields Version 1 can validate and generate (mirrors the backend Field enum and docs/API_CONTRACT.md). */
export const SUPPORTED_FIELDS = [
  { name: 'customerId', description: 'Customer identifier. Text, can be required, length-limited or unique.' },
  { name: 'customerName', description: 'Full name of the customer. Text with optional length rules.' },
  { name: 'age', description: 'Age in whole years. Whole number with minimum and maximum limits.' },
  { name: 'email', description: 'Email address. Text with email-format and uniqueness rules.' },
  { name: 'mobileNumber', description: 'Mobile phone number. Digits-only text with length rules.' },
  { name: 'accountBalance', description: 'Account balance. Decimal amount with minimum and maximum limits.' },
] as const
