import { mediaApi } from '../../api/media'
const key = 'momento.mediaLoad'
let enabled = false
export let thumbnailSize = 400
function identity() {
  let id = sessionStorage.getItem(key)
  if (!id) {
    const bytes = crypto.getRandomValues(new Uint8Array(16))
    bytes[6] = (bytes[6]! & 15) | 64
    bytes[8] = (bytes[8]! & 63) | 128
    const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('')
    id = [
      hex.slice(0, 8),
      hex.slice(8, 12),
      hex.slice(12, 16),
      hex.slice(16, 20),
      hex.slice(20),
    ].join('-')
    sessionStorage.setItem(key, id)
  }
  return id
}
function generation() {
  const value = Number(sessionStorage.getItem(key + '.generation'))
  return Number.isSafeInteger(value) && value >= 1 ? value : 1
}
export function configure(supported: boolean, size: number) {
  enabled = supported
  thumbnailSize = size
}
export function begin() {
  const previous = generation()
  if (previous === Number.MAX_SAFE_INTEGER) {
    end()
    sessionStorage.removeItem(key)
  }
  const next = previous === Number.MAX_SAFE_INTEGER ? 1 : previous + 1
  sessionStorage.setItem(key + '.generation', String(next))
  if (enabled)
    void mediaApi
      .beginLoadSession(identity(), next)
      .catch((error) => console.debug('Media load begin failed', error))
}
export function headers(): Record<string, string> {
  return enabled
    ? { 'Momento-Load-Session': identity(), 'Momento-Load-Generation': String(generation()) }
    : {}
}
export function end() {
  if (enabled)
    void mediaApi
      .endLoadSession(identity())
      .catch((error) => console.debug('Media load end failed', error))
}
export function reset() {
  end()
  enabled = false
  sessionStorage.removeItem(key)
  sessionStorage.removeItem(key + '.generation')
}
