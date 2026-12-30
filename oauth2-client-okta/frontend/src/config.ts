const bffUrl = import.meta.env.VITE_BFF_URL

if (!bffUrl) {
  throw new Error('VITE_BFF_URL must be configured')
}

export const BFF_URL = bffUrl.replace(/\/$/, '')
