import type { ReactNode } from 'react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, renderHook, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { usePollingStatus } from '../../../src/frontend/hooks/usePollingStatus'

function deferred<T>() {
  let resolve!: (value: T) => void
  const promise = new Promise<T>((resolvePromise) => {
    resolve = resolvePromise
  })
  return { promise, resolve }
}

function createWrapper() {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })
  return function Wrapper({ children }: { children: ReactNode }) {
    return <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
  }
}

describe('usePollingStatus', () => {
  afterEach(() => vi.restoreAllMocks())

  it('ignores an older status response that resolves after a refresh', async () => {
    const older = deferred<{ value: string }>()
    const newer = deferred<{ value: string }>()
    const load = vi.fn().mockReturnValueOnce(older.promise).mockReturnValueOnce(newer.promise)
    const { result } = renderHook(
      () => usePollingStatus(['test', 'polling-status'], load, 'failed', 60_000),
      { wrapper: createWrapper() }
    )
    await waitFor(() => expect(load).toHaveBeenCalledOnce())

    act(() => {
      void result.current.refresh()
    })
    await waitFor(() => expect(load).toHaveBeenCalledTimes(2))
    await act(async () => newer.resolve({ value: 'newer' }))
    await waitFor(() => expect(result.current.status?.value).toBe('newer'))

    await act(async () => older.resolve({ value: 'older' }))
    expect(result.current.status?.value).toBe('newer')
  })
})
