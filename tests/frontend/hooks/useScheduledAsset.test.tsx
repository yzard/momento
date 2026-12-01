import { act, cleanup, renderHook, waitFor } from '@testing-library/react'
import { afterEach, expect, it, vi } from 'vitest'
import { useScheduledAsset } from '../../../src/frontend/hooks/useScheduledAsset'
import { scheduler } from '../../../src/frontend/lib/mediaLoading/loadScheduler'
import { useAssetFixture } from '../lib/mediaLoading/browserFixture'

useAssetFixture()
afterEach(() => {
  cleanup()
  scheduler.reset()
  vi.restoreAllMocks()
})

it('pins a memory hit on the first render and keeps the same URL across generations', () => {
  const tier = scheduler.tier(3)
  const asset = tier.publish('/tiny', new Blob(['image']))
  asset.release()
  const acquire = vi.spyOn(tier, 'acquire')
  const frames: (string | undefined)[] = []
  const view = renderHook(
    ({ allow }) => {
      const url = useScheduledAsset('/tiny', 3, null, 'tiny', 0, undefined, allow)
      frames.push(url)
      return url
    },
    { initialProps: { allow: true } }
  )
  expect(frames[0]).toBe(asset.url)
  for (let page = 0; page < 3; page++) {
    act(() => scheduler.beginGeneration())
    view.rerender({ allow: false })
  }
  expect(new Set(frames)).toEqual(new Set([asset.url]))
  expect(acquire).toHaveBeenCalledTimes(1)
  expect(fetch).not.toHaveBeenCalled()
  tier.clear()
  expect(URL.revokeObjectURL).not.toHaveBeenCalled()
  view.unmount()
  expect(URL.revokeObjectURL).toHaveBeenCalledWith(asset.url)
})

it('retries an externally cancelled load once and keeps a retained pending load', async () => {
  const original = fetch
  let calls = 0
  let finish!: () => void
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string, init: RequestInit) => {
      if (++calls === 1)
        await new Promise((_, reject) =>
          init.signal!.addEventListener('abort', () =>
            reject(new DOMException('cancelled', 'AbortError'))
          )
        )
      else
        await new Promise<void>((resolve) => {
          finish = resolve
        })
      return original(url, init)
    })
  )
  const { result } = renderHook(() => useScheduledAsset('/tiny', 3, null, 'tiny'))
  await waitFor(() => expect(calls).toBe(1))
  act(() => scheduler.beginGeneration())
  await waitFor(() => expect(calls).toBe(2))
  act(() => scheduler.beginGeneration(new Set(['/tiny'])))
  finish()
  await waitFor(() => expect(result.current).toMatch(/^blob:/))
  expect(calls).toBe(2)
})

it('releases the previous identity and never displays it for a new asset version', async () => {
  const { result, rerender } = renderHook(
    ({ path, version, allow }) =>
      useScheduledAsset(
        path,
        3,
        { mediaId: 1, assetVersion: version },
        'tiny',
        0,
        undefined,
        allow
      ),
    { initialProps: { path: '/first', version: 'a', allow: true } }
  )
  await waitFor(() => expect(result.current).toMatch(/^blob:/))
  const first = result.current
  scheduler.clearMemory()
  rerender({ path: '/second', version: 'b', allow: false })
  expect(result.current).toBeUndefined()
  expect(URL.revokeObjectURL).toHaveBeenCalledWith(first)
  expect(fetch).toHaveBeenCalledTimes(1)
  rerender({ path: '/second', version: 'b', allow: true })
  await waitFor(() => expect(result.current).toMatch(/^blob:/))
  expect(result.current).not.toBe(first)
})
