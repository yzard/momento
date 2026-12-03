import { act, renderHook } from '@testing-library/react'
import { expect, it, vi } from 'vitest'
import { useMediaQuery } from '../../../src/frontend/hooks/useMediaQuery'

it('follows media query changes and releases its listener on unmount', () => {
  const query = Object.assign(new EventTarget(), { matches: false })
  const remove = vi.spyOn(query, 'removeEventListener')
  const match = vi.fn().mockReturnValue(query)
  vi.stubGlobal('matchMedia', match)
  try {
    const hook = renderHook(() => useMediaQuery('(min-width: 640px)'))
    expect(match).toHaveBeenCalledWith('(min-width: 640px)')
    expect(hook.result.current).toBe(false)
    act(() => {
      query.matches = true
      query.dispatchEvent(new Event('change'))
    })
    expect(hook.result.current).toBe(true)
    hook.unmount()
    expect(remove).toHaveBeenCalledWith('change', expect.any(Function))
  } finally {
    vi.unstubAllGlobals()
  }
})
