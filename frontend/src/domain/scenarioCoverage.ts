import type { ScenarioCategory, ScenarioSummary } from '../api/types'
import { LIMITS } from './requirementForm'

export interface ScenarioSuggestion {
  /** Feasible scenarios (in the selected categories) the backend planned. */
  feasible: number
  /** Records needed to represent each of them at least once. Equal to `feasible`. */
  recommended: number
  /** True when the current record count already reaches `recommended`. */
  satisfied: boolean
  /** True when `recommended` fits the request limit, so the "Use N records" shortcut can be offered. */
  withinLimit: boolean
  /** True when every category is selected, so the figure is the backend's total. */
  allCategories: boolean
}

/**
 * Turns the backend's scenario summary into a record-count suggestion. Only scenarios in the selected
 * categories count, because generation only produces those. This is a floor for one record per scenario,
 * not a coverage claim: the generation response reports what was actually covered.
 */
export function suggestRecordCount(
  summary: ScenarioSummary,
  categories: readonly ScenarioCategory[],
  currentCount: number | null,
  allCategories: readonly ScenarioCategory[],
): ScenarioSuggestion | null {
  const everySelected = allCategories.every((c) => categories.includes(c))
  const feasible = everySelected
    ? summary.totalScenarios
    : categories.reduce((sum, category) => sum + (summary.byCategory[category] ?? 0), 0)
  if (feasible <= 0) return null
  return {
    feasible,
    recommended: feasible,
    satisfied: currentCount !== null && currentCount >= feasible,
    withinLimit: feasible >= LIMITS.recordCountMin && feasible <= LIMITS.recordCountMax,
    allCategories: everySelected,
  }
}
