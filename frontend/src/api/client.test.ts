import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError, analyzeRequirements, generateData, isAnalysisResponse } from './client'
import { analysisFixture, generationFixture } from '../test/fixtures'

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

describe('analysis response compatibility', () => {
  it('accepts a response with structured rag sources', () => {
    const body = analysisFixture({
      rag: {
        status: 'RETRIEVED',
        sources: [
          { sourceId: 'testdataiq-boundary-testing-v1', documentName: 'boundary-testing.md', chunkIndex: 2, similarityScore: 0.58 },
        ],
      },
    })
    expect(isAnalysisResponse(body)).toBe(true)
  })

  it('still accepts a response without the rag field from an older backend', () => {
    const { rag: _omitted, ...legacy } = analysisFixture()
    expect(isAnalysisResponse(legacy)).toBe(true)
  })

  it('rejects a malformed rag block', () => {
    expect(isAnalysisResponse({ ...analysisFixture(), rag: { status: 'RETRIEVED', sources: [{ sourceId: 'x' }] } })).toBe(false)
  })

  it('accepts a null similarity score when the store reported none', () => {
    const body = analysisFixture({
      rag: { status: 'RETRIEVED', sources: [{ sourceId: 's', documentName: 'd.md', chunkIndex: 0, similarityScore: null }] },
    })
    expect(isAnalysisResponse(body)).toBe(true)
  })
})

describe('api client', () => {
  const fetchMock = vi.fn()

  beforeEach(() => {
    fetchMock.mockReset()
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('posts the requirements to the analysis endpoint and returns the parsed body', async () => {
    fetchMock.mockResolvedValue(jsonResponse(analysisFixture()))

    const result = await analyzeRequirements({ requirements: 'Age must be 18 to 65.' })

    expect(result.datasetName).toBe('Customer Registration')
    const [url, init] = fetchMock.mock.calls[0]
    expect(url).toBe('/api/analysis/requirements')
    expect(init.method).toBe('POST')
    expect(JSON.parse(init.body as string)).toEqual({ requirements: 'Age must be 18 to 65.' })
  })

  it('posts generation requests to the generate endpoint', async () => {
    fetchMock.mockResolvedValue(jsonResponse(generationFixture()))

    await generateData({ datasetName: 'X', rules: [], recordCount: 1, categories: ['POSITIVE'], seed: 7 })

    expect(fetchMock.mock.calls[0][0]).toBe('/api/generate')
  })

  it('maps a backend error body to an ApiError with its code and details', async () => {
    fetchMock.mockResolvedValue(
      jsonResponse({ error: 'MCP_TOOLS_NOT_USED', message: 'The schema tool was not called.', details: ['Try again'] }, 502),
    )

    const error = await analyzeRequirements({ requirements: 'x' }).catch((e: unknown) => e)

    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({ code: 'MCP_TOOLS_NOT_USED', status: 502, details: ['Try again'] })
  })

  it('reports a network failure as NETWORK_ERROR', async () => {
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'))

    const error = await generateData({ datasetName: 'X', rules: [], recordCount: 1, categories: ['POSITIVE'], seed: 1 }).catch((e: unknown) => e)

    expect(error).toMatchObject({ code: 'NETWORK_ERROR' })
  })

  it('reports a non-JSON error response with its HTTP status', async () => {
    fetchMock.mockResolvedValue(new Response('<html>Bad Gateway</html>', { status: 502, headers: { 'Content-Type': 'text/html' } }))

    const error = await analyzeRequirements({ requirements: 'x' }).catch((e: unknown) => e)

    expect(error).toMatchObject({ code: 'HTTP_502', status: 502 })
  })

  it('rejects a success body that does not match the contract', async () => {
    fetchMock.mockResolvedValue(jsonResponse({ unexpected: true }))

    const error = await analyzeRequirements({ requirements: 'x' }).catch((e: unknown) => e)

    expect(error).toMatchObject({ code: 'INVALID_RESPONSE' })
  })
})
