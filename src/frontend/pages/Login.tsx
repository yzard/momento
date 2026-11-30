import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { ArrowRight } from 'lucide-react'
import PasswordChangeForm from '../components/auth/PasswordChangeForm'
import BrandMark from '../components/common/BrandMark'
import Button from '../components/ui/Button'
import Dialog from '../components/ui/Dialog'
import { useAuth } from '../hooks/useAuth'
import { MOMENTO_VERSION } from '../lib/version'

export default function Login() {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const [isLoading, setIsLoading] = useState(false)
  const [showChangePassword, setShowChangePassword] = useState(false)
  const { login } = useAuth()
  const navigate = useNavigate()

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    setError('')
    setIsLoading(true)

    try {
      const user = await login(username, password)
      if (user.mustChangePassword) {
        setShowChangePassword(true)
        setPassword('')
        return
      }
      navigate('/')
    } catch {
      setError('Invalid username or password')
    } finally {
      setIsLoading(false)
    }
  }

  return (
    <div className="flex min-h-screen w-full overflow-hidden bg-background font-sans text-foreground selection:bg-primary/20 selection:text-foreground">
      <LoginBrand />
      <div className="flex flex-1 items-center justify-center bg-background p-8 lg:p-16">
        <div className="w-full max-w-[360px] space-y-8 animate-fade-in">
          <div className="space-y-3">
            <BrandMark className="h-16 w-16 rounded-md" alt="Momento" />
            <div>
              <h1 className="text-large-title text-foreground">Momento</h1>
              <p className="mt-1 text-callout text-muted-foreground">
                Welcome back to your memories.
              </p>
            </div>
          </div>
          {!showChangePassword && (
            <LoginForm
              username={username}
              password={password}
              error={error}
              isLoading={isLoading}
              onUsernameChange={setUsername}
              onPasswordChange={setPassword}
              onSubmit={handleSubmit}
            />
          )}
          <div className="pt-4 text-center">
            <p className="text-caption tabular-nums text-muted-foreground">v{MOMENTO_VERSION}</p>
          </div>
        </div>
      </div>

      {showChangePassword && (
        <Dialog
          title="Change Password"
          description="Security check. Please update your password to continue."
          closeDisabled
          onClose={() => undefined}
        >
          <PasswordChangeForm
            layout="modal"
            onComplete={() => {
              setShowChangePassword(false)
            }}
          />
        </Dialog>
      )}
    </div>
  )
}

function LoginBrand() {
  return (
    <div className="hairline-r relative hidden items-center justify-center bg-muted p-12 lg:flex lg:w-1/2">
      <div className="relative z-content max-w-lg">
        <BrandMark className="mb-8 h-24 w-24 rounded-lg" alt="Momento" />
        <p className="mb-6 text-large-title text-foreground">Momento.</p>
        <p className="max-w-md text-title2 font-normal text-muted-foreground">
          Your personal gallery.
          <br />
          <span className="text-foreground">Private. Secure. Yours.</span>
        </p>
      </div>
    </div>
  )
}

interface LoginFormProps {
  username: string
  password: string
  error: string
  isLoading: boolean
  onUsernameChange: (value: string) => void
  onPasswordChange: (value: string) => void
  onSubmit: (event: FormEvent) => void
}

function LoginForm(props: LoginFormProps) {
  const inputClassName =
    'h-11 w-full rounded-md bg-secondary px-3.5 text-body text-secondary-foreground outline-none transition-shadow placeholder:text-muted-foreground focus:ring-2 focus:ring-ring focus:ring-offset-2 focus:ring-offset-background'
  return (
    <form onSubmit={props.onSubmit} className="space-y-6">
      <h2 className="sr-only">Sign In</h2>
      {props.error && (
        <div
          role="alert"
          className="flex items-center gap-3 rounded-md border border-destructive/20 bg-destructive/10 px-4 py-3 text-callout font-medium text-destructive"
        >
          <span className="font-semibold">!</span>
          {props.error}
        </div>
      )}
      <div className="space-y-4">
        <div className="space-y-1.5">
          <label
            htmlFor="username"
            className="block text-footnote font-semibold text-muted-foreground"
          >
            Username
          </label>
          <input
            id="username"
            type="text"
            value={props.username}
            onChange={(event) => props.onUsernameChange(event.target.value)}
            className={inputClassName}
            placeholder="Enter your username"
            autoComplete="username"
            required
          />
        </div>
        <div className="space-y-1.5">
          <label
            htmlFor="password"
            className="block text-footnote font-semibold text-muted-foreground"
          >
            Password
          </label>
          <input
            id="password"
            type="password"
            value={props.password}
            onChange={(event) => props.onPasswordChange(event.target.value)}
            className={inputClassName}
            placeholder="••••••••"
            autoComplete="current-password"
            required
          />
        </div>
      </div>
      <Button type="submit" variant="filled" fullWidth loading={props.isLoading}>
        {props.isLoading ? (
          'Connecting...'
        ) : (
          <>
            Sign In <ArrowRight className="h-4 w-4" aria-hidden="true" />
          </>
        )}
      </Button>
    </form>
  )
}
