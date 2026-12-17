import { beforeEach, describe, expect, it } from 'vitest'
import {
  COUNTRY_PREFERENCE_KEY,
  DEFAULT_COUNTRY_CODE,
  countryLabel,
  getCountryPreference,
  setCountryPreference,
} from './countries'

beforeEach(() => localStorage.clear())

describe('country preferences', () => {
  it('persists only a valid ISO country preference', () => {
    setCountryPreference('CA')

    expect(localStorage.getItem(COUNTRY_PREFERENCE_KEY)).toBe('CA')
    expect(getCountryPreference()).toBe('CA')
    setCountryPreference('not-a-country')
    expect(localStorage.getItem(COUNTRY_PREFERENCE_KEY)).toBe('CA')
  })

  it('falls back to a supported browser region or the default', () => {
    localStorage.setItem(COUNTRY_PREFERENCE_KEY, 'invalid')
    const preference = getCountryPreference()
    expect(preference).toBeTypeOf('string')
    expect(preference).toBe(DEFAULT_COUNTRY_CODE)
    expect(localStorage.getItem(COUNTRY_PREFERENCE_KEY)).toBe(DEFAULT_COUNTRY_CODE)
  })

  it('provides readable profile labels without hiding unknown values', () => {
    expect(countryLabel('CA')).toBe('Canada (CA)')
    expect(countryLabel('custom-region')).toBe('custom-region')
  })
})
