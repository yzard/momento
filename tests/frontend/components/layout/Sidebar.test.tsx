import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useLocation } from '../../../../src/frontend/node_modules/react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  user: { username: 'alice', role: 'user' as 'admin' | 'user' },
}))

vi.mock('../../../../src/frontend/hooks/useAuth', () => ({
  useAuth: () => ({
    user: mocks.user,
  }),
}))

import Sidebar from '../../../../src/frontend/components/layout/Sidebar'

function LocationProbe() {
  return <output data-testid="location">{useLocation().pathname}</output>
}

describe('Sidebar', () => {
  afterEach(() => {
    cleanup()
    vi.clearAllMocks()
  })

  beforeEach(() => {
    mocks.user.role = 'user'
  })

  it.each([false, true])(
    'uses the content background without a divider when desktop isCollapsed=%s',
    (isCollapsed) => {
      render(
        <MemoryRouter>
          <Sidebar
            isCollapsed={isCollapsed}
            isMobileOpen={false}
            toggleCollapse={vi.fn()}
            onNavigate={vi.fn()}
          />
        </MemoryRouter>
      )

      const sidebar = screen.getByRole('complementary')
      expect(sidebar.classList.contains('bg-background')).toBe(true)
      expect(sidebar.classList.contains('bg-sidebar')).toBe(false)
      expect(sidebar.classList.contains('hairline-r')).toBe(false)
    }
  )

  it('places Places between Map and Faces', () => {
    render(
      <MemoryRouter>
        <Sidebar isCollapsed={false} isMobileOpen toggleCollapse={vi.fn()} onNavigate={vi.fn()} />
      </MemoryRouter>
    )

    const labels = Array.from(screen.getByRole('navigation').querySelectorAll('a')).map(
      (link) => link.textContent
    )
    expect(labels.indexOf('Places')).toBe(labels.indexOf('Map') + 1)
    expect(labels.indexOf('Faces')).toBe(labels.indexOf('Places') + 1)
    expect(labels.indexOf('Utility')).toBe(labels.indexOf('Faces') + 1)
    const version = screen.getByText('v1.0.0')
    expect(screen.queryByText('Momento v1.0.0')).toBeNull()
    const androidDownload = screen.getByRole('link', {
      name: 'Download Android app',
    })
    expect(androidDownload.getAttribute('href')).toBe('/momento-android.apk')
    expect(androidDownload.getAttribute('download')).toBe('momento-android.apk')
    const account = screen.getByRole('link', { name: 'Open account settings' })
    expect(account.getAttribute('href')).toBe('/settings')
    expect(
      androidDownload.compareDocumentPosition(account) & Node.DOCUMENT_POSITION_FOLLOWING
    ).toBeTruthy()
    expect(account.compareDocumentPosition(version) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    const collapse = screen.getByRole('button', { name: 'Collapse Sidebar' })
    expect(version.nextElementSibling).toBe(collapse)
    expect(screen.getByText('alice')).toBeTruthy()
    expect(screen.queryByRole('link', { name: 'Admin' })).toBeNull()
  })

  it.each([
    { mode: 'expanded desktop', isCollapsed: false, isMobileOpen: false },
    { mode: 'collapsed desktop', isCollapsed: true, isMobileOpen: false },
    { mode: 'mobile sheet', isCollapsed: false, isMobileOpen: true },
  ])('links to Settings without a sign-out control in the $mode sidebar', (props) => {
    const { isCollapsed, isMobileOpen } = props
    render(
      <MemoryRouter>
        <Sidebar
          isCollapsed={isCollapsed}
          isMobileOpen={isMobileOpen}
          toggleCollapse={vi.fn()}
          onNavigate={vi.fn()}
        />
      </MemoryRouter>
    )

    expect(screen.getByRole('link', { name: 'Open account settings' }).getAttribute('href')).toBe(
      '/settings'
    )
    const signOut = { name: /log out|logout|sign out/i }
    expect(screen.queryByRole('button', signOut)).toBeNull()
    expect(screen.queryByRole('link', signOut)).toBeNull()
  })

  it('shows only accessible navigation icons and no labels while collapsed', async () => {
    const user = userEvent.setup()
    const toggleCollapse = vi.fn()
    render(
      <MemoryRouter>
        <Sidebar isCollapsed isMobileOpen toggleCollapse={toggleCollapse} onNavigate={vi.fn()} />
      </MemoryRouter>
    )

    expect(screen.queryByText('v1.0.0')).toBeNull()
    await user.click(screen.getByRole('button', { name: 'Expand Sidebar' }))
    expect(toggleCollapse).toHaveBeenCalledOnce()
    expect(screen.getByRole('link', { name: 'Download Android app' })).toBeTruthy()
    for (const label of ['Albums', 'Map', 'Places', 'Faces', 'Trash']) {
      const link = screen.getByRole('link', { name: label })
      expect(link.querySelector('[data-nav-arrow="right"]')).toBeTruthy()
      expect(screen.queryByRole('button', { name: 'Expand ' + label })).toBeNull()
    }
    for (const label of ['Timeline', 'Albums', 'Map', 'Places', 'Faces', 'Utility', 'Trash']) {
      expect(screen.getByRole('link', { name: label })).toBeTruthy()
      expect(screen.queryByText(label)).toBeNull()
    }
  })

  it('keeps leaf arrows pointing right and gives only group arrows a toggle action', async () => {
    mocks.user.role = 'admin'
    const user = userEvent.setup()
    render(
      <MemoryRouter initialEntries={['/albums']}>
        <Sidebar isCollapsed={false} isMobileOpen toggleCollapse={vi.fn()} onNavigate={vi.fn()} />
        <LocationProbe />
      </MemoryRouter>
    )
    const link = (name: string) => screen.getByRole('link', { name })
    const control = (name: string) => screen.getByRole('button', { name })
    for (const name of ['Albums', 'Map', 'Places', 'Faces', 'Trash']) {
      const arrow = link(name).querySelector('[data-nav-arrow]')!
      expect(arrow.getAttribute('data-nav-arrow')).toBe('right')
      await user.click(arrow)
      expect(screen.getByTestId('location').textContent).toBe('/' + name.toLowerCase())
      expect(link(name).querySelector('[data-nav-arrow="right"]')).toBeTruthy()
      expect(link(name).querySelector('[data-nav-arrow="down"]')).toBeNull()
      for (const action of ['Expand', 'Collapse']) {
        expect(screen.queryByRole('button', { name: action + ' ' + name })).toBeNull()
      }
    }
    for (const name of ['Timeline', 'Utility', 'Admin']) {
      expect(control('Expand ' + name).querySelector('[data-nav-arrow="right"]')).toBeTruthy()
    }
    await user.click(control('Expand Timeline'))
    expect(control('Collapse Timeline').querySelector('[data-nav-arrow="down"]')).toBeTruthy()
    expect(link('Photos').querySelector('[data-nav-arrow]')).toBeNull()
    expect(screen.getByTestId('location').textContent).toBe('/trash')
    await user.click(control('Collapse Timeline'))
    expect(screen.queryByRole('link', { name: 'Photos' })).toBeNull()
    await user.click(link('Timeline'))
    expect(screen.getByTestId('location').textContent).toBe('/timeline')
    expect(control('Expand Timeline').getAttribute('aria-expanded')).toBe('false')
  })

  it('shows the expandable Admin menu below Trash only for administrators', async () => {
    mocks.user.role = 'admin'
    render(
      <MemoryRouter initialEntries={['/settings']}>
        <Sidebar isCollapsed={false} isMobileOpen toggleCollapse={vi.fn()} onNavigate={vi.fn()} />
      </MemoryRouter>
    )

    const trashLink = screen.getByRole('link', { name: 'Trash' })
    const adminLink = screen.getByRole('link', { name: 'Admin' })
    const navigation = screen.getByRole('navigation')
    const adminAnchor = navigation.querySelector('[data-navigation-anchor="bottom"]')
    expect(
      trashLink.compareDocumentPosition(adminLink) & Node.DOCUMENT_POSITION_FOLLOWING
    ).toBeTruthy()
    expect(navigation.className).toContain('flex-col')
    expect(adminAnchor?.className).toContain('mt-auto')
    expect(adminAnchor).toBe(navigation.lastElementChild)
    expect(navigation.nextElementSibling?.className).toContain('border-t')
    expect(
      adminLink.compareDocumentPosition(
        screen.getByRole('link', { name: 'Open account settings' })
      ) & Node.DOCUMENT_POSITION_FOLLOWING
    ).toBeTruthy()
    await userEvent.click(screen.getByRole('button', { name: 'Expand Admin' }))
    expect(screen.getByRole('link', { name: 'Import' }).getAttribute('href')).toBe('/admin/import')
    expect(screen.getByRole('link', { name: 'Metadata' }).getAttribute('href')).toBe(
      '/admin/metadata'
    )
    expect(screen.getByRole('link', { name: 'AI' }).getAttribute('href')).toBe('/admin/ai')
    expect(screen.getByRole('link', { name: 'User Management' }).getAttribute('href')).toBe(
      '/admin/users'
    )
    expect(
      screen.getByRole('link', { name: 'Import' }).compareDocumentPosition(adminLink) &
        Node.DOCUMENT_POSITION_FOLLOWING
    ).toBeTruthy()
  })

  it('shows screenshot and document timeline children', () => {
    render(
      <MemoryRouter initialEntries={['/timeline/screenshots']}>
        <Sidebar isCollapsed={false} isMobileOpen toggleCollapse={vi.fn()} onNavigate={vi.fn()} />
      </MemoryRouter>
    )

    expect(screen.getByRole('link', { name: 'Screenshot' }).getAttribute('href')).toBe(
      '/timeline/screenshots'
    )
    expect(screen.getByRole('link', { name: 'Document' }).getAttribute('href')).toBe(
      '/timeline/documents'
    )
    expect(screen.getByRole('link', { name: 'Photos' }).getAttribute('href')).toBe(
      '/timeline/photos'
    )
  })

  it('always shows expandable menu controls and expands an unfocused section', async () => {
    const user = userEvent.setup()
    const { rerender } = render(
      <MemoryRouter initialEntries={['/albums']}>
        <Sidebar isCollapsed={false} isMobileOpen toggleCollapse={vi.fn()} onNavigate={vi.fn()} />
      </MemoryRouter>
    )

    const timelineControl = screen.getByRole('button', { name: 'Expand Timeline' })
    const utilityControl = screen.getByRole('button', { name: 'Expand Utility' })
    expect(timelineControl.getAttribute('aria-expanded')).toBe('false')
    expect(utilityControl.getAttribute('aria-expanded')).toBe('false')

    await user.click(timelineControl)

    expect(screen.getByRole('button', { name: 'Collapse Timeline' })).toBeTruthy()
    expect(screen.getByRole('link', { name: 'Photos' })).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Expand Utility' })).toBeTruthy()

    rerender(
      <MemoryRouter initialEntries={['/albums']}>
        <Sidebar isCollapsed isMobileOpen toggleCollapse={vi.fn()} onNavigate={vi.fn()} />
      </MemoryRouter>
    )

    expect(screen.getByRole('button', { name: 'Collapse Timeline' })).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Expand Utility' })).toBeTruthy()
  })
})
