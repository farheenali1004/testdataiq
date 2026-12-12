import { render, screen, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { generationFixture } from '../test/fixtures'
import { ResultsView } from './ResultsView'

describe('ResultsView', () => {
  it('renders one row per generated record with MATCH and MISMATCH badges', () => {
    render(<ResultsView result={generationFixture()} />)

    const table = screen.getByRole('table', { name: 'Generated customer records with scenario and validation results' })
    const rows = within(table).getAllByRole('row')
    expect(rows).toHaveLength(3) // header + two records

    expect(within(table).getByRole('cell', { name: 'Asha Rao' })).toBeInTheDocument()
    expect(within(table).getByText('MATCH', { selector: '.badge' })).toHaveClass('badge--match')
    expect(within(table).getByText('MISMATCH', { selector: '.badge' })).toHaveClass('badge--mismatch')
  })

  it('shows incomplete coverage and the uncovered scenarios clearly', () => {
    render(<ResultsView result={generationFixture()} />)

    expect(screen.getByRole('heading', { name: 'Scenario coverage' })).toBeInTheDocument()
    expect(screen.getByText(/Coverage is incomplete: 1 of 2/)).toBeInTheDocument()
    expect(screen.getByText(/Negative balance: No record generated for this scenario/)).toBeInTheDocument()
  })

  it('lists mismatches with their reason', () => {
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
})
