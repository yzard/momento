import { isAxiosError } from 'axios'
export const MAP_VERSION_RECHECK_MS = 300_000
export const LEGACY_TILE_MS = 600_000
const legacy = new Set<string>()
export async function serverVersion(namespace: string, get: () => Promise<string>) {
  if (legacy.has(namespace)) return 'legacy'
  try {
    return await get()
  } catch (error) {
    if (!isAxiosError(error) || error.response?.status !== 404) throw error
    legacy.add(namespace)
    return 'legacy'
  }
}
