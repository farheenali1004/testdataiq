import { useState } from 'react'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import {
  EMPTY_FORM,
  REQUIREMENT_SAMPLES,
  findSample,
  sampleFormPatch,
  validateRequirementInput,
  type FormErrors,
  type RequirementForm,
  type SampleId,
} from '../domain/requirementForm'
import { RequirementsForm } from './RequirementsForm'

function Harness({ initial, onAnalyze, onLoadSample }: { initial: RequirementForm; onAnalyze: () => void; onLoadSample?: (id: SampleId) => void }) {
  const [form, setForm] = useState(initial)
  const [errors, setErrors] = useState<FormErrors>({})
  return (
    <RequirementsForm
      form={form}
      errors={errors}
      busy={false}
      onChange={(patch) => setForm((previous) => ({ ...previous, ...patch }))}
      onLoadSample={(id) => {
        const sample = findSample(id)
        if (!sample) return
        setForm((previous) => ({ ...previous, ...sampleFormPatch(previous, sample) }))
        onLoadSample?.(id)
      }}
      onAnalyze={() => {
        const found = validateRequirementInput(form)
        setErrors(found)
        if (Object.keys(found).length === 0) onAnalyze()
      }}
    />
  )
}

describe('RequirementsForm', () => {
  it('shows validation errors for missing mandatory inputs and does not analyze', async () => {
    const user = userEvent.setup()
    const onAnalyze = vi.fn()
    render(<Harness initial={EMPTY_FORM} onAnalyze={onAnalyze} onLoadSample={vi.fn()} />)

    await user.click(screen.getByRole('button', { name: 'Analyze requirements' }))

    expect(onAnalyze).not.toHaveBeenCalled()
    expect(screen.getByRole('textbox', { name: 'Dataset name' })).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByRole('textbox', { name: 'Business requirements' })).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByText(/requirements/i, { selector: '.field__error' })).toBeInTheDocument()
  })

  it('offers each testing example by a readable name, with the KYC example labelled as a testing example', () => {
    render(<Harness initial={EMPTY_FORM} onAnalyze={vi.fn()} />)
    const select = screen.getByRole('combobox', { name: 'Start from a testing example' })
    const labels = Array.from(select.querySelectorAll('option')).map((o) => o.textContent)
    expect(labels).toEqual([
      'Choose an example',
      'Customer registration',
      'KYC-style data validation (testing example)',
      'Email uniqueness testing',
      'Boundary value testing',
    ])
    expect(REQUIREMENT_SAMPLES.find((s) => s.id === 'kyc')?.description).toMatch(/not real identity verification/i)
  })

  it('populates the requirements textarea when an example is selected, without analysing', async () => {
    const user = userEvent.setup()
    const onAnalyze = vi.fn()
    const onLoadSample = vi.fn()
    render(<Harness initial={EMPTY_FORM} onAnalyze={onAnalyze} onLoadSample={onLoadSample} />)

    await user.selectOptions(screen.getByRole('combobox', { name: 'Start from a testing example' }), 'boundary')

    expect(onLoadSample).toHaveBeenCalledWith('boundary')
    expect(onAnalyze).not.toHaveBeenCalled()
    expect(screen.getByRole('textbox', { name: 'Business requirements' })).toHaveValue(findSample('boundary')!.requirements)
    expect(screen.getByRole('textbox', { name: 'Dataset name' })).toHaveValue('Boundary Value Test Data')
  })

  it('suggests a dataset name when the name is empty, and keeps a name the user typed', async () => {
    const user = userEvent.setup()
    const { unmount } = render(<Harness initial={EMPTY_FORM} onAnalyze={vi.fn()} />)
    await user.selectOptions(screen.getByRole('combobox', { name: 'Start from a testing example' }), 'kyc')
    expect(screen.getByRole('textbox', { name: 'Dataset name' })).toHaveValue('KYC-Style Test Data')
    unmount()

    const typed = render(<Harness initial={{ ...EMPTY_FORM, datasetName: 'My onboarding data' }} onAnalyze={vi.fn()} />)
    await user.selectOptions(screen.getByRole('combobox', { name: 'Start from a testing example' }), 'kyc')
    expect(screen.getByRole('textbox', { name: 'Dataset name' })).toHaveValue('My onboarding data')
    expect(screen.getByRole('textbox', { name: 'Business requirements' })).toHaveValue(findSample('kyc')!.requirements)
    typed.unmount()
  })

  it('replaces a previously suggested dataset name with the newly selected example name', async () => {
    const user = userEvent.setup()
    render(<Harness initial={EMPTY_FORM} onAnalyze={vi.fn()} />)
    const select = screen.getByRole('combobox', { name: 'Start from a testing example' })
    await user.selectOptions(select, 'registration')
    expect(screen.getByRole('textbox', { name: 'Dataset name' })).toHaveValue('Customer Registration')
    await user.selectOptions(select, 'email-uniqueness')
    expect(screen.getByRole('textbox', { name: 'Dataset name' })).toHaveValue('Email Uniqueness Test Data')
  })

  it('keeps record count, seed and scenario categories when an example is selected', async () => {
    const user = userEvent.setup()
    render(<Harness initial={{ ...EMPTY_FORM, recordCount: '37', seed: '99', categories: ['NEGATIVE'] }} onAnalyze={vi.fn()} />)

    await user.selectOptions(screen.getByRole('combobox', { name: 'Start from a testing example' }), 'registration')

    expect(screen.getByRole('textbox', { name: 'Number of records' })).toHaveValue('37')
    expect(screen.getByRole('textbox', { name: 'Random seed (optional)' })).toHaveValue('99')
    expect(screen.getByRole('checkbox', { name: 'NEGATIVE' })).toBeChecked()
    expect(screen.getByRole('checkbox', { name: 'POSITIVE' })).not.toBeChecked()
  })

  it('lets the user edit the requirements after an example is selected', async () => {
    const user = userEvent.setup()
    render(<Harness initial={EMPTY_FORM} onAnalyze={vi.fn()} />)
    await user.selectOptions(screen.getByRole('combobox', { name: 'Start from a testing example' }), 'email-uniqueness')

    const box = screen.getByRole('textbox', { name: 'Business requirements' })
    await user.type(box, ' Also reject disposable domains.')

    expect(box).toHaveValue(`${findSample('email-uniqueness')!.requirements} Also reject disposable domains.`)
  })
})
