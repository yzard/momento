import { randomId } from './cache/unitKey'
import { mediaApi } from '../../api/media'
const key = 'momento.mediaLoad'
let enabled = false
let opened = false
export let thumbnailSize = 400
function identity() {
  let id = sessionStorage.getItem(key)
  if (!id) {
    id = randomId()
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
  if (enabled && opened)
    void mediaApi
      .beginLoadSession(identity(), next)
      .catch((error) => console.debug('Media load begin failed', error))
}
export function headers(): Record<string, string> {
  if (enabled) opened = true
  return enabled
    ? { 'Momento-Load-Session': identity(), 'Momento-Load-Generation': String(generation()) }
    : {}
}
export function end() {
  if (enabled && opened)
    void mediaApi
      .endLoadSession(identity())
      .catch((error) => console.debug('Media load end failed', error))
  opened = false
}
export function reset() {
  end()
  enabled = false
  sessionStorage.removeItem(key)
  sessionStorage.removeItem(key + '.generation')
}
