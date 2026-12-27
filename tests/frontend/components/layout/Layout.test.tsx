import { queryClient } from '../../../../src/frontend/lib/queryClient'
import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from '../../../../src/frontend/node_modules/react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../../../../src/frontend/hooks/useAuth', () => ({
  useAuth: () => ({ user: { username: 'admin' } }),
}))

import Layout from '../../../../src/frontend/components/layout/Layout'

describe('Layout', () => {
  beforeEach(() => {
    const values = new Map<string, string>()
    vi.stubGlobal('localStorage', {
      getItem: (key: string) => values.get(key) ?? null,
      setItem: (key: string, value: string) => values.set(key, value),
    })
  })

  afterEach(() => {
    vi.restoreAllMocks()
    cleanup()
    vi.unstubAllGlobals()
  })

  function mountLayout() {
    return render(
      <MemoryRouter>
        <Layout />
      </MemoryRouter>
    )
  }

  it('refreshes only after a downward pull at the top', () => {
    const refresh = vi.spyOn(queryClient, 'refetchQueries').mockResolvedValue()
    mountLayout()
    const main = screen.getByRole('main')
    function pull(distance: number) {
      fireEvent.touchStart(main, { touches: [{ clientX: 10, clientY: 0 }] })
      fireEvent.touchMove(main, { touches: [{ clientX: 10, clientY: distance }] })
      fireEvent.touchEnd(main)
    }
    main.scrollTop = 100
    pull(120)
    main.scrollTop = 0
    pull(30)
    expect(refresh).not.toHaveBeenCalled()
    pull(120)
    expect(refresh).toHaveBeenCalledTimes(1)
    expect(refresh).toHaveBeenCalledWith({ type: 'active' })
  })

  it('restores each desktop sidebar choice after remount', () => {
    let view = mountLayout()
    for (const action of ['Expand Sidebar', 'Collapse Sidebar']) {
      fireEvent.click(screen.getByRole('button', { name: action }))
      view.unmount()
      view = mountLayout()
      const next = action === 'Expand Sidebar' ? 'Collapse Sidebar' : 'Expand Sidebar'
      expect(screen.getByRole('button', { name: next })).toBeTruthy()
    }
  })

  it('still toggles when storage is unavailable', () => {
    const denied = () => {
      throw new DOMException('Storage disabled', 'SecurityError')
    }
    vi.stubGlobal('localStorage', { getItem: denied, setItem: denied })
    mountLayout()
    fireEvent.click(screen.getByRole('button', { name: 'Expand Sidebar' }))
    expect(screen.getByRole('button', { name: 'Collapse Sidebar' })).toBeTruthy()
  })

  it('starts with the desktop sidebar folded', () => {
    mountLayout()

    expect(screen.getByRole('button', { name: 'Expand Sidebar' })).toBeTruthy()
  })

  it('opens the mobile drawer with full labels', () => {
    mountLayout()

    fireEvent.click(screen.getByRole('button', { name: 'Open navigation' }))

    expect(screen.getByRole('button', { name: 'Collapse Sidebar' })).toBeTruthy()
    expect(screen.getByRole('link', { name: 'Timeline' })).toBeTruthy()
  })
})
