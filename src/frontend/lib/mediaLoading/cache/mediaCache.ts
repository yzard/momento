import { IdbUnitStore } from './idbUnitStore'
import { budget, estimateStorage } from './limit'
export const mediaCache = new IdbUnitStore(budget)
if (typeof window !== 'undefined') {
  window.addEventListener('pagehide', () => {
    void mediaCache.flush()
  })
  window.addEventListener('storage', (event) => {
    if (event.key === 'momento.mediaCache.limit') void mediaCache.resize()
  })
}
export function initializeBudget() {
  void estimateStorage().then(() => mediaCache.resize())
}
