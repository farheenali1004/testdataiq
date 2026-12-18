import { render, screen, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { generationFixture } from '../test/fixtures'
import { ResultsView } from './ResultsView'

describe('ResultsView', () => {
  it('renders one row per generated record with plain-language status badges', () => {
    render(<ResultsView result={generationFixture()} />)

    const table = screen.getByRole('table', { name: 'Generated customer records with scenario and validation results' })
    const rows = within(table).getAllByRole('row')
    expect(rows).toHaveLength(3) // header + two records

    expect(within(table).getByRole('cell', { name: 'Asha Rao' })).toBeInTheDocument()
    expect(within(table).getByText('As Expected', { selector: '.badge' })).toHaveClass('badge--match')
    expect(within(table).getByText('Unexpected Result', { selector: '.badge' })).toHaveClass('badge--mismatch')
    expect(within(table).queryByText('MATCH')).not.toBeInTheDocument()
    expect(within(table).queryByText('MISMATCH')).not.toBeInTheDocument()
  })

  it('shows incomplete coverage and the uncovered scenarios clearly', () => {
    render(<ResultsView result={generationFixture()} />)

    expect(screen.getByRole('heading', { name: 'Scenario coverage' })).toBeInTheDocument()
    expect(screen.getByText(/Coverage is incomplete: 1 of 2/)).toBeInTheDocument()
    expect(screen.getByText(/Negative balance: No record generated for this scenario/)).toBeInTheDocument()
  })

  it('lists unexpected results with their reason', () => {
    render(<ResultsView result={generationFixture()} />)

    const table = screen.getByRole('table', { name: 'Records whose validation differs from the scenario' })
    expect(within(table).getByRole('cell', { name: 'S2' })).toBeInTheDocument()
    expect(within(table).getByRole('cell', { name: 'Expected VALID but rule R1 was violated' })).toBeInTheDocument()
  })

  it('shows complete coverage without an uncovered list when every scenario is covered', () => {
    const result = generationFixture({
      coverage: { complete: true, feasibleScenarios: 2, coveredScenarios: 2, uncovered: [] },
      mismatches: [],
    })
    render(<ResultsView result={result} />)
    expect(screen.getByText(/All 2 feasible scenarios are covered/)).toBeInTheDocument()
    expect(screen.queryByText(/Negative balance/)).not.toBeInTheDocument()
  })

  it('puts the customer data columns first, then the test-result columns', () => {
    render(<ResultsView result={generationFixture()} />)
    const table = screen.getByRole('table', { name: 'Generated customer records with scenario and validation results' })
    const headers = within(table).getAllByRole('columnheader').map((h) => h.textContent)
    expect(headers).toEqual([
      'Customer ID', 'Customer Name', 'Age', 'Email', 'Mobile', 'Balance',
      'Scenario', 'Category', 'Expected', 'Actual', 'Violations', 'Status',
    ])
    const first = within(within(table).getAllByRole('row')[1]).getAllByRole('cell').map((c) => c.textContent)
    expect(first.slice(0, 6)).toEqual(['C-001', 'Asha Rao', '30', 'asha@example.com', '9000000001', '100.00'])
  })

  it('shows the backend summary values and explains negative records', () => {
    const result = generationFixture({
      summary: {
        totalRecords: 12, validRecords: 5, invalidRecords: 7, matchedRecords: 11, mismatchedRecords: 1,
        recordsByCategory: { POSITIVE: 4, NEGATIVE: 5, BOUNDARY: 3 }, violationsByRuleId: { R1: 2 },
      },
      coverage: { complete: false, feasibleScenarios: 14, coveredScenarios: 12, uncovered: [] },
    })
    render(<ResultsView result={result} />)
    const stats = document.querySelector('.stats') as HTMLElement
    const stat = (label: string) => within(stats).getByText(label).nextElementSibling?.textContent
    expect(stat('Total generated records')).toBe('12')
    expect(stat('Positive records')).toBe('4')
    expect(stat('Negative records')).toBe('5')
    expect(stat('Boundary records')).toBe('3')
    expect(stat('Scenario coverage')).toBe('12 of 14')
    expect(stat('Unexpected results')).toBe('1')
    expect(screen.getByText('Negative records intentionally violate business rules to support testing.')).toBeInTheDocument()
  })

  it('does not claim full coverage when the backend reports uncovered scenarios', () => {
    render(<ResultsView result={generationFixture()} />)
    expect(screen.queryByText(/All \d+ feasible scenarios are covered/)).not.toBeInTheDocument()
  })

  it('makes the scrollable tables keyboard reachable and labelled', () => {
    render(<ResultsView result={generationFixture()} />)
    const regions = Array.from(document.querySelectorAll<HTMLElement>('.table-wrap'))
    expect(regions).toHaveLength(2) // records and unexpected results
    for (const region of regions) {
      expect(region).toHaveAttribute('role', 'region')
      expect(region).toHaveAttribute('tabindex', '0')
      expect(region).toHaveAccessibleName()
    }
    const records = screen.getByRole('region', { name: 'Records' })
    const hintId = records.getAttribute('aria-describedby')!
    expect(document.getElementById(hintId)).toHaveTextContent(/arrow keys/)
  })

  it('keeps the export buttons available with the results', () => {
    render(<ResultsView result={generationFixture()} />)
    expect(screen.getByRole('button', { name: 'Download CSV' })).toBeEnabled()
    expect(screen.getByRole('button', { name: 'Download JSON' })).toBeEnabled()
  })
})
