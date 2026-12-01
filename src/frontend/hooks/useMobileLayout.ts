import { useSyncExternalStore } from 'react'
export const MOBILE_LAYOUT_QUERY = '(max-width: 767.98px)'
function subscribe(listener: () => void) {
  const media = window.matchMedia?.(MOBILE_LAYOUT_QUERY)
  media?.addEventListener('change', listener)
  return () => media?.removeEventListener('change', listener)
}
export function useMobileLayout() {
  return useSyncExternalStore(
    subscribe,
    () => window.matchMedia?.(MOBILE_LAYOUT_QUERY).matches ?? false,
    () => false
  )
}
