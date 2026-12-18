import { describe, expect, it } from 'vitest'
import { EMPTY_FORM, LIMITS, REQUIREMENT_SAMPLES, findSample, sampleFormPatch, type RequirementForm } from './requirementForm'

describe('requirement examples', () => {
  it('provides the four testing examples with unique ids, within the input limits', () => {
    expect(REQUIREMENT_SAMPLES.map((s) => s.id)).toEqual(['registration', 'kyc', 'email-uniqueness', 'boundary'])
    for (const sample of REQUIREMENT_SAMPLES) {
      expect(sample.requirements.length).toBeGreaterThan(0)
      expect(sample.requirements.length).toBeLessThanOrEqual(LIMITS.requirementsMax)
      expect(sample.datasetName.length).toBeLessThanOrEqual(LIMITS.datasetNameMax)
    }
  })

  it('labels the KYC example as a testing example, not identity verification', () => {
    const kyc = findSample('kyc')!
    expect(kyc.label).toContain('testing example')
    expect(kyc.description).toMatch(/not real identity verification/i)
    expect(kyc.requirements).toMatch(/not real identity verification/i)
  })

  it('returns no sample for an unknown id', () => {
    expect(findSample('nope')).toBeUndefined()
  })

  it('replaces the requirements and suggests the name when the name is blank', () => {
    const sample = findSample('boundary')!
    expect(sampleFormPatch(EMPTY_FORM, sample)).toEqual({
      requirements: sample.requirements,
      datasetName: 'Boundary Value Test Data',
    })
  })

  it('replaces a name that is another example suggestion', () => {
    const form: RequirementForm = { ...EMPTY_FORM, datasetName: 'KYC-Style Test Data' }
    expect(sampleFormPatch(form, findSample('registration')!)).toEqual({
      requirements: findSample('registration')!.requirements,
      datasetName: 'Customer Registration',
    })
  })

  it('keeps a name the user typed, and never touches record count, seed or categories', () => {
    const form: RequirementForm = { ...EMPTY_FORM, datasetName: '  My data  ', recordCount: '40', seed: '7', categories: ['BOUNDARY'] }
    const patch = sampleFormPatch(form, findSample('kyc')!)
    expect(patch).toEqual({ requirements: findSample('kyc')!.requirements })
    expect(patch).not.toHaveProperty('recordCount')
    expect(patch).not.toHaveProperty('seed')
    expect(patch).not.toHaveProperty('categories')
  })
})
