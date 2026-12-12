import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { downloadText } from './download'

describe('downloadText', () => {
  beforeEach(() => {
    vi.useFakeTimers()
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:test-url'), revokeObjectURL: vi.fn() }))
  })

  afterEach(() => {
    vi.useRealTimers()
    vi.unstubAllGlobals()
  })

  it('creates a Blob with the MIME type, clicks a download link and revokes the URL', () => {
    const clicks: string[] = []
    const clickSpy = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      clicks.push(`${this.download}|${this.href}`)
    })

    downloadText('a,b\r\n', 'data.csv', 'text/csv;charset=utf-8')

    expect(URL.createObjectURL).toHaveBeenCalledTimes(1)
    const blob = vi.mocked(URL.createObjectURL).mock.calls[0][0] as Blob
    expect(blob.type).toBe('text/csv;charset=utf-8')
    expect(blob.size).toBe(new TextEncoder().encode('a,b\r\n').length)
    expect(clicks).toEqual(['data.csv|blob:test-url'])
    expect(document.querySelectorAll('a[download]')).toHaveLength(0) // link removed after the click

    expect(URL.revokeObjectURL).not.toHaveBeenCalled()
    vi.runAllTimers()
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:test-url')
    clickSpy.mockRestore()
  })
})
