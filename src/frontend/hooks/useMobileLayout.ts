import { useMediaQuery } from './useMediaQuery'

export const MOBILE_LAYOUT_QUERY = '(max-width: 767.98px)'
export function useMobileLayout() {
  return useMediaQuery(MOBILE_LAYOUT_QUERY)
}
