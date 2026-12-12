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

export const SAMPLE_REQUIREMENTS =
  'Generate customer registration data. Customer age must be between 18 and 65. ' +
  'Email must be unique. Account balance cannot be negative.'

export const SAMPLE_FORM: RequirementForm = {
  datasetName: 'Customer Registration',
  requirements: SAMPLE_REQUIREMENTS,
  recordCount: '12',
  categories: [...SCENARIO_CATEGORIES],
  seed: '',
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
