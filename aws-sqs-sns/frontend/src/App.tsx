import RegistrationForm from './components/RegistrationForm'

export default function App() {
  return (
    <main className="flex min-h-screen items-center justify-center px-4 py-12">
      <div className="w-full max-w-md">
        <header className="mb-8 text-center">
          <h1 className="text-3xl font-bold tracking-tight text-slate-900">Create your account</h1>
          <p className="mt-2 text-sm text-slate-600">
            Registration is stored in PostgreSQL and a welcome notification goes out via SQS and SNS.
          </p>
        </header>
        <div className="rounded-2xl bg-white p-6 shadow-lg ring-1 ring-slate-200 sm:p-8">
          <RegistrationForm />
        </div>
      </div>
    </main>
  )
}
