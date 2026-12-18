import type {
  AnalysisRequest,
  AnalysisResponse,
  ApiErrorBody,
  GenerateRequest,
  GenerateResponse,
  RagStatus,
} from './types'

/** Every failure the UI can show: a backend error body, an unreachable backend, or an unexpected reply. */
export class ApiError extends Error {
  readonly code: string
  readonly status: number
  readonly details: string[]

  constructor(code: string, message: string, status: number, details: string[] = []) {
    super(message)
    this.name = 'ApiError'
    this.code = code
    this.status = status
    this.details = details
  }
}

/** Relative path: the Vite dev server proxies /api to the backend on port 8085. No host or key here. */
export const API_BASE = '/api'

export async function postJson<T>(
  path: string,
  body: unknown,
  isValid: (value: unknown) => value is T,
  signal?: AbortSignal,
): Promise<T> {
  let response: Response
  try {
    response = await fetch(`${API_BASE}${path}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
      body: JSON.stringify(body),
      signal,
    })
  } catch (cause) {
    if (signal?.aborted) throw cause
    throw new ApiError(
      'NETWORK_ERROR',
      'The backend could not be reached. Check that it is running on port 8085.',
      0,
    )
  }

  const text = await response.text()
  let data: unknown = null
  try {
    data = text ? JSON.parse(text) : null
  } catch {
    data = null
  }

  if (!response.ok) {
    const body = data as Partial<ApiErrorBody> | null
    if (body && typeof body.error === 'string') {
      const details = Array.isArray(body.details)
        ? body.details.filter((d): d is string => typeof d === 'string')
        : []
      throw new ApiError(body.error, body.message ?? body.error, response.status, details)
    }
    throw new ApiError(
      `HTTP_${response.status}`,
      `The server returned an unexpected error (HTTP ${response.status}).`,
      response.status,
    )
  }

  if (!isValid(data)) {
    throw new ApiError(
      'INVALID_RESPONSE',
      'The server returned a response in an unexpected format.',
      response.status,
    )
  }
  return data
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

export function isAnalysisResponse(value: unknown): value is AnalysisResponse {
  return (
    isRecord(value) &&
    Array.isArray(value.rules) &&
    isRecord(value.scenarioSummary) &&
    Array.isArray(value.unsupportedRequirements) &&
    Array.isArray(value.clarificationQuestions) &&
    Array.isArray(value.warnings) &&
    isRecord(value.mcp) &&
    (value.rag === undefined || isRagStatus(value.rag))
  )
}

function isRagStatus(value: unknown): value is RagStatus {
  return (
    isRecord(value) &&
    typeof value.status === 'string' &&
    Array.isArray(value.sources) &&
    value.sources.every(
      (s) =>
        isRecord(s) &&
        typeof s.sourceId === 'string' &&
        typeof s.documentName === 'string' &&
        typeof s.chunkIndex === 'number' &&
        (s.similarityScore === null || typeof s.similarityScore === 'number'),
    )
  )
}

export function isGenerateResponse(value: unknown): value is GenerateResponse {
  return (
    isRecord(value) &&
    Array.isArray(value.records) &&
    isRecord(value.summary) &&
    isRecord(value.coverage) &&
    Array.isArray(value.mismatches)
  )
}

/** Sends requirement text to the LLM-backed analysis. The backend calls MCP tools and reports them. */
export function analyzeRequirements(request: AnalysisRequest, signal?: AbortSignal): Promise<AnalysisResponse> {
  return postJson('/analysis/requirements', request, isAnalysisResponse, signal)
}

/** Generates records from an approved plan. Never calls the LLM or MCP (the backend guarantees this). */
export function generateData(request: GenerateRequest, signal?: AbortSignal): Promise<GenerateResponse> {
  return postJson('/generate', request, isGenerateResponse, signal)
}
