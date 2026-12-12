import type { FieldValues, Path, UseFormSetError } from 'react-hook-form'
import { isProblem, toUserMessage } from './problem'

/**
 * Puts server validation errors on their fields. Returns the message to show above the form
 * when the failure is not about a known field.
 */
export function applyProblem<T extends FieldValues>(
  error: unknown,
  setError: UseFormSetError<T>,
  fields: readonly Path<T>[],
): string | null {
  if (!isProblem(error) || !error.errors?.length) return toUserMessage(error)
  let unmatched = false
  for (const violation of error.errors) {
    const field = fields.find((f) => f === violation.field)
    if (field) setError(field, { type: 'server', message: violation.message })
    else unmatched = true
  }
  return unmatched ? toUserMessage(error) : null
}
