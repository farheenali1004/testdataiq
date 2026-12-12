import { describe, expect, it } from 'vitest'
import { CSV_COLUMNS, buildCsv, buildJson, buildJsonDocument, csvField, neutraliseFormula, safeFilename } from './export'
import { generationFixture } from '../test/fixtures'
import type { RecordRow } from '../api/types'

/** Minimal RFC 4180 parser used to check the CSV round-trips. */
function parseCsv(text: string): string[][] {
  const rows: string[][] = []
  let row: string[] = []
  let field = ''
  let quoted = false
  for (let i = 0; i < text.length; i++) {
    const ch = text[i]
    if (quoted) {
      if (ch === '"' && text[i + 1] === '"') { field += '"'; i++ }
      else if (ch === '"') quoted = false
      else field += ch
    } else if (ch === '"') quoted = true
    else if (ch === ',') { row.push(field); field = '' }
    else if (ch === '\r' && text[i + 1] === '\n') { row.push(field); rows.push(row); row = []; field = ''; i++ }
    else field += ch
  }
  if (field !== '' || row.length > 0) { row.push(field); rows.push(row) }
  return rows
}

function recordWith(overrides: Partial<RecordRow>): RecordRow {
  return { ...generationFixture().records[0], ...overrides }
}

describe('CSV export', () => {
  it('writes the twelve required columns in a stable order', () => {
    const [header] = parseCsv(buildCsv(generationFixture()))
    expect(header).toEqual([
      'customerId', 'customerName', 'age', 'email', 'mobileNumber', 'accountBalance',
      'scenarioId', 'testCategory', 'expectedResult', 'actualResult', 'violatedRuleIds', 'matchStatus',
    ])
    expect(header).toEqual([...CSV_COLUMNS])
  })

  it('contains exactly one line per generated record after the header', () => {
    const result = generationFixture()
    const rows = parseCsv(buildCsv(result))
    expect(rows).toHaveLength(result.records.length + 1)
    expect(rows.every((r) => r.length === CSV_COLUMNS.length)).toBe(true)
  })

  it('maps record values to the expected columns', () => {
    const [, first] = parseCsv(buildCsv(generationFixture()))
    expect(first).toEqual(['C-001', 'Asha Rao', '30', 'asha@example.com', '9000000001', '100.00', 'S1', 'POSITIVE', 'VALID', 'VALID', '', 'MATCH'])
    const [, , second] = parseCsv(buildCsv(generationFixture()))
    expect(second).toEqual(['C-002', 'Ben Cole', '17', 'ben@example.com', '9000000002', '0.00', 'S2', 'BOUNDARY', 'VALID', 'INVALID', 'R1', 'MISMATCH'])
  })

  it('joins several violated rules with semicolons and reports INVALID actual results', () => {
    const result = generationFixture({ records: [recordWith({ actualValid: false, violatedRuleIds: ['R1', 'R3'], scenarioMatch: 'MISMATCH' })] })
    const [, row] = parseCsv(buildCsv(result))
    expect(row[9]).toBe('INVALID')
    expect(row[10]).toBe('R1;R3')
    expect(row[11]).toBe('MISMATCH')
  })

  it('escapes commas, quotes and newlines (RFC 4180)', () => {
    expect(csvField('Doe, Jane')).toBe('"Doe, Jane"')
    expect(csvField('say "hi"')).toBe('"say ""hi"""')
    expect(csvField('line1\nline2')).toBe('"line1\nline2"')
    const result = generationFixture({ records: [recordWith({ customerName: 'Doe, "Jo"\nJr' })] })
    const rows = parseCsv(buildCsv(result))
    expect(rows).toHaveLength(2)
    expect(rows[1][1]).toBe('Doe, "Jo"\nJr')
    expect(rows[1]).toHaveLength(CSV_COLUMNS.length)
  })

  it('uses CRLF line endings', () => {
    const csv = buildCsv(generationFixture())
    expect(csv.endsWith('\r\n')).toBe(true)
    expect(csv.split('\r\n').length).toBe(generationFixture().records.length + 2)
  })

  it('neutralises spreadsheet formula injection in text fields', () => {
    expect(neutraliseFormula('=HYPERLINK("http://x")')).toBe('\'=HYPERLINK("http://x")')
    expect(neutraliseFormula('+1+1')).toBe("'+1+1")
    expect(neutraliseFormula('@SUM(A1)')).toBe("'@SUM(A1)")
    expect(neutraliseFormula('-cmd|x')).toBe("'-cmd|x")
    expect(neutraliseFormula('\t=evil')).toBe("'\t=evil")
    expect(neutraliseFormula(' =evil')).toBe("' =evil")
  })

  it('leaves plain negative and positive numbers unchanged', () => {
    expect(neutraliseFormula('-12.50')).toBe('-12.50')
    expect(neutraliseFormula('0.00')).toBe('0.00')
    expect(csvField(-3)).toBe('-3')
  })

  it('applies formula protection inside the CSV output', () => {
    const result = generationFixture({ records: [recordWith({ customerName: '=1+1', email: '@attacker' })] })
    const [, row] = parseCsv(buildCsv(result))
    expect(row[1]).toBe("'=1+1")
    expect(row[3]).toBe("'@attacker")
  })

  it('writes empty fields for null and missing values', () => {
    const result = generationFixture({
      records: [recordWith({ customerId: null, customerName: null, age: null, email: null, mobileNumber: null, accountBalance: null, violatedRuleIds: [] })],
    })
    const [, row] = parseCsv(buildCsv(result))
    expect(row).toEqual(['', '', '', '', '', '', 'S1', 'POSITIVE', 'VALID', 'VALID', '', 'MATCH'])
  })

  it('round-trips non-ASCII text', () => {
    const result = generationFixture({ records: [recordWith({ customerName: 'Zoë Müller 李' })] })
    expect(parseCsv(buildCsv(result))[1][1]).toBe('Zoë Müller 李')
  })
})

describe('JSON export', () => {
  it('is valid JSON with a trailing newline', () => {
    const text = buildJson(generationFixture())
    expect(() => JSON.parse(text)).not.toThrow()
    expect(text.endsWith('\n')).toBe(true)
  })

  it('includes dataset, seed, rules and categories from the generation response', () => {
    const doc = JSON.parse(buildJson(generationFixture())) as Record<string, unknown>
    expect(doc).toMatchObject({
      datasetName: 'Customer Registration',
      seed: 42,
      recordCount: 2,
      categories: ['POSITIVE', 'BOUNDARY'],
      rules: [{ ruleId: 'R1', field: 'age', operator: 'BETWEEN', value: '18,65' }],
    })
  })

  it('contains one record and one validation result per generated record', () => {
    const doc = buildJsonDocument(generationFixture())
    expect(doc.records).toHaveLength(2)
    expect(doc.validationResults).toHaveLength(2)
    expect(doc.records.map((r) => r.index)).toEqual(doc.validationResults.map((v) => v.index))
    expect(doc.validationResults[1]).toMatchObject({ matchStatus: 'MISMATCH', actualResult: 'INVALID', violatedRuleIds: ['R1'] })
  })

  it('includes coverage, mismatch and summary sections', () => {
    const doc = buildJsonDocument(generationFixture())
    expect(doc.summary.totalRecords).toBe(2)
    expect(doc.coverage).toMatchObject({ complete: false, coveredScenarios: 1 })
    expect(doc.mismatches).toHaveLength(1)
    expect(doc.provenance).toEqual({ usesLlm: false, usesMcp: false, generator: 'CustomerDataGenerator' })
  })

  it('is byte-identical when built again from the same result', () => {
    const result = generationFixture()
    expect(buildJson(result)).toBe(buildJson(result))
    expect(buildCsv(result)).toBe(buildCsv(result))
  })

  it('does not add timestamps or credentials', () => {
    const text = buildJson(generationFixture())
    expect(text).not.toMatch(/timestamp|exportedAt|generatedAt/i)
    expect(text).not.toMatch(/sk-|api[_-]?key|bearer|OPENROUTER/i)
  })

  it('keeps the CSV and JSON record values consistent', () => {
    const result = generationFixture()
    const [header, ...csvRows] = parseCsv(buildCsv(result))
    const doc = buildJsonDocument(result)
    doc.records.forEach((record, i) => {
      const row = Object.fromEntries(header.map((name, col) => [name, csvRows[i][col]]))
      expect(row.customerId).toBe(record.customerId)
      expect(row.scenarioId).toBe(record.scenarioId)
      expect(row.testCategory).toBe(record.testCategory)
    })
  })
})

describe('export filenames', () => {
  it('builds a safe slug with the seed and extension', () => {
    expect(safeFilename('Customer Registration', 2026, 'csv')).toBe('customer-registration-seed-2026.csv')
    expect(safeFilename('Customer Registration', 2026, 'json')).toBe('customer-registration-seed-2026.json')
  })

  it('removes path separators, quotes and control characters', () => {
    const name = safeFilename('../../etc/passwd "x"\r\n', 7, 'csv')
    expect(name).toBe('etc-passwd-x-seed-7.csv')
    expect(name).not.toMatch(/[/\\"\r\n]/)
  })

  it('falls back to "dataset" when nothing usable remains', () => {
    expect(safeFilename('😀🙂', 1, 'json')).toBe('dataset-seed-1.json')
    expect(safeFilename('', 1, 'json')).toBe('dataset-seed-1.json')
  })
})
