import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import RegistrationForm from './RegistrationForm'
import { registerUser, RegistrationError } from '../api/registration'

vi.mock('../api/registration', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/registration')>()
  return { ...actual, registerUser: vi.fn() }
})

const mockedRegister = vi.mocked(registerUser)

async function fillValidForm() {
  const user = userEvent.setup()
  await user.type(screen.getByLabelText('Full Name'), 'Ada Lovelace')
  await user.type(screen.getByLabelText('Email'), 'ada@example.com')
  await user.type(screen.getByLabelText('Password'), 'analytical')
  await user.type(screen.getByLabelText('Confirm Password'), 'analytical')
  return user
}

describe('RegistrationForm', () => {
  beforeEach(() => {
    mockedRegister.mockReset()
  })

  it('shows inline errors and does not submit an invalid form', async () => {
    const user = userEvent.setup()
    render(<RegistrationForm />)

    await user.type(screen.getByLabelText('Email'), 'not-an-email')
    await user.type(screen.getByLabelText('Password'), 'short')
    await user.type(screen.getByLabelText('Confirm Password'), 'different')
    await user.click(screen.getByRole('button', { name: 'Create account' }))

    expect(screen.getByText('Full name is required.')).toBeInTheDocument()
    expect(screen.getByText('Enter a valid email address.')).toBeInTheDocument()
    expect(screen.getByText('Password must be at least 8 characters.')).toBeInTheDocument()
    expect(screen.getByText('Passwords do not match.')).toBeInTheDocument()
    expect(screen.getByLabelText('Email')).toHaveAttribute('aria-invalid', 'true')
    expect(mockedRegister).not.toHaveBeenCalled()
  })

  it('submits and shows the user id and status', async () => {
    mockedRegister.mockResolvedValue({
      userId: '0f8e2b8a-5a7c-4b0e-8f0e-2c7b9c1d2e3f',
      email: 'ada@example.com',
      status: 'PENDING_VERIFICATION',
    })
    render(<RegistrationForm />)
    const user = await fillValidForm()

    await user.click(screen.getByRole('button', { name: 'Create account' }))

    expect(mockedRegister).toHaveBeenCalledWith({
      fullName: 'Ada Lovelace',
      email: 'ada@example.com',
      password: 'analytical',
    })
    expect(await screen.findByRole('status')).toHaveTextContent('PENDING_VERIFICATION')
    expect(screen.getByTestId('user-id')).toHaveTextContent('0f8e2b8a-5a7c-4b0e-8f0e-2c7b9c1d2e3f')
    expect(screen.getByLabelText('Email')).toHaveValue('')
  })

  it('shows a loading state while submitting', async () => {
    let resolve!: (value: Awaited<ReturnType<typeof registerUser>>) => void
    mockedRegister.mockReturnValue(new Promise((r) => (resolve = r)))
    render(<RegistrationForm />)
    const user = await fillValidForm()

    await user.click(screen.getByRole('button', { name: 'Create account' }))

    expect(screen.getByRole('button', { name: 'Creating account…' })).toBeDisabled()
    resolve({ userId: 'id-1', email: 'ada@example.com', status: 'PENDING_VERIFICATION' })
    expect(await screen.findByRole('button', { name: 'Create account' })).toBeEnabled()
  })

  it('shows a conflict alert when the email is already registered', async () => {
    const conflict = new RegistrationError('An account with this email already exists. Try signing in instead.', 409)
    mockedRegister.mockImplementation(() => Promise.reject(conflict))
    render(<RegistrationForm />)
    const user = await fillValidForm()

    await user.click(screen.getByRole('button', { name: 'Create account' }))

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('Email already registered')
    expect(alert).toHaveTextContent('An account with this email already exists.')
  })
})
