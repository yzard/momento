import { mediaCache } from './cache/mediaCache'
import { dropNamespace } from './cache/namespace'
import type { UnitIdentity, Rep } from './cache/unitKey'
import type { Writer } from './cache/idbUnitStore'
import * as session from './loadSession'
import { ObjectUrlCache, type Asset } from './objectUrlCache'
import { previewLimit } from './upgradePolicy'

export type Priority = 0 | 1 | 2 | 3 | 4 | 5
interface Listener {
  resolve: (asset: Asset) => void
  reject: (err: unknown) => void
}
interface Target {
  key: string
  unit: UnitIdentity
  rep: Rep
}
interface Job {
  url: string
  target?: Target
  writer?: Writer
  key: string
  priority: Priority
  controller: AbortController
  listeners: Set<Listener>
  running: boolean
  timer?: ReturnType<typeof setTimeout>
  attempts: number
  missing: boolean
}
const preview = (p: Priority) => p === 0 || p >= 4
const group = (p: Priority) => (p === 3 ? 2 : p)
const aborted = () => new DOMException('Load cancelled', 'AbortError')
export class LoadScheduler {
  private jobs = new Map<string, Job>()
  private active: Priority[] = []
  private thumbnails = new ObjectUrlCache(48 * 1024 * 1024)
  private previews = new ObjectUrlCache(160 * 1024 * 1024)
  private observers = new Set<() => void>()
  private retained: ReadonlySet<string> = new Set()
  private generation = 0
  private wanted: ReadonlySet<string> = new Set()
  snapshot = () => this.generation
  subscribe = (fn: () => void) => {
    this.observers.add(fn)
    return () => {
      this.observers.delete(fn)
    }
  }
  beginGeneration(keep: ReadonlySet<string> = new Set()) {
    this.wanted = keep
    this.retained = new Set(
      [...this.jobs.values()].filter((job) => keep.has(job.url)).map((job) => job.key)
    )
    for (const job of this.jobs.values()) if (!keep.has(job.url)) this.cancel(job)
    session.begin()
    this.generation++
    this.observers.forEach((fn) => fn())
  }
  end() {
    this.generation++
    this.retained = new Set()
    this.wanted = new Set()
    for (const job of this.jobs.values()) this.cancel(job)
    session.end()
  }
  reset() {
    this.generation++
    this.retained = new Set()
    this.wanted = new Set()
    for (const j of this.jobs.values()) this.cancel(j)
    dropNamespace()
    this.clearMemory()
    session.reset()
  }
  clearMemory() {
    this.thumbnails.clear()
    this.previews.clear()
  }
  tier(priority: Priority) {
    return preview(priority) ? this.previews : this.thumbnails
  }
  canResume(generation: number, url: string) {
    return generation === this.generation || this.wanted.has(url)
  }
  load(url: string, priority: Priority, signal: AbortSignal, target?: Target): Promise<Asset> {
    const key = target?.key ?? url
    if (signal.aborted) return Promise.reject(aborted())
    const hit = (preview(priority) ? this.previews : this.thumbnails).acquire(key)
    if (hit) {
      if (priority === 5 && hit.size > previewLimit) {
        hit.release()
        return Promise.reject(Error('Preview exceeds tile allowance'))
      }
      return Promise.resolve(hit)
    }
    let job = this.jobs.get(key)
    if (!job) {
      job = {
        key,
        url,
        target,
        priority,
        controller: new AbortController(),
        listeners: new Set(),
        running: false,
        attempts: 0,
        missing: false,
      }
      this.jobs.set(key, job)
    }
    job.priority = Math.min(job.priority, priority) as Priority
    const current = job
    return new Promise((resolve, reject) => {
      const abort = () => {
        current.listeners.delete(listener)
        reject(aborted())
        // A focus change can reattach a surviving request in the same render.
        queueMicrotask(() => {
          if (!current.listeners.size && !this.retained.has(current.key)) this.cancel(current)
        })
      }
      const listener = {
        resolve: (asset: Asset) => {
          signal.removeEventListener('abort', abort)
          if (priority === 5 && asset.size > previewLimit) {
            asset.release()
            reject(Error('Preview exceeds tile allowance'))
          } else resolve(asset)
        },
        reject: (err: unknown) => {
          signal.removeEventListener('abort', abort)
          reject(err)
        },
      }
      current.listeners.add(listener)
      signal.addEventListener('abort', abort, { once: true })
      queueMicrotask(() => this.pump())
    })
  }
  private cancel(j: Job) {
    if (this.jobs.get(j.key) !== j) return
    this.jobs.delete(j.key)
    clearTimeout(j.timer)
    j.controller.abort()
    // An active fetch owns its writer until the body fails or the commit finishes.
    if ((!j.running || j.timer) && j.writer) void mediaCache.abort(j.writer)
    j.listeners.forEach((l) => l.reject(aborted()))
  }
  private pump() {
    for (const j of [...this.jobs.values()].sort((a, b) => a.priority - b.priority)) {
      const p = j.priority
      if (this.active.length >= 6) return
      if (
        (!j.listeners.size && !this.retained.has(j.key)) ||
        j.running ||
        j.timer ||
        this.active.filter((x) => group(x) === group(p)).length >= (group(p) === 2 ? 4 : 1)
      )
        continue
      if (preview(p) && this.active.filter(preview).length >= 2) continue
      if (p === 5 && [...this.jobs.values()].some((other) => other.priority === 2)) continue
      j.running = true
      this.active.push(p)
      void this.fetchJob(j)
        .catch((err) => {
          if (j.writer) void mediaCache.abort(j.writer)
          j.listeners.forEach((l) => l.reject(err))
        })
        .finally(() => {
          j.running = false
          this.active.splice(this.active.indexOf(p), 1)
          if (!j.timer && this.jobs.get(j.key) === j) this.jobs.delete(j.key)
          this.pump()
        })
    }
  }
  private async fetchJob(j: Job) {
    if (j.target && !j.writer) j.writer = await mediaCache.begin(j.target.unit, j.target.rep)
    if (j.controller.signal.aborted) {
      if (j.writer) await mediaCache.abort(j.writer)
      throw aborted()
    }
    const response = await fetch(j.url, {
      credentials: 'same-origin',
      cache:
        j.target || /^\/api\/v1\/(media|trash|faces|places)\//.test(j.url) ? 'no-store' : 'default',
      headers: session.headers(),
      signal: j.controller.signal,
    })
    let delay: number | null = null
    if (response.status === 409) {
      const { code } = await response.json()
      const retry = response.headers.get('Retry-After')
      const seconds = retry && /^\d+$/.test(retry) ? Number(retry) : null
      if (code === 'thumbnail_not_ready' && j.attempts < 6) {
        delay = seconds ?? Math.min(30, 2 ** (j.attempts + 1))
        j.attempts++
      } else if (code === 'preview_not_ready') {
        if (j.priority === 5) throw Error('Preview is pending')
        if (j.priority === 0 || j.priority === 4) delay = Math.max(1, Math.min(10, seconds ?? 2))
      }
    } else if (response.status === 404 && !j.missing) {
      delay = 5
      j.missing = true
    }
    if (delay !== null) {
      if (j.controller.signal.aborted) throw aborted()
      void response.body?.cancel().catch(() => undefined)
      j.timer = setTimeout(() => {
        j.timer = undefined
        this.pump()
      }, delay * 1000)
      return
    }
    if (!response.ok) {
      if (j.writer && [401, 403, 404, 410].includes(response.status))
        await mediaCache.evict(j.writer)
      throw Error('Media request failed (' + response.status + ')')
    }
    const length = response.headers.get('Content-Length')
    if (
      j.priority === 5 &&
      (length === null || !/^\d+$/.test(length) || Number(length) > previewLimit)
    ) {
      j.controller.abort()
      throw Error('Preview exceeds tile allowance')
    }
    if (j.writer && length !== null && /^\d+$/.test(length))
      await mediaCache.reserve(j.writer, Number(length))
    const blob = await response.blob()
    if (
      length !== null &&
      /^\d+$/.test(length) &&
      !response.headers.has('Content-Encoding') &&
      blob.size !== Number(length)
    )
      throw Error('Incomplete media response')
    if (j.priority === 5 && blob.size > previewLimit) throw Error('Preview exceeds tile allowance')
    if (j.writer) {
      if (response.status === 200) await mediaCache.commit(j.writer, blob)
      else await mediaCache.abort(j.writer)
    }
    if (j.controller.signal.aborted) throw aborted()
    const cache = preview(j.priority) ? this.previews : this.thumbnails
    const pin = cache.publish(j.key, blob)
    try {
      j.listeners.forEach((l) => l.resolve(cache.acquire(j.key)!))
    } finally {
      pin.release()
    }
  }
}
export const scheduler = new LoadScheduler()
