import { namespaceKey, randomId } from './unitKey'
import { mediaCache, initializeBudget } from './mediaCache'
export const namespaceStorage = 'momento.mediaCache.namespace'
let active: { userId: number; id: string } | null = null
let key: string | null = null
export const currentNamespace = () => key
function saved(): typeof active {
  try {
    const value = JSON.parse(window.localStorage.getItem(namespaceStorage) ?? 'null')
    return value && Number.isSafeInteger(value.userId) && typeof value.id === 'string'
      ? value
      : null
  } catch {
    return null
  }
}
export function namespaceChanged() {
  return saved()?.id !== active?.id
}
export function activateNamespace(userId: number, fresh: boolean) {
  const previous = saved()
  if (previous && previous.userId === userId && !fresh) active = previous
  else {
    if (previous) void mediaCache.clear(namespaceKey(location.origin, previous.id))
    active = { userId, id: randomId() }
    try {
      window.localStorage.setItem(namespaceStorage, JSON.stringify(active))
    } catch {
      /* Restricted storage keeps the namespace in this tab. */
    }
  }
  key = namespaceKey(location.origin, active.id)
  initializeBudget()
}
export function dropNamespace() {
  const old = active
  const previousKey = key
  active = null
  key = null
  if (previousKey) void mediaCache.clear(previousKey)
  if (old && saved()?.id === old.id) window.localStorage.removeItem(namespaceStorage)
}
