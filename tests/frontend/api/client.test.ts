import axios, { type InternalAxiosRequestConfig } from 'axios'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { apiClient, setAuthenticationFailureHandler } from '../../../src/frontend/api/client'

function rejectedResponse(status: number, data: { code?: string }) {
  return (config: InternalAxiosRequestConfig) =>
    Promise.reject({
      config,
      isAxiosError: true,
      response: {
        config,
        data,
        headers: {},
        status,
        statusText: 'Forbidden',
      },
    })
}

afterEach(() => {
  setAuthenticationFailureHandler(null)
  vi.restoreAllMocks()
})

describe('apiClient', () => {
  it('notifies the authentication provider when password change is required', async () => {
    const authenticationFailureHandler = vi.fn()
    setAuthenticationFailureHandler(authenticationFailureHandler)

    await expect(
      apiClient.get('/protected', {
        adapter: rejectedResponse(403, { code: 'password_change_required' }),
      })
    ).rejects.toMatchObject({
      response: { status: 403 },
    })

    expect(authenticationFailureHandler).toHaveBeenCalledOnce()
  })

  it('does not end the session for an ordinary authorization failure', async () => {
    const authenticationFailureHandler = vi.fn()
    setAuthenticationFailureHandler(authenticationFailureHandler)

    await expect(
      apiClient.get('/protected', {
        adapter: rejectedResponse(403, {}),
      })
    ).rejects.toMatchObject({ response: { status: 403 } })

    expect(authenticationFailureHandler).not.toHaveBeenCalled()
  })

  it('refreshes an expired browser session with HttpOnly cookies', async () => {
    vi.spyOn(axios, 'post').mockResolvedValue({ data: {} })

    await expect(
      apiClient.get('/protected', {
        adapter: rejectedResponse(401, {}),
      })
    ).rejects.toMatchObject({ response: { status: 401 } })

    expect(axios.post).toHaveBeenCalledWith('/api/v1/user/session/refresh', null, {
      withCredentials: true,
    })
  })

  it('reports a failed browser session refresh', async () => {
    const authenticationFailureHandler = vi.fn()
    setAuthenticationFailureHandler(authenticationFailureHandler)
    vi.spyOn(axios, 'post').mockRejectedValue(new Error('refresh failed'))

    await expect(
      apiClient.get('/protected', {
        adapter: rejectedResponse(401, {}),
      })
    ).rejects.toThrow('refresh failed')

    expect(authenticationFailureHandler).toHaveBeenCalledOnce()
  })

  it('does not recursively refresh a browser session endpoint', async () => {
    vi.spyOn(axios, 'post')

    await expect(
      apiClient.post('/user/session/create', null, {
        adapter: rejectedResponse(401, {}),
      })
    ).rejects.toMatchObject({ response: { status: 401 } })

    expect(axios.post).not.toHaveBeenCalled()
  })

  it('serializes refresh through navigator.locks and recovers if another tab already rotated cookies', async () => {
    const authenticationFailureHandler = vi.fn()
    setAuthenticationFailureHandler(authenticationFailureHandler)
    const lockRequest = vi.fn(
      async (_name: string, callback: () => Promise<unknown>) => await callback()
    )
    vi.stubGlobal('navigator', { locks: { request: lockRequest } })
    vi.spyOn(axios, 'post').mockRejectedValue(new Error('rotated by another tab'))

    let attempts = 0
    const adapter = vi.fn((config: InternalAxiosRequestConfig) => {
      attempts += 1
      if (attempts === 1) {
        return rejectedResponse(401, {})(config)
      }
      return Promise.resolve({
        config,
        data: { recovered: true },
        headers: {},
        status: 200,
        statusText: 'OK',
      })
    })

    const response = await apiClient.get('/protected', { adapter })

    expect(lockRequest).toHaveBeenCalledWith('momento-refresh', expect.any(Function))
    expect(response.data).toEqual({ recovered: true })
    expect(authenticationFailureHandler).not.toHaveBeenCalled()
    vi.unstubAllGlobals()
  })

  it('marks queued retries with _retry so they do not trigger a second refresh loop', async () => {
    let releaseRefresh!: () => void
    const refreshPost = vi.spyOn(axios, 'post').mockImplementation(
      () =>
        new Promise((resolve) => {
          releaseRefresh = () => resolve({ data: {} })
        })
    )

    const adapter = vi.fn((config: InternalAxiosRequestConfig) => rejectedResponse(401, {})(config))

    const first = apiClient.get('/first', { adapter })
    const second = apiClient.get('/second', { adapter })
    await vi.waitFor(() => expect(refreshPost).toHaveBeenCalledTimes(1))
    releaseRefresh()

    await expect(first).rejects.toMatchObject({ response: { status: 401 } })
    await expect(second).rejects.toMatchObject({ response: { status: 401 } })
    expect(refreshPost).toHaveBeenCalledTimes(1)
  })
})
