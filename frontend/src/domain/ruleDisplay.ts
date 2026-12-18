const CONSTRAINT_LABELS: Record<string, string> = {
  REQUIRED: 'Required',
  MIN: 'Minimum value',
  MAX: 'Maximum value',
  BETWEEN: 'Range',
  MIN_LENGTH: 'Minimum length',
  MAX_LENGTH: 'Maximum length',
  EXACT_LENGTH: 'Exact length',
  EMAIL_FORMAT: 'Email format',
  DIGITS_ONLY: 'Digits only',
  UNIQUE: 'Unique',
}

/** A readable name for a backend operator. Unknown operators are shown as the backend sent them. */
export function constraintLabel(operator: string): string {
  return CONSTRAINT_LABELS[operator] ?? operator
}

/** The rule value for display. Operators without an argument show a dash. The stored value is never changed. */
export function ruleValueLabel(operator: string, value: string | null): string {
  if (value === null || value === '') return '—'
  if (operator === 'BETWEEN') {
    const [low, high] = value.split(',').map((part) => part.trim())
    if (low && high) return `${low} to ${high}`
  }
  return value
}
