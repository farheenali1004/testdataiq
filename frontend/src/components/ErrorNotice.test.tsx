import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { ApiError } from '../api/client'
import { ErrorNotice } from './ErrorNotice'

describe('ErrorNotice', () => {
  it('renders backend text as plain text, never as HTML', () => {
    const hostile = new ApiError('X', '<img src="x" onerror="alert(1)"><b>bold</b>', 500, ['<script>alert(2)</script>'])
    const { container } = render(<ErrorNotice error={hostile} />)

    expect(container.querySelector('img')).toBeNull()
    expect(container.querySelector('script')).toBeNull()
    expect(container.querySelector('b')).toBeNull()
    expect(screen.getByText('<img src="x" onerror="alert(1)"><b>bold</b>')).toBeInTheDocument()
  })

  it('offers retry when a handler is provided', async () => {
    const onRetry = vi.fn()
    const user = userEvent.setup()
    render(<ErrorNotice error={new ApiError('X', 'Failed.', 500)} onRetry={onRetry} retryLabel="Retry generation" />)

    await user.click(screen.getByRole('button', { name: 'Retry generation' }))
    expect(onRetry).toHaveBeenCalledTimes(1)
  })
})
