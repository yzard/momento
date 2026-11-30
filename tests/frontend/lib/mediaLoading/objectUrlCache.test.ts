import { expect, it, vi } from 'vitest'
import { ObjectUrlCache } from '../../../../src/frontend/lib/mediaLoading/objectUrlCache'
it('evicts the oldest unreferenced blob and releases each reference once', () => {
  URL.createObjectURL = vi.fn().mockReturnValueOnce('blob:a').mockReturnValueOnce('blob:b')
  URL.revokeObjectURL = vi.fn()
  const cache = new ObjectUrlCache(5)
  const a = cache.publish('a', new Blob(['1234']))
  const extra = cache.acquire('a')!
  const b = cache.publish('b', new Blob(['5678']))
  a.release()
  a.release()
  expect(URL.revokeObjectURL).not.toHaveBeenCalled()
  extra.release()
  expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:a')
  expect(cache.acquire('a')).toBeNull()
  b.release()
  cache.clear()
  expect(URL.revokeObjectURL).toHaveBeenCalledTimes(2)
})
