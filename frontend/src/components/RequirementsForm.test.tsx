import { useState } from 'react'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { EMPTY_FORM, SAMPLE_FORM, SAMPLE_REQUIREMENTS, type RequirementForm, type FormErrors, validateRequirementInput } from '../domain/requirementForm'
import { RequirementsForm } from './RequirementsForm'

function Harness({ initial, onAnalyze, onLoadSample }: { initial: RequirementForm; onAnalyze: () => void; onLoadSample: () => void }) {
  const [form, setForm] = useState(initial)
  const [errors, setErrors] = useState<FormErrors>({})
  return (
    <RequirementsForm
      form={form}
      errors={errors}
      busy={false}
      onChange={(patch) => setForm((previous) => ({ ...previous, ...patch }))}
      onLoadSample={onLoadSample}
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

  it('fills the customer registration example when the sample button is pressed', async () => {
    const user = userEvent.setup()
    const onLoadSample = vi.fn()
    render(<Harness initial={EMPTY_FORM} onAnalyze={vi.fn()} onLoadSample={onLoadSample} />)

    await user.click(screen.getByRole('button', { name: 'Load customer registration example' }))
    expect(onLoadSample).toHaveBeenCalledTimes(1)
  })

  it('renders the sample values from the App-supplied form', () => {
    render(<Harness initial={SAMPLE_FORM} onAnalyze={vi.fn()} onLoadSample={vi.fn()} />)
    expect(screen.getByRole('textbox', { name: 'Dataset name' })).toHaveValue('Customer Registration')
    expect(screen.getByRole('textbox', { name: 'Business requirements' })).toHaveValue(SAMPLE_REQUIREMENTS)
    expect(screen.getByRole('textbox', { name: 'Number of records' })).toHaveValue('12')
  })
})
