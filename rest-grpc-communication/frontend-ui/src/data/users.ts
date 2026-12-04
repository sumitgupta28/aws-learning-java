import type { User } from '../types'

export const USERS: User[] = [
  {
    userId: 'u-1001',
    fullName: 'Ada Lovelace',
    email: 'ada.lovelace@example.com',
    tier: 'PREMIUM',
    shippingAddress: { line1: '12 Analytical Way', city: 'London', state: 'LDN', postalCode: 'EC1A 1BB', country: 'GB' },
    defaultPaymentMethod: 'tok_visa_4242',
  },
  {
    userId: 'u-1002',
    fullName: 'Grace Hopper',
    email: 'grace.hopper@example.com',
    tier: 'STANDARD',
    shippingAddress: { line1: '1 Compiler Ct', city: 'Arlington', state: 'VA', postalCode: '22201', country: 'US' },
    defaultPaymentMethod: 'tok_mastercard_5555',
  },
  {
    userId: 'u-1003',
    fullName: 'Alan Turing',
    email: 'alan.turing@example.com',
    tier: 'PREMIUM',
    shippingAddress: { line1: '7 Enigma Rd', city: 'Manchester', state: 'MAN', postalCode: 'M13 9PL', country: 'GB' },
    defaultPaymentMethod: 'tok_wallet_apple_1881',
  },
  {
    userId: 'u-1004',
    fullName: 'Katherine Johnson',
    email: 'katherine.johnson@example.com',
    tier: 'STANDARD',
    shippingAddress: { line1: '300 Orbit Ave', city: 'Hampton', state: 'VA', postalCode: '23666', country: 'US' },
    defaultPaymentMethod: 'tok_amex_0005',
  },
]
