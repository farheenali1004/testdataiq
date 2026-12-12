// Export builders. They are pure functions of a GenerateResponse: no network, no regeneration.
// The generation response is the single source of truth; nothing here invents values.

import type { GenerateResponse, RecordRow } from '../api/types'

/** CSV columns in their fixed output order. */
export const CSV_COLUMNS = [
  'customerId',
  'customerName',
  'age',
  'email',
  'mobileNumber',
  'accountBalance',
  'scenarioId',
  'testCategory',
  'expectedResult',
  'actualResult',
  'violatedRuleIds',
  'matchStatus',
] as const

export type CsvColumn = (typeof CSV_COLUMNS)[number]

export const MIME_CSV = 'text/csv;charset=utf-8'
export const MIME_JSON = 'application/json;charset=utf-8'

/** Byte order mark so spreadsheet applications detect UTF-8. */
export const CSV_BOM = '﻿'

const PLAIN_NUMBER = /^-?\d+(\.\d+)?$/
// Characters that start a spreadsheet formula (or a tab/CR that can hide one). A leading '-' or '+'
// is only dangerous when the rest is not a plain number, so plain numbers such as "-12.50" are left alone.
const FORMULA_START = /^[\s]*[=+\-@\t\r]/

/**
 * Neutralises spreadsheet formula injection. A text value that would start a formula is prefixed with
 * an apostrophe so spreadsheet applications show it as text.
 */
export function neutraliseFormula(text: string): string {
  if (PLAIN_NUMBER.test(text)) return text
  return FORMULA_START.test(text) ? `'${text}` : text
}

/** Converts one value to a CSV field: formula-safe, quoted only when needed (RFC 4180). */
export function csvField(value: string | number | null | undefined): string {
  if (value === null || value === undefined) return ''
  const text = neutraliseFormula(String(value))
  return /[",\r\n]/.test(text) ? `"${text.replace(/"/g, '""')}"` : text
}

/** Actual result as shown in the UI: VALID or INVALID. */
function actualResult(record: RecordRow): string {
  return record.actualValid ? 'VALID' : 'INVALID'
}

/** The CSV row values for one record, keyed by column name. */
export function csvRecord(record: RecordRow): Record<CsvColumn, string | number | null> {
  return {
    customerId: record.customerId,
    customerName: record.customerName,
    age: record.age,
    email: record.email,
    mobileNumber: record.mobileNumber,
    accountBalance: record.accountBalance,
    scenarioId: record.scenarioId,
    testCategory: record.category,
    expectedResult: record.expectedResult,
    actualResult: actualResult(record),
    violatedRuleIds: record.violatedRuleIds.join(';'),
    matchStatus: record.scenarioMatch,
  }
}

/** Builds the CSV text for every generated record (header plus one line per record, CRLF line endings). */
export function buildCsv(result: GenerateResponse): string {
  const lines = [CSV_COLUMNS.join(',')]
  for (const record of result.records) {
    const row = csvRecord(record)
    lines.push(CSV_COLUMNS.map((column) => csvField(row[column])).join(','))
  }
  return lines.join('\r\n') + '\r\n'
}

/** The JSON document. Field names follow the generation response; no timestamps, keys, or prompts are added. */
export function buildJsonDocument(result: GenerateResponse) {
  return {
    datasetName: result.datasetName,
    seed: result.seed,
    recordCount: result.recordCount,
    categories: result.categories,
    rules: result.rules,
    records: result.records.map((r) => ({
      index: r.index,
      customerId: r.customerId,
      customerName: r.customerName,
      age: r.age,
      email: r.email,
      mobileNumber: r.mobileNumber,
      accountBalance: r.accountBalance,
      scenarioId: r.scenarioId,
      testCategory: r.category,
    })),
    validationResults: result.records.map((r) => ({
      index: r.index,
      scenarioId: r.scenarioId,
      expectedResult: r.expectedResult,
      actualResult: actualResult(r),
      actualValid: r.actualValid,
      matchStatus: r.scenarioMatch,
      violatedRuleIds: r.violatedRuleIds,
      violationMessages: r.violationMessages,
      mismatchReason: r.mismatchReason,
    })),
    summary: result.summary,
    coverage: result.coverage,
    mismatches: result.mismatches,
    provenance: result.provenance,
  }
}

/** The JSON text, pretty-printed with a trailing newline. */
export function buildJson(result: GenerateResponse): string {
  return JSON.stringify(buildJsonDocument(result), null, 2) + '\n'
}

/**
 * A filename built only from a-z, 0-9 and hyphens, plus the seed and extension.
 * Example: "Customer Registration" with seed 2026 and csv gives "customer-registration-seed-2026.csv".
 */
export function safeFilename(datasetName: string, seed: number, extension: 'csv' | 'json'): string {
  const slug =
    datasetName
      .normalize('NFKD')
      .replace(/[^\p{ASCII}]/gu, '')
      .toLowerCase()
      .replace(/[^a-z0-9]+/g, '-')
      .replace(/^-+|-+$/g, '')
      .slice(0, 60)
      .replace(/-+$/, '') || 'dataset'
  return `${slug}-seed-${seed}.${extension}`
}
