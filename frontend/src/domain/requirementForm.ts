import { SCENARIO_CATEGORIES, type GenerateRequest, type PlanRule, type ScenarioCategory } from '../api/types'

/** Limits mirrored from the backend (DataGenerationService, GenerationRequest, RequirementAnalyzer). */
export const LIMITS = {
  datasetNameMax: 120,
  requirementsMax: 4000,
  recordCountMin: 1,
  recordCountMax: 100,
} as const

export interface RequirementForm {
  datasetName: string
  requirements: string
  recordCount: string
  categories: ScenarioCategory[]
  seed: string
}

export type FormErrors = Partial<Record<keyof RequirementForm, string>>

export type SampleId = 'registration' | 'kyc' | 'email-uniqueness' | 'boundary'

export interface RequirementSample {
  id: SampleId
  /** Name shown in the sample selector. */
  label: string
  /** One line shown under the selector. */
  description: string
  /** Suggested dataset name. Applied only when the user has not typed their own name. */
  datasetName: string
  /** Plain-language requirements, written with the supported field and operator names. */
  requirements: string
}

/**
 * Ready-made testing examples. Each uses only the six supported fields and their operators. The KYC
 * example is a data-validation exercise with made-up data, not identity verification.
 */
export const REQUIREMENT_SAMPLES: readonly RequirementSample[] = [
  {
    id: 'registration',
    label: 'Customer registration',
    description: 'Age between 18 and 65, a valid email address, and an account balance that is not negative.',
    datasetName: 'Customer Registration',
    requirements:
      'Generate customer registration data. Customer age must be between 18 and 65. ' +
      'Email must be in a valid email format. Account balance cannot be negative.',
  },
  {
    id: 'kyc',
    label: 'KYC-style data validation (testing example)',
    description:
      'Testing example only, not real identity verification. Requires a customer name and a 10-digit mobile number, ' +
      'and a unique customer ID.',
    datasetName: 'KYC-Style Test Data',
    requirements:
      'Generate KYC-style test data for testing only, not real identity verification. ' +
      'Customer name is required. Mobile number is required and must be exactly 10 digits. ' +
      'Mobile number must contain digits only. Customer ID must be unique.',
  },
  {
    id: 'email-uniqueness',
    label: 'Email uniqueness testing',
    description: 'A required email address in a valid format, with no two records sharing an address.',
    datasetName: 'Email Uniqueness Test Data',
    requirements:
      'Generate test data for email uniqueness testing. Email is required. ' +
      'Email must be in a valid email format. Email must be unique.',
  },
  {
    id: 'boundary',
    label: 'Boundary value testing',
    description: 'Age between 18 and 65, and an account balance between 0 and 10000, so records fall on the limits.',
    datasetName: 'Boundary Value Test Data',
    requirements:
      'Generate boundary value test data. Customer age must be between 18 and 65. ' +
      'Account balance must be between 0 and 10000.',
  },
]

export function findSample(id: string): RequirementSample | undefined {
  return REQUIREMENT_SAMPLES.find((sample) => sample.id === id)
}

/**
 * The form fields a sample changes. Only the requirements text and, when it is safe, the dataset name.
 * A name the user typed is kept. Record count, seed and scenario categories are never changed.
 */
export function sampleFormPatch(form: RequirementForm, sample: RequirementSample): Partial<RequirementForm> {
  const current = form.datasetName.trim()
  const suggested = REQUIREMENT_SAMPLES.some((s) => s.datasetName === current)
  const replaceName = current === '' || suggested
  return replaceName
    ? { requirements: sample.requirements, datasetName: sample.datasetName }
    : { requirements: sample.requirements }
}

export const EMPTY_FORM: RequirementForm = {
  datasetName: '',
  requirements: '',
  recordCount: '10',
  categories: [...SCENARIO_CATEGORIES],
  seed: '',
}

/** A whole number from 1 to 100, or null. Decimals and text are rejected, not truncated. */
export function parseRecordCount(text: string): number | null {
  const trimmed = text.trim()
  if (!/^\d+$/.test(trimmed)) return null
  const value = Number(trimmed)
  return value >= LIMITS.recordCountMin && value <= LIMITS.recordCountMax ? value : null
}

/**
 * Seed rules: blank means "choose one" (see randomSeed). Otherwise an integer that JavaScript can
 * represent exactly, so the value sent to the backend is the value the user typed.
 */
export function seedError(text: string): string | undefined {
  const trimmed = text.trim()
  if (trimmed === '') return undefined
  if (!/^-?\d+$/.test(trimmed)) return 'Enter a whole number, or leave the seed empty.'
  if (!Number.isSafeInteger(Number(trimmed))) {
    return 'Seed must be between -9007199254740991 and 9007199254740991.'
  }
  return undefined
}

export function seedFromText(text: string): number | undefined {
  const trimmed = text.trim()
  return trimmed === '' ? undefined : Number(trimmed)
}

/** A fresh seed in 1..2147483647, from the platform CSPRNG. The UI shows it, so the run can be repeated. */
export function randomSeed(): number {
  const buffer = new Uint32Array(1)
  globalThis.crypto.getRandomValues(buffer)
  return (buffer[0] % 2147483647) + 1
}

export function validateRequirementInput(form: RequirementForm): FormErrors {
  const errors: FormErrors = {}
  const name = form.datasetName.trim()
  if (name === '') errors.datasetName = 'Enter a dataset name.'
  else if (name.length > LIMITS.datasetNameMax) {
    errors.datasetName = `Dataset name must be ${LIMITS.datasetNameMax} characters or fewer.`
  }

  const requirements = form.requirements.trim()
  if (requirements === '') errors.requirements = 'Describe the business requirements in your own words.'
  else if (requirements.length > LIMITS.requirementsMax) {
    errors.requirements = `Requirements must be ${LIMITS.requirementsMax} characters or fewer (currently ${requirements.length}).`
  }
  return errors
}

export function validateGenerationInput(form: RequirementForm): FormErrors {
  const errors: FormErrors = {}
  if (parseRecordCount(form.recordCount) === null) {
    errors.recordCount = `Enter a whole number from ${LIMITS.recordCountMin} to ${LIMITS.recordCountMax}.`
  }
  if (form.categories.length === 0) errors.categories = 'Select at least one scenario category.'
  const seed = seedError(form.seed)
  if (seed) errors.seed = seed
  return errors
}

/** All mandatory inputs of the form, checked together. */
export function validateForm(form: RequirementForm): FormErrors {
  return { ...validateRequirementInput(form), ...validateGenerationInput(form) }
}

export function hasErrors(errors: FormErrors): boolean {
  return Object.values(errors).some((message) => message !== undefined)
}

/** Builds the exact body of POST /api/generate. The form must already be valid. */
export function toGenerateRequest(form: RequirementForm, rules: PlanRule[], seed: number): GenerateRequest {
  const recordCount = parseRecordCount(form.recordCount)
  if (recordCount === null) throw new Error('recordCount is not valid; validate the form first')
  return {
    datasetName: form.datasetName.trim(),
    rules,
    recordCount,
    categories: SCENARIO_CATEGORIES.filter((c) => form.categories.includes(c)),
    seed,
  }
}
