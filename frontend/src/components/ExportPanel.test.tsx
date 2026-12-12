import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { generationFixture } from '../test/fixtures'
import { downloadText } from '../domain/download'
import { ExportPanel } from './ExportPanel'

vi.mock('../domain/download', () => ({ downloadText: vi.fn() }))
const downloadMock = vi.mocked(downloadText)

describe('ExportPanel', () => {
  beforeEach(() => downloadMock.mockReset())

  it('disables both download buttons when there is no result', () => {
    render(<ExportPanel result={null} />)
    expect(screen.getByRole('button', { name: 'Download CSV' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Download JSON' })).toBeDisabled()
  })

  it('downloads CSV with a BOM, the CSV MIME type and a safe filename', async () => {
    const user = userEvent.setup()
    render(<ExportPanel result={generationFixture()} />)

    await user.click(screen.getByRole('button', { name: 'Download CSV' }))

    expect(downloadMock).toHaveBeenCalledTimes(1)
    const [content, filename, mime] = downloadMock.mock.calls[0]
    expect(content.startsWith('﻿customerId,customerName,age')).toBe(true)
    expect(filename).toBe('customer-registration-seed-42.csv')
    expect(mime).toBe('text/csv;charset=utf-8')
    expect(await screen.findByRole('status')).toHaveTextContent('Downloaded CSV with 2 records.')
  })

  it('downloads JSON with the JSON MIME type', async () => {
    const user = userEvent.setup()
    render(<ExportPanel result={generationFixture()} />)

    await user.click(screen.getByRole('button', { name: 'Download JSON' }))

    const [content, filename, mime] = downloadMock.mock.calls[0]
    expect(JSON.parse(content).seed).toBe(42)
    expect(filename).toBe('customer-registration-seed-42.json')
    expect(mime).toBe('application/json;charset=utf-8')
  })

  it('reports a failed download without throwing', async () => {
    downloadMock.mockImplementationOnce(() => {
      throw new Error('blocked')
    })
    const user = userEvent.setup()
    render(<ExportPanel result={generationFixture()} />)

    await user.click(screen.getByRole('button', { name: 'Download CSV' }))
    expect(await screen.findByRole('status')).toHaveTextContent('The CSV download failed.')
  })
})
