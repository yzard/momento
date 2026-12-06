import 'fake-indexeddb/auto'
import { IdbUnitStore } from '../../../src/frontend/lib/mediaLoading/cache/idbUnitStore'
import { mediaCache } from '../../../src/frontend/lib/mediaLoading/cache/mediaCache'
import { unitIdentity } from '../../../src/frontend/lib/mediaLoading/cache/unitKey'
import { cleanup, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { ThemeProvider } from '../../../src/frontend/context/ThemeContext'
import Settings from '../../../src/frontend/pages/Settings'

const mocks = vi.hoisted(() => ({
  changePassword: vi.fn(),
  logout: vi.fn(),
  user: { username: 'alice', role: 'user', isReserved: false, mustChangePassword: false },
}))
const storedValues = new Map<string, string>()
const testLocalStorage = {
  clear: () => storedValues.clear(),
  getItem: (key: string) => storedValues.get(key) ?? null,
  removeItem: (key: string) => storedValues.delete(key),
  setItem: (key: string, value: string) => storedValues.set(key, value),
}

vi.mock('../../../src/frontend/hooks/useAuth', () => ({
  useAuth: () => ({ user: mocks.user, changePassword: mocks.changePassword, logout: mocks.logout }),
}))
beforeEach(() => {
  vi.stubGlobal('localStorage', testLocalStorage)
  localStorage.clear()
  document.documentElement.classList.remove('dark')
  mocks.changePassword.mockResolvedValue(undefined)
  mocks.user.role = 'user'
})
afterEach(() => {
  cleanup()
  document.documentElement.classList.remove('dark')
  vi.clearAllMocks()
  vi.unstubAllGlobals()
})

function renderSettings() {
  return render(
    <ThemeProvider>
      <Settings />
    </ThemeProvider>
  )
}

describe('Settings', () => {
  it('keeps the session and returns focus when the user cancels sign out', async () => {
    const user = userEvent.setup()
    renderSettings()

    const trigger = screen.getByRole('button', { name: 'Sign out' })
    await user.click(trigger)
    const dialog = screen.getByRole('alertdialog', { name: 'Sign out?' })
    const cancel = within(dialog).getByRole('button', { name: 'Cancel' })
    expect(document.activeElement).toBe(cancel)
    await user.click(cancel)
    expect(screen.queryByRole('alertdialog')).toBeNull()
    expect(document.activeElement).toBe(trigger)

    await user.keyboard('{Enter}{Escape}')
    expect(screen.queryByRole('alertdialog')).toBeNull()
    expect(document.activeElement).toBe(trigger)
    expect(mocks.logout).not.toHaveBeenCalled()
  })

  it('signs out exactly once when the user confirms', async () => {
    const user = userEvent.setup()
    renderSettings()

    await user.click(screen.getByRole('button', { name: 'Sign out' }))
    const dialog = screen.getByRole('alertdialog', { name: 'Sign out?' })
    expect(mocks.logout).not.toHaveBeenCalled()
    await user.click(within(dialog).getByRole('button', { name: 'Sign out' }))
    expect(mocks.logout).toHaveBeenCalledOnce()
    expect(screen.queryByRole('alertdialog')).toBeNull()
  })

  it('offers the server-bundled Android release', () => {
    renderSettings()

    const heading = screen.getByRole('heading', { name: 'Account Settings' })
    expect(heading.closest('[data-page-frame="true"]')?.className).toContain('w-full')
    const downloadLink = screen.getByRole('link', {
      name: 'Download Android app',
    })
    expect(downloadLink.getAttribute('href')).toBe('/momento-android.apk')
    expect(downloadLink.getAttribute('download')).toBe('momento-android.apk')
    expect(screen.getByText(/Install the release APK provided by this Momento server/)).toBeTruthy()
  })

  it('attributes the bundled local location data', () => {
    renderSettings()

    const attribution = screen.getByRole('link', { name: 'GeoNames' })
    const license = screen.getByRole('link', { name: 'CC BY 4.0' })
    expect(attribution.getAttribute('href')).toBe('https://www.geonames.org/')
    expect(license.getAttribute('href')).toBe('https://creativecommons.org/licenses/by/4.0/')
    expect(screen.getByText(/Location data adapted from/)).toBeTruthy()
  })

  it('ends the session through the authentication context after changing the password', async () => {
    const user = userEvent.setup()
    renderSettings()

    await user.type(screen.getByLabelText('Current Password'), 'old-password')
    await user.type(screen.getByLabelText('New Password'), 'new-password')
    await user.type(screen.getByLabelText('Confirm New Password'), 'new-password')
    await user.click(screen.getByRole('button', { name: 'Update Password' }))

    await waitFor(() => {
      expect(mocks.changePassword).toHaveBeenCalledWith('old-password', 'new-password')
    })
  })

  it('keeps administrator controls out of user settings for every role', () => {
    renderSettings()

    expect(screen.queryByRole('heading', { name: 'Admin' })).toBeNull()
    cleanup()
    mocks.user.role = 'admin'
    renderSettings()

    expect(screen.queryByRole('heading', { name: 'Admin' })).toBeNull()
    expect(screen.getByRole('heading', { name: 'Account Settings' })).toBeTruthy()
  })

  it('selects and persists the appearance preference', async () => {
    const user = userEvent.setup()
    renderSettings()

    expect(screen.getByRole('button', { name: 'System' }).getAttribute('aria-pressed')).toBe('true')
    await user.click(screen.getByRole('button', { name: 'Dark' }))

    expect(localStorage.getItem('momento-theme')).toBe('dark')
    expect(document.documentElement.classList.contains('dark')).toBe(true)
    expect(screen.getByRole('button', { name: 'Dark' }).getAttribute('aria-pressed')).toBe('true')
  })
})

it('shows live cache usage, changes from another tab, and an immediate clear', async () => {
  await mediaCache.clear()
  renderSettings()
  expect(screen.getByText('0 MiB / 512 MiB')).toBeTruthy()
  expect(screen.getByText('No cached items')).toBeTruthy()
  const other = new IdbUnitStore(() => 512 * 1048576)
  const writer = await other.begin(
    unitIdentity('session', { mediaId: 1, assetVersion: 'v' })!,
    'tiny'
  )
  await other.commit(writer!, new Blob([new Uint8Array(1048576)]))
  await other.deleteMapTilesExcept('session', 'v', undefined)
  await other.putMapTile('session', 'v', '10/0/0', [], Date.now())
  await screen.findByText('1 media · 1 map tiles')
  const face = unitIdentity('session', { faceId: 1, cropVersion: 'v' })!
  await other.commit((await other.begin(face, 'thumbnail'))!, new Blob(['crop']))
  await screen.findByText('1 media · 1 map tiles · 1 faces')
  expect(screen.getByText('1.0 MiB / 512 MiB')).toBeTruthy()
  await userEvent.click(screen.getByRole('button', { name: 'Clear media cache' }))
  await screen.findByText('No cached items')
  expect(screen.getByText('0 MiB / 512 MiB')).toBeTruthy()
})
