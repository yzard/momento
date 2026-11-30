import { afterEach, expect, it, vi } from 'vitest'
import {
  LoadScheduler,
  type Priority,
} from '../../../../src/frontend/lib/mediaLoading/loadScheduler'

afterEach(() => {
  vi.unstubAllGlobals()
  vi.useRealTimers()
})

it('admits the focused pair and four thumbnails before lower priority work', async () => {
  const scheduler = new LoadScheduler()
  const requests = vi.fn(
    (_path: string, init: RequestInit) =>
      new Promise((_resolve, reject) =>
        init.signal?.addEventListener('abort', () => reject(Error('cancelled')))
      )
  )
  vi.stubGlobal('fetch', requests)
  const priorities: Priority[] = [5, 4, 3, 2, 2, 2, 2, 1, 0]
  const pending = priorities.map((p, i) =>
    scheduler.load('/' + i, p, new AbortController().signal).catch(() => null)
  )
  await Promise.resolve()
  expect(requests.mock.calls.map(([url]) => url)).toEqual(['/8', '/7', '/3', '/4', '/5', '/6'])
  scheduler.beginGeneration()
  await Promise.all(pending)
  expect(requests.mock.calls.every(([, init]) => init.signal?.aborted)).toBe(true)
})

it('cancels a retry timer on navigation and never reads an oversized upgrade', async () => {
  vi.useFakeTimers()
  const scheduler = new LoadScheduler()
  const blob = vi.fn()
  const fetcher = vi
    .fn()
    .mockResolvedValueOnce(
      new Response(JSON.stringify({ code: 'thumbnail_not_ready' }), {
        status: 409,
        headers: { 'Retry-After': '2' },
      })
    )
    .mockResolvedValueOnce(
      new Response(JSON.stringify({ code: 'thumbnail_not_ready' }), { status: 409 })
    )
    .mockResolvedValueOnce({
      status: 200,
      ok: true,
      headers: new Headers({ 'Content-Length': String(9 * 1024 * 1024) }),
      blob,
    })
  vi.stubGlobal('fetch', fetcher)
  const pending = scheduler.load('/tile', 2, new AbortController().signal).catch(() => null)
  await vi.advanceTimersByTimeAsync(2000)
  expect(fetcher).toHaveBeenCalledTimes(2)
  scheduler.beginGeneration()
  await pending
  await vi.advanceTimersByTimeAsync(40000)
  expect(fetcher).toHaveBeenCalledTimes(2)
  await expect(scheduler.load('/preview', 5, new AbortController().signal)).rejects.toThrow(
    'allowance'
  )
  expect(blob).not.toHaveBeenCalled()
})
