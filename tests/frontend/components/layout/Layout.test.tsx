import { queryClient } from '../../../../src/frontend/lib/queryClient'
import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from '../../../../src/frontend/node_modules/react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const refreshUser = vi.fn().mockResolvedValue(undefined)

vi.mock('../../../../src/frontend/hooks/useAuth', () => ({
  useAuth: () => ({ user: { username: 'admin' }, refreshUser }),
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

  it('leaves historical timeline pulls to pagination until a new gesture at the latest page', () => {
    const refresh = vi.spyOn(queryClient, 'refetchQueries').mockResolvedValue()
    mountLayout()
    const timeline = document.createElement('div')
    screen.getByRole('main').append(timeline)
    timeline.dataset.timelinePaging = ''
    fireEvent.wheel(timeline, { deltaY: -150 })
    fireEvent.touchStart(timeline, { touches: [{ clientX: 0, clientY: 0 }] })
    fireEvent.touchMove(timeline, { touches: [{ clientX: 0, clientY: 120 }] })
    delete timeline.dataset.timelinePaging
    fireEvent.touchEnd(timeline)
    fireEvent.wheel(timeline, { deltaY: -150 })
    expect(refresh).not.toHaveBeenCalled()
    fireEvent.touchStart(timeline, { touches: [{ clientX: 0, clientY: 0 }] })
    fireEvent.touchMove(timeline, { touches: [{ clientX: 0, clientY: 120 }] })
    fireEvent.touchEnd(timeline)
    expect(refresh).toHaveBeenCalledOnce()
  })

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
    expect(refresh).toHaveBeenCalledWith(
      { type: 'active' },
      { throwOnError: true, cancelRefetch: false }
    )
  })

  it('accumulates pixel deltas only for gestures starting at the top and ignores inertia', () => {
    const refresh = vi.spyOn(queryClient, 'refetchQueries').mockResolvedValue()
    mountLayout()
    const main = screen.getByRole('main')
    let time = 100
    function wheel(deltaY: number, gap: number) {
      time += gap
      vi.spyOn(Date, 'now').mockReturnValue(time)
      fireEvent.wheel(main, { deltaY })
    }
    main.scrollTop = 30
    wheel(-180, 300)
    main.scrollTop = 0
    wheel(-160, 15)
    wheel(-40, 400)
    expect(refresh).not.toHaveBeenCalled()
    wheel(-40, 15)
    wheel(-40, 15)
    wheel(-180, 15)
    expect(refresh).toHaveBeenCalledTimes(1)
  })

  it('leaves horizontal gestures, zoom and map controls alone', () => {
    const refresh = vi.spyOn(queryClient, 'refetchQueries').mockResolvedValue()
    mountLayout()
    const main = screen.getByRole('main')
    fireEvent.wheel(main, { deltaY: -160, deltaX: 200 })
    fireEvent.wheel(main, { deltaY: -160, ctrlKey: true })
    main.classList.add('leaflet-container')
    fireEvent.wheel(main, { deltaY: -160 })
    expect(refresh).not.toHaveBeenCalled()
  })

  it.each([true, false])('only refreshes dialogs marked as collection pages (%s)', (collection) => {
    const refresh = vi.spyOn(queryClient, 'refetchQueries').mockResolvedValue()
    mountLayout()
    const dialog = document.createElement('div')
    dialog.setAttribute('role', 'dialog')
    if (collection) dialog.dataset.refreshableCollection = ''
    screen.getByRole('main').append(dialog)
    fireEvent.wheel(dialog, { deltaY: -120 })
    expect(refresh).toHaveBeenCalledTimes(collection ? 1 : 0)
  })

  it('reports a failed request instead of indicating success', async () => {
    vi.spyOn(queryClient, 'refetchQueries').mockRejectedValue(new Error('offline'))
    mountLayout()
    fireEvent.wheel(screen.getByRole('main'), { deltaY: -120 })
    expect(await screen.findByText('Refresh failed')).toBeTruthy()
  })

  it('reloads account data on the settings page', () => {
    render(
      <MemoryRouter initialEntries={['/settings']}>
        <Layout />
      </MemoryRouter>
    )
    fireEvent.wheel(screen.getByRole('main'), { deltaY: -150 })
    expect(refreshUser).toHaveBeenCalledOnce()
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
