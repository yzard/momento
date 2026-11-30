import { beforeEach, afterEach, vi } from 'vitest'
export function useAssetFixture() {
  beforeEach(() => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string) => ({
        ok: true,
        status: 200,
        headers: new Headers(),
        blob: async () => new Blob([url], { type: 'image/jpeg' }),
      }))
    )
    URL.createObjectURL = vi.fn(() => 'blob:test-' + Math.random())
    URL.revokeObjectURL = vi.fn()
    HTMLImageElement.prototype.decode = vi.fn().mockResolvedValue(undefined)
    vi.stubGlobal(
      'IntersectionObserver',
      class {
        constructor(private cb: (entries: unknown[]) => void) {}
        observe() {
          this.cb([{ isIntersecting: true }])
        }
        disconnect() {}
      }
    )
  })
  afterEach(() => vi.unstubAllGlobals())
}
