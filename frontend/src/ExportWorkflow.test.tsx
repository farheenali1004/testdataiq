import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import App from './App'
import { analyzeRequirements, generateData } from './api/client'
import { analysisFixture, generationFixture } from './test/fixtures'

vi.mock('./api/client', async (importOriginal) => {
  const actual = await importOriginal<typeof import('./api/client')>()
  return { ...actual, analyzeRequirements: vi.fn(), generateData: vi.fn() }
})

const analyzeMock = vi.mocked(analyzeRequirements)
const generateMock = vi.mocked(generateData)

function readBlob(blob: Blob): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result))
    reader.onerror = () => reject(reader.error)
    reader.readAsText(blob)
  })
}

/** Runs the workflow up to a successful generation with seed 2026 and 12 records. */
async function generateWithSeed(user: ReturnType<typeof userEvent.setup>) {
  await user.selectOptions(screen.getByRole('combobox', { name: 'Start from a testing example' }), 'registration')
  await user.click(screen.getByRole('button', { name: 'Analyze requirements' }))
  await user.click(await screen.findByRole('button', { name: 'Approve plan' }))
  await user.type(screen.getByRole('textbox', { name: 'Random seed (optional)' }), '2026')
  await user.click(screen.getByRole('button', { name: 'Generate data' }))
  await screen.findByRole('heading', { name: /generated data/i })
}

describe('export workflow', () => {
  let createObjectURL: ReturnType<typeof vi.fn>
  let anchorClicks: { download: string; blob: Blob | null }[]

  beforeEach(() => {
    analyzeMock.mockReset()
    generateMock.mockReset()
    analyzeMock.mockResolvedValue(analysisFixture())
    generateMock.mockResolvedValue(generationFixture({ seed: 2026, recordCount: 12 }))
    anchorClicks = []
    createObjectURL = vi.fn(() => 'blob:export-test')
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL, revokeObjectURL: vi.fn() }))
    // Record which blob each download link pointed at; the blob URL is not navigated in jsdom.
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      anchorClicks.push({ download: this.download, blob: createObjectURL.mock.calls.at(-1)?.[0] as Blob | null })
    })
  })

  it('shows no export controls before generation', async () => {
    const user = userEvent.setup()
    render(<App />)
    await user.selectOptions(screen.getByRole('combobox', { name: 'Start from a testing example' }), 'registration')
    await user.click(screen.getByRole('button', { name: 'Analyze requirements' }))
    await screen.findByRole('button', { name: 'Approve plan' })

    expect(screen.queryByRole('button', { name: 'Download CSV' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Download JSON' })).not.toBeInTheDocument()
  })

  it('enables both downloads after generation and downloads the current results without new API calls', async () => {
    const user = userEvent.setup()
    render(<App />)
    await generateWithSeed(user)
    const analyzeCalls = analyzeMock.mock.calls.length
    const generateCalls = generateMock.mock.calls.length

    await user.click(screen.getByRole('button', { name: 'Download CSV' }))
    await user.click(screen.getByRole('button', { name: 'Download JSON' }))

    expect(anchorClicks.map((c) => c.download)).toEqual(['customer-registration-seed-2026.csv', 'customer-registration-seed-2026.json'])
    expect(anchorClicks[0].blob?.type).toBe('text/csv;charset=utf-8')
    expect(anchorClicks[1].blob?.type).toBe('application/json;charset=utf-8')
    expect(analyzeMock.mock.calls.length).toBe(analyzeCalls)
    expect(generateMock.mock.calls.length).toBe(generateCalls)
  })

  it('exports the same values, record by record, that the results table shows', async () => {
    const user = userEvent.setup()
    render(<App />)
    await generateWithSeed(user)
    const table = screen.getByRole('table', { name: 'Generated customer records with scenario and validation results' })
    const displayedRows = within(table).getAllByRole('row').slice(1)

    await user.click(screen.getByRole('button', { name: 'Download CSV' }))
    const csv = await readBlob(anchorClicks.at(-1)!.blob!)
    // The fixture values contain no commas or quotes, so a plain split is exact for this check.
    const exported = csv.replace(/^\uFEFF/, '').trimEnd().split('\r\n').slice(1).map((line) => line.split(','))

    expect(exported).toHaveLength(displayedRows.length)
    displayedRows.forEach((row, i) => {
      const cell = within(row).getAllByRole('cell').map((c) => c.textContent ?? '')
      expect(exported[i]).toEqual([
        cell[0], // customerId
        cell[1], // customerName
        cell[2], // age
        cell[3], // email
        cell[4], // mobileNumber
        cell[5], // accountBalance
        cell[6], // scenarioId
        cell[7], // testCategory
        cell[8], // expectedResult
        cell[9], // actualResult
        cell[10] === 'None' ? '' : cell[10].replace(/, /g, ';'), // violatedRuleIds
        cell[11] === 'As Expected' ? 'MATCH' : 'MISMATCH', // matchStatus: the screen shows plain words, the file keeps the backend value
      ])
    })
  })

  it('removes results and export controls when the requirements change', async () => {
    const user = userEvent.setup()
    render(<App />)
    await generateWithSeed(user)

    await user.type(screen.getByRole('textbox', { name: 'Business requirements' }), ' Phone is optional.')

    expect(screen.queryByRole('button', { name: 'Download CSV' })).not.toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: /generated data/i })).not.toBeInTheDocument()
  })

  it('removes results when a generation input such as the record count changes', async () => {
    const user = userEvent.setup()
    render(<App />)
    await generateWithSeed(user)

    const count = screen.getByRole('textbox', { name: 'Number of records' })
    await user.clear(count)
    await user.type(count, '5')

    expect(screen.queryByRole('button', { name: 'Download JSON' })).not.toBeInTheDocument()
  })

  it('clears results when the dataset name changes, because the results carry that name', async () => {
    const user = userEvent.setup()
    render(<App />)
    await generateWithSeed(user)

    const name = screen.getByRole('textbox', { name: 'Dataset name' })
    await user.clear(name)
    await user.type(name, 'Renamed')

    expect(screen.queryByRole('button', { name: 'Download CSV' })).not.toBeInTheDocument()
  })
})
