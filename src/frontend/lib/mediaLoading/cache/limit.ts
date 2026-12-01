export const limits = { MIB_256: 256, MIB_512: 512, GIB_1: 1024, GIB_2: 2048 } as const
export type CacheLimit = keyof typeof limits
export const limitKey = 'momento.mediaCache.limit'
let sessionLimit: CacheLimit = 'MIB_512'
export function setSelectedLimit(value: CacheLimit) {
  sessionLimit = value
  try {
    window.localStorage.setItem(limitKey, value)
  } catch {
    /* The current tab still applies the size. */
  }
}
export function selectedLimit(): CacheLimit {
  let value: string | null = null
  try {
    value = window.localStorage.getItem(limitKey)
  } catch {
    /* Use the default in restricted browsers. */
  }
  return value && Object.hasOwn(limits, value) ? (value as CacheLimit) : sessionLimit
}
let quota = Infinity
export async function estimateStorage() {
  try {
    quota = (await navigator.storage?.estimate())?.quota ?? Infinity
  } catch {
    quota = Infinity
  }
}
export const budget = () => Math.floor(Math.min(limits[selectedLimit()] * 1024 * 1024, quota / 2))
