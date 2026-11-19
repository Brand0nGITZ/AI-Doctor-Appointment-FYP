import { describe, expect, it } from 'vitest'
import { formatIc, icDateOfBirth, icGender, isCompleteIc } from './malaysianIc'

const today = new Date(2026, 10, 19)

describe('Malaysian IC', () => {
  it('formats the number while it is typed', () => {
    expect(formatIc('9003')).toBe('9003')
    expect(formatIc('90031201')).toBe('900312-01')
    expect(formatIc('900312015678999')).toBe('900312-01-5678')
    expect(isCompleteIc('900312-01-5678')).toBe(true)
  })

  it('reads the date of birth from the first six digits', () => {
    expect(icDateOfBirth('900312-01-5678', today)).toBe('1990-03-12')
    expect(icDateOfBirth('150612', today)).toBe('2015-06-12')
    expect(icDateOfBirth('991345', today)).toBeNull()
    expect(icDateOfBirth('010229', today)).toBeNull()
    expect(icDateOfBirth('261231', today)).toBeNull()
  })

  it('reads the gender from the last digit', () => {
    expect(icGender('900312-01-5677')).toBe('MALE')
    expect(icGender('900312-01-5678')).toBe('FEMALE')
    expect(icGender('900312-01')).toBeNull()
  })
})
