import { useMediaCacheUsage } from '../hooks/useMediaCacheUsage'
import { usageFormat } from '../lib/mediaLoading/cache/usageFormat'
import {
  setSelectedLimit,
  limits,
  selectedLimit,
  type CacheLimit,
} from '../lib/mediaLoading/cache/limit'
import { mediaCache } from '../lib/mediaLoading/cache/mediaCache'
import { scheduler } from '../lib/mediaLoading/loadScheduler'
import { AlertTriangle, LogOut, Monitor, Moon, Sun } from 'lucide-react'
import { useRef, useState } from 'react'
import { createPortal } from 'react-dom'

import PasswordChangeForm from '../components/auth/PasswordChangeForm'
import ConfirmationDialog from '../components/common/ConfirmationDialog'
import AndroidAppDownloadLink from '../components/layout/AndroidAppDownloadLink'
import { PageFrame, PageHeader } from '../components/layout/PageLayout'
import Button from '../components/ui/Button'
import { useAuth } from '../hooks/useAuth'
import { useTheme } from '../hooks/useTheme'
import type { ThemePreference } from '../lib/theme'
import { cn } from '../lib/utils'

const THEME_OPTIONS: Array<{ value: ThemePreference; label: string; icon: typeof Sun }> = [
  { value: 'light', label: 'Light', icon: Sun },
  { value: 'dark', label: 'Dark', icon: Moon },
  { value: 'system', label: 'System', icon: Monitor },
]

function AppearanceSettings() {
  const { preference, setPreference } = useTheme()
  return (
    <section aria-labelledby="appearance-title">
      <h2
        id="appearance-title"
        className="mb-2 px-4 text-footnote font-semibold text-muted-foreground"
      >
        Appearance
      </h2>
      <div className="hairline overflow-hidden rounded-md bg-card">
        <div className="flex min-h-11 flex-wrap items-center justify-between gap-3 px-4 py-3">
          <div className="min-w-0">
            <p className="text-body text-foreground">Theme</p>
            <p className="text-footnote text-muted-foreground">
              Choose a light, dark, or system-matched theme.
            </p>
          </div>
          <div className="flex items-center gap-1 rounded-full bg-secondary p-1">
            {THEME_OPTIONS.map((option) => {
              const Icon = option.icon
              const selected = preference === option.value
              return (
                <button
                  key={option.value}
                  type="button"
                  aria-pressed={selected}
                  onClick={() => setPreference(option.value)}
                  className={cn(
                    'press inline-flex h-9 cursor-pointer items-center gap-1.5 rounded-full px-3 text-footnote font-semibold transition-colors',
                    selected
                      ? 'bg-primary text-primary-foreground'
                      : 'text-muted-foreground hover:text-foreground'
                  )}
                >
                  <Icon className="h-3.5 w-3.5" aria-hidden="true" />
                  {option.label}
                </button>
              )
            })}
          </div>
        </div>
      </div>
    </section>
  )
}

function MediaCacheSettings() {
  const limit = selectedLimit()
  const usage = usageFormat(useMediaCacheUsage(), limits[limit] * 1048576)
  async function resize(value: CacheLimit) {
    setSelectedLimit(value)
    await mediaCache.resize()
  }
  async function clear() {
    scheduler.clearMemory()
    await mediaCache.clear()
  }
  return (
    <section aria-labelledby="media-cache-title">
      <h2
        id="media-cache-title"
        className="mb-2 px-4 text-footnote font-semibold text-muted-foreground"
      >
        Media cache
      </h2>
      <div className="hairline space-y-3 rounded-md bg-card px-4 py-3">
        <label className="flex items-center justify-between">
          Storage limit
          <select value={limit} onChange={(event) => void resize(event.target.value as CacheLimit)}>
            {Object.entries(limits).map(([key, mib]) => (
              <option key={key} value={key}>
                {mib >= 1024 ? mib / 1024 + ' GiB' : mib + ' MiB'}
              </option>
            ))}
          </select>
        </label>
        <p className="text-footnote text-muted-foreground">{usage.primary}</p>
        <p className="text-footnote text-muted-foreground">{usage.secondary}</p>
        <button type="button" className="text-callout font-semibold" onClick={() => void clear()}>
          Clear media cache
        </button>
      </div>
    </section>
  )
}

function SecuritySettings() {
  const { user, logout } = useAuth()
  const [showConfirmation, setShowConfirmation] = useState(false)
  const signOutButton = useRef<HTMLButtonElement>(null)
  return (
    <section aria-labelledby="security-title">
      <h2
        id="security-title"
        className="mb-2 px-4 text-footnote font-semibold text-muted-foreground"
      >
        Security
      </h2>
      <div className="hairline overflow-hidden rounded-md bg-card">
        <div className="px-4 py-4 sm:px-6 sm:py-5">
          <p className="mb-4 text-callout text-muted-foreground">
            Update your password and security settings.
          </p>
          {user?.mustChangePassword && (
            <div className="mb-6 flex items-start gap-3 rounded-md border border-amber-500/20 bg-amber-500/10 p-4">
              <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-amber-600" />
              <div>
                <h3 className="text-footnote font-semibold text-amber-700">Action Required</h3>
                <p className="mt-1 text-callout text-amber-600/90">
                  Your account requires a password update. Please set a new password to continue
                  using all features.
                </p>
              </div>
            </div>
          )}
          <PasswordChangeForm layout="settings" onComplete={() => undefined} />
        </div>
        <div className="hairline-t px-4 py-3 sm:px-6">
          <Button
            ref={signOutButton}
            variant="tinted"
            icon={<LogOut className="h-4 w-4" />}
            aria-haspopup="dialog"
            onClick={() => setShowConfirmation(true)}
          >
            Sign out
          </Button>
        </div>
      </div>
      {showConfirmation &&
        createPortal(
          <ConfirmationDialog
            title="Sign out?"
            description="Are you sure you want to sign out?"
            confirmLabel="Sign out"
            isProcessing={false}
            destructive={false}
            onCancel={() => {
              setShowConfirmation(false)
              signOutButton.current?.focus()
            }}
            onConfirm={() => {
              setShowConfirmation(false)
              void logout()
            }}
          />,
          document.body
        )}
    </section>
  )
}

function LocationAttribution() {
  return (
    <p className="mt-8 text-center text-caption text-muted-foreground">
      Location data adapted from{' '}
      <a
        href="https://www.geonames.org/"
        target="_blank"
        rel="noreferrer"
        className="font-semibold text-foreground hover:underline"
      >
        GeoNames
      </a>{' '}
      under{' '}
      <a
        href="https://creativecommons.org/licenses/by/4.0/"
        target="_blank"
        rel="noreferrer"
        className="font-semibold text-foreground hover:underline"
      >
        CC BY 4.0
      </a>
      .
    </p>
  )
}

export default function Settings() {
  return (
    <div className="flex-1 overflow-y-auto scrollbar-thin scrollbar-thumb-muted-foreground/20 scrollbar-track-transparent">
      <PageFrame className="animate-fade-in">
        <PageHeader
          title="Account Settings"
          description="Manage your security and preferences."
          actions={null}
        />
        <div className="grid items-start gap-8 xl:grid-cols-2">
          <div className="space-y-6">
            <AppearanceSettings />
            <MediaCacheSettings />
            <section aria-labelledby="android-app-title">
              <h2
                id="android-app-title"
                className="mb-2 px-4 text-footnote font-semibold text-muted-foreground"
              >
                Android app
              </h2>
              <div className="hairline overflow-hidden rounded-md bg-card">
                <div className="flex min-h-11 flex-col gap-4 px-4 py-4 sm:flex-row sm:items-center sm:justify-between">
                  <p className="max-w-xl text-callout text-muted-foreground">
                    Install the release APK provided by this Momento server. Android may ask you to
                    allow installs from your browser.
                  </p>
                  <div className="shrink-0">
                    <AndroidAppDownloadLink compact={false} />
                  </div>
                </div>
              </div>
            </section>
          </div>
          <SecuritySettings />
        </div>
        <LocationAttribution />
      </PageFrame>
    </div>
  )
}
