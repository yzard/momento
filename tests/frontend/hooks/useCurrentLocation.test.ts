import { act, cleanup, renderHook } from '@testing-library/react'
import { afterEach, expect, it, vi } from 'vitest'
import { useCurrentLocation } from '../../../src/frontend/hooks/useCurrentLocation'
afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
  sessionStorage.clear()
})
it('requests one bounded fix and ignores the obsolete callback after locate', () => {
  vi.stubGlobal('isSecureContext', true)
  const get = vi.fn()
  vi.stubGlobal('navigator', { geolocation: { getCurrentPosition: get } })
  const { result } = renderHook(useCurrentLocation)
  expect(get.mock.calls[0]?.[2]).toEqual({
    enableHighAccuracy: false,
    timeout: 10000,
    maximumAge: 120000,
  })
  act(() => result.current.locate())
  act(() => get.mock.calls[0]![0]({ coords: { latitude: 7 } }))
  expect(result.current.fix).toBeNull()
  act(() => get.mock.calls[1]![0]({ coords: { latitude: 11 } }))
  expect(result.current.fix?.latitude).toBe(11)
})
it.each([1, 3])('keeps the map available after error %s', (code) => {
  vi.stubGlobal('isSecureContext', true)
  vi.stubGlobal('navigator', {
    geolocation: {
      getCurrentPosition: (_: unknown, err: (e: { code: number }) => void) => err({ code }),
    },
  })
  const { result } = renderHook(useCurrentLocation)
  expect(result.current.fix).toBeNull()
  expect(result.current.status).toBe(code === 1 ? 'denied' : 'timeout')
  expect(result.current.denied).toBe(code === 1)
})
it('skips devices without secure geolocation', () => {
  const get = vi.fn()
  vi.stubGlobal('navigator', { geolocation: { getCurrentPosition: get } })
  vi.stubGlobal('isSecureContext', false)
  const first = renderHook(useCurrentLocation)
  expect(get).not.toHaveBeenCalled()
  first.unmount()
  vi.stubGlobal('isSecureContext', true)
  vi.stubGlobal('navigator', {})
  expect(renderHook(useCurrentLocation).result.current.fix).toBeNull()
})
