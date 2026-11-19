/** "900312015678" or "900312-01-5678" -> "900312-01-5678", formatted while it is typed. */
export function formatIc(value: string) {
  const digits = value.replace(/\D/g, '').slice(0, 12)
  return [digits.slice(0, 6), digits.slice(6, 8), digits.slice(8, 12)].filter(Boolean).join('-')
}

export function isCompleteIc(value: string) {
  return /^\d{6}-\d{2}-\d{4}$/.test(value)
}

/**
 * The date of birth (yyyy-mm-dd) from the first six digits, YYMMDD. A two-digit year later than this year's is in the
 * 1900s ("90" is 1990, "15" is 2015). Null when the digits are not a real date on or before today.
 */
export function icDateOfBirth(value: string, today = new Date()) {
  const digits = value.replace(/\D/g, '')
  if (digits.length < 6) return null
  const year = Number(digits.slice(0, 2)), month = Number(digits.slice(2, 4)), day = Number(digits.slice(4, 6))
  const fullYear = (year > today.getFullYear() % 100 ? 1900 : 2000) + year
  const date = new Date(fullYear, month - 1, day)
  if (date.getFullYear() !== fullYear || date.getMonth() !== month - 1 || date.getDate() !== day) return null
  if (date > today) return null
  return `${fullYear}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`
}

/** The last digit is odd for men and even for women. */
export function icGender(value: string): 'MALE' | 'FEMALE' | null {
  const digits = value.replace(/\D/g, '')
  if (digits.length !== 12) return null
  return Number(digits[11]) % 2 === 1 ? 'MALE' : 'FEMALE'
}
