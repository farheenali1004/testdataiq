import { render, screen, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import type { RagStatus } from '../api/types'
import { analysisFixture } from '../test/fixtures'
import { AnalysisPanel } from './AnalysisPanel'
import { RetrievedKnowledge } from './RetrievedKnowledge'

const retrieved: RagStatus = {
  status: 'RETRIEVED',
  sources: [
    { sourceId: 'kb-age-01', documentName: 'age-rules.md', chunkIndex: 2, similarityScore: 0.8734 },
    { sourceId: 'kb-email-03', documentName: 'email-formats.md', chunkIndex: 0, similarityScore: null },
  ],
}

describe('RetrievedKnowledge', () => {
  it('shows each retrieved source with document, source ID, chunk and similarity', () => {
    render(<RetrievedKnowledge rag={retrieved} />)

    const table = screen.getByRole('region', { name: 'Retrieved knowledge sources' })
    const rows = within(table).getAllByRole('row')
    expect(rows).toHaveLength(3) // header + two sources

    expect(within(table).getByRole('cell', { name: 'age-rules.md' })).toBeInTheDocument()
    expect(within(table).getByRole('cell', { name: 'kb-age-01' })).toBeInTheDocument()
    expect(within(table).getByRole('cell', { name: '2' })).toBeInTheDocument()
    expect(within(table).getByRole('cell', { name: '0.87' })).toBeInTheDocument()
    expect(within(table).getByRole('cell', { name: 'Not reported' })).toBeInTheDocument()
  })

  it('presents a successful retrieval as information, not a warning', () => {
    const { container } = render(<RetrievedKnowledge rag={retrieved} />)

    expect(screen.getByText('RETRIEVED', { selector: '.badge' })).toHaveClass('badge--info')
    expect(screen.getByText('Reference passages were added to the AI prompt.')).toBeInTheDocument()
    expect(container.querySelector('.notice--warning')).toBeNull()
    expect(container.querySelector('[role="status"]')).toBeNull()
  })

  it('explains NO_MATCHES without a source table', () => {
    render(<RetrievedKnowledge rag={{ status: 'NO_MATCHES', sources: [] }} />)

    expect(screen.getByText('No reference passages matched this analysis.')).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Retrieved knowledge sources' })).not.toBeInTheDocument()
  })

  it('says the analysis ran without knowledge for INDEX_UNAVAILABLE and RETRIEVAL_FAILED', () => {
    const { rerender } = render(<RetrievedKnowledge rag={{ status: 'INDEX_UNAVAILABLE', sources: [] }} />)
    expect(screen.getByText(/index is unavailable\. The analysis ran without it/)).toBeInTheDocument()

    rerender(<RetrievedKnowledge rag={{ status: 'RETRIEVAL_FAILED', sources: [] }} />)
    expect(screen.getByText(/retrieval failed\. The analysis ran without it/)).toBeInTheDocument()
  })

  it('states when the backend reported no reference knowledge', () => {
    render(<RetrievedKnowledge rag={undefined} />)

    expect(screen.getByText('The backend did not report reference knowledge for this analysis.')).toBeInTheDocument()
  })

  it('does not crash on an unrecognised status', () => {
    render(<RetrievedKnowledge rag={{ status: 'SOMETHING_NEW' as RagStatus['status'], sources: [] }} />)

    expect(screen.getByText('SOMETHING_NEW')).toBeInTheDocument()
  })
})

describe('AnalysisPanel with retrieved knowledge', () => {
  it('renders the section after the extracted rules', () => {
    render(<AnalysisPanel result={analysisFixture({ rag: retrieved })} stale={false} />)

    const heading = screen.getByRole('heading', { name: 'Retrieved knowledge' })
    const rulesHeading = screen.getByRole('heading', { name: 'Extracted rules' })
    expect(rulesHeading.compareDocumentPosition(heading) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  })
})
