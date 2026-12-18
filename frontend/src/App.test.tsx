import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import App from './App'
import { ApiError, analyzeRequirements, generateData } from './api/client'
import { analysisFixture, generationFixture } from './test/fixtures'

// The UI talks to the backend only through the api/client module, so that module is mocked here.
vi.mock('./api/client', async (importOriginal) => {
  const actual = await importOriginal<typeof import('./api/client')>()
  return { ...actual, analyzeRequirements: vi.fn(), generateData: vi.fn() }
})

const analyzeMock = vi.mocked(analyzeRequirements)
const generateMock = vi.mocked(generateData)

/** Loads the sample, runs analysis and waits for the plan to be ready for review. */
async function analyseSample(user: ReturnType<typeof userEvent.setup>) {
  await user.selectOptions(screen.getByRole('combobox', { name: 'Start from a testing example' }), 'registration')
  await user.click(screen.getByRole('button', { name: 'Analyze requirements' }))
  return screen.findByRole('button', { name: 'Approve plan' })
}

describe('App workflow', () => {
  beforeEach(() => {
    analyzeMock.mockReset()
    generateMock.mockReset()
  })

  it('shows the AI analysis result after a successful analysis', async () => {
    analyzeMock.mockResolvedValue(analysisFixture())
    const user = userEvent.setup()
    render(<App />)

    const approve = await analyseSample(user)

    expect(analyzeMock).toHaveBeenCalledWith(expect.objectContaining({ requirements: expect.stringContaining('Email must be in a valid email format') }), expect.anything())
    expect(approve).toBeEnabled() // the reviewer can approve the analysed plan
    expect(screen.getByText('Plan not approved yet.')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Extracted rules' })).toBeInTheDocument()
    expect(screen.getByRole('cell', { name: 'Customer age must be between 18 and 65' })).toBeInTheDocument()
  })

  it('shows an error with retry when analysis fails', async () => {
    analyzeMock.mockRejectedValueOnce(new ApiError('MCP_TOOLS_NOT_USED', 'The model did not call the schema tool.', 502, ['Retry the analysis']))
    const user = userEvent.setup()
    render(<App />)

    await user.selectOptions(screen.getByRole('combobox', { name: 'Start from a testing example' }), 'registration')
    await user.click(screen.getByRole('button', { name: 'Analyze requirements' }))

    const alert = await screen.findByRole('alert')
    expect(within(alert).getByText('The model did not call the schema tool.')).toBeInTheDocument()
    expect(within(alert).getByText('Retry the analysis')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Approve plan' })).not.toBeInTheDocument()

    analyzeMock.mockResolvedValueOnce(analysisFixture())
    await user.click(within(alert).getByRole('button', { name: 'Retry analysis' }))
    expect(await screen.findByRole('button', { name: 'Approve plan' })).toBeInTheDocument()
  })

  it('enables generation only after the plan is approved', async () => {
    analyzeMock.mockResolvedValue(analysisFixture())
    const user = userEvent.setup()
    render(<App />)

    const approve = await analyseSample(user)
    const generate = screen.getByRole('button', { name: 'Generate data' })
    expect(generate).toBeDisabled()

    await user.click(approve)
    expect(screen.getByText('Plan approved. You can generate data.')).toBeInTheDocument()
    expect(generate).toBeEnabled()
  })

  it('invalidates approval when the requirements change', async () => {
    analyzeMock.mockResolvedValue(analysisFixture())
    const user = userEvent.setup()
    render(<App />)

    const approve = await analyseSample(user)
    await user.click(approve)
    expect(screen.getByRole('button', { name: 'Generate data' })).toBeEnabled()

    await user.type(screen.getByRole('textbox', { name: 'Business requirements' }), ' Phone numbers are optional.')

    expect(screen.getByText('Plan not approved yet.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Generate data' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Approve plan' })).toBeDisabled()
    expect(screen.getByText('Analyze again to approve the current requirements.')).toBeInTheDocument()
  })

  it('generates data from the approved plan and shows the results', async () => {
    analyzeMock.mockResolvedValue(analysisFixture())
    generateMock.mockResolvedValue(generationFixture())
    const user = userEvent.setup()
    render(<App />)

    await user.click(await analyseSample(user))
    await user.clear(screen.getByRole('textbox', { name: 'Number of records' }))
    await user.type(screen.getByRole('textbox', { name: 'Number of records' }), '12')
    await user.click(screen.getByRole('button', { name: 'Generate data' }))

    await waitFor(() => expect(generateMock).toHaveBeenCalledTimes(1))
    const [request] = generateMock.mock.calls[0]
    expect(request).toMatchObject({ recordCount: 12, categories: ['POSITIVE', 'NEGATIVE', 'BOUNDARY'] })
    expect(request.rules).toEqual([
      { field: 'age', operator: 'BETWEEN', value: '18,65' },
      { field: 'email', operator: 'UNIQUE', value: null },
      { field: 'accountBalance', operator: 'MIN', value: '0' },
    ])
    expect(typeof request.seed).toBe('number') // a random seed is chosen when the field is empty
    expect(await screen.findByRole('heading', { name: /generated data/i })).toBeInTheDocument()
  })

  it('shows a generation error with retry and keeps the plan approved', async () => {
    analyzeMock.mockResolvedValue(analysisFixture())
    generateMock.mockRejectedValueOnce(new ApiError('GENERATION_FAILED', 'Generation failed.', 500))
    const user = userEvent.setup()
    render(<App />)

    await user.click(await analyseSample(user))
    await user.click(screen.getByRole('button', { name: 'Generate data' }))

    const alert = await screen.findByRole('alert')
    expect(within(alert).getByText('Generation failed.')).toBeInTheDocument()
    expect(screen.getByText('Plan approved. You can generate data.')).toBeInTheDocument()

    generateMock.mockResolvedValueOnce(generationFixture())
    await user.click(within(alert).getByRole('button', { name: 'Retry generation' }))
    expect(await screen.findByRole('heading', { name: /generated data/i })).toBeInTheDocument()
  })
})

describe('requirement examples in the app', () => {
  beforeEach(() => {
    analyzeMock.mockReset()
    generateMock.mockReset()
  })

  it('makes no AI call when an example is selected', async () => {
    const user = userEvent.setup()
    render(<App />)

    await user.selectOptions(screen.getByRole('combobox', { name: 'Start from a testing example' }), 'kyc')

    expect(analyzeMock).not.toHaveBeenCalled()
    expect(generateMock).not.toHaveBeenCalled()
    expect((screen.getByRole('textbox', { name: 'Business requirements' }) as HTMLTextAreaElement).value).toContain('not real identity verification')
  })

  it('suggests the dataset name and keeps record count, seed and categories', async () => {
    const user = userEvent.setup()
    render(<App />)
    await user.clear(screen.getByRole('textbox', { name: 'Number of records' }))
    await user.type(screen.getByRole('textbox', { name: 'Number of records' }), '25')
    await user.type(screen.getByRole('textbox', { name: 'Random seed (optional)' }), '314')

    await user.selectOptions(screen.getByRole('combobox', { name: 'Start from a testing example' }), 'boundary')

    expect(screen.getByRole('textbox', { name: 'Dataset name' })).toHaveValue('Boundary Value Test Data')
    expect(screen.getByRole('textbox', { name: 'Number of records' })).toHaveValue('25')
    expect(screen.getByRole('textbox', { name: 'Random seed (optional)' })).toHaveValue('314')
    expect(screen.getByRole('checkbox', { name: 'BOUNDARY' })).toBeChecked()
  })

  it('withdraws an approval when a different example is selected', async () => {
    analyzeMock.mockResolvedValue(analysisFixture())
    const user = userEvent.setup()
    render(<App />)

    await user.click(await analyseSample(user))
    await user.click(screen.getByRole('button', { name: 'Approve plan' }))
    expect(screen.getByRole('button', { name: 'Generate data' })).toBeEnabled()

    await user.selectOptions(screen.getByRole('combobox', { name: 'Start from a testing example' }), 'email-uniqueness')

    expect(screen.getByRole('button', { name: 'Generate data' })).toBeDisabled()
    expect(screen.getByText('Analyze again to approve the current requirements.')).toBeInTheDocument()
    expect(analyzeMock).toHaveBeenCalledTimes(1) // selecting the example did not analyse again
  })
})
