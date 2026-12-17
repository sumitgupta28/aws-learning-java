export const ISO_COUNTRY_CODES = `AF AX AL DZ AS AD AO AI AQ AG AR AM AW AU AT AZ BS BH BD BB BY BE BZ BJ BM BT BO BQ BA BW BV BR IO BN BG BF BI CV KH CM CA KY CF TD CL CN CX CC CO KM CG CD CK CR CI HR CU CW CY CZ DK DJ DM DO EC EG SV GQ ER EE SZ ET FK FO FJ FI FR GF PF TF GA GM GE DE GH GI GR GL GD GP GU GT GG GN GW GY HT HM VA HN HK HU IS IN ID IR IQ IE IM IL IT JM JP JE JO KZ KE KI KP KR KW KG LA LV LB LS LR LY LI LT LU MO MG MW MY MV ML MT MH MQ MR MU YT MX FM MD MC MN ME MS MA MZ MM NA NR NP NL NC NZ NI NE NG NU NF MK MP NO OM PK PW PS PA PG PY PE PH PN PL PT PR QA RE RO RU RW BL SH KN LC MF PM VC WS SM ST SA SN RS SC SL SG SX SK SI SB SO ZA GS SS ES LK SD SR SJ SE CH SY TW TJ TZ TH TL TG TK TO TT TN TR TM TC TV UG UA AE GB US UM UY UZ VU VE VN VG VI WF EH YE ZM ZW`.split(' ')

const countryCodes = new Set<string>(ISO_COUNTRY_CODES)
const displayNames = new Intl.DisplayNames(['en'], { type: 'region' })

export const DEFAULT_COUNTRY_CODE = 'US'
export const COUNTRY_PREFERENCE_KEY = 'login.countryCode'

export function isCountryCode(value: string): boolean {
  return countryCodes.has(value)
}

export function countryName(code: string): string {
  if (!isCountryCode(code)) return code
  return displayNames.of(code) ?? code
}

export function countryLabel(code: string): string {
  return isCountryCode(code) ? `${countryName(code)} (${code})` : code
}

function browserCountryCode(): string | undefined {
  if (typeof navigator === 'undefined') return undefined

  for (const locale of navigator.languages ?? [navigator.language]) {
    try {
      const region = new Intl.Locale(locale).region
      if (region && isCountryCode(region)) return region
    } catch {
      // Ignore malformed browser locale values and try the next preference.
    }
  }
  return undefined
}

export function getCountryPreference(): string {
  if (typeof localStorage !== 'undefined') {
    try {
      const saved = localStorage.getItem(COUNTRY_PREFERENCE_KEY)
      if (saved && isCountryCode(saved)) return saved
    } catch {
      // Storage can be unavailable in privacy-restricted browser contexts.
    }
  }
  const regionCode = browserCountryCode() ?? DEFAULT_COUNTRY_CODE
  setCountryPreference(regionCode)
  return regionCode
}

export function setCountryPreference(regionCode: string): void {
  if (!isCountryCode(regionCode) || typeof localStorage === 'undefined') return
  try {
    localStorage.setItem(COUNTRY_PREFERENCE_KEY, regionCode)
  } catch {
    // The form still works when persistent browser storage is unavailable.
  }
}
