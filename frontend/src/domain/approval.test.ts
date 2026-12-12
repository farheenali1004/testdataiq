import { describe, expect, it } from 'vitest'
import { isAnalysisStale, isPlanApproved, planFromAnalysis } from './approval'
import { analysisFixture } from '../test/fixtures'

describe('plan approval', () => {
  const analysed = { requirements: 'Age must be 18 to 65.' }
  const approval = { analysisId: 1, rules: planFromAnalysis(analysisFixture().rules) }

  it('is approved only for the analysis it was given for, with unchanged requirements', () => {
    expect(isPlanApproved(approval, 1, analysed, 'Age must be 18 to 65.')).toBe(true)
  })

  it('is invalid after the requirements change', () => {
    expect(isAnalysisStale('Age must be 18 to 70.', analysed)).toBe(true)
    expect(isPlanApproved(approval, 1, analysed, 'Age must be 18 to 70.')).toBe(false)
  })

  it('is invalid for a different or missing analysis', () => {
    expect(isPlanApproved(approval, 2, analysed, 'Age must be 18 to 65.')).toBe(false)
    expect(isPlanApproved(approval, null, analysed, 'Age must be 18 to 65.')).toBe(false)
    expect(isPlanApproved(null, 1, analysed, 'Age must be 18 to 65.')).toBe(false)
  })

  it('keeps only field, operator and value from the extracted rules', () => {
    expect(planFromAnalysis(analysisFixture().rules)[0]).toEqual({ field: 'age', operator: 'BETWEEN', value: '18,65' })
  })
})
