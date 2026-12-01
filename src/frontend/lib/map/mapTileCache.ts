import type { BoundingBox, Cluster, MapClustersResponse } from '../../api/map'
import type { IdbUnitStore } from '../mediaLoading/cache/idbUnitStore'
import { boxBounds, gapBoxes, inside, splitBox, tileId, viewportTiles, type Tile } from './tileGrid'
import { LEGACY_TILE_MS } from './mapVersion'

type Rows = Map<string, Cluster[]>
export class MapTileCache {
  private version?: string
  onVersionChange?: () => void
  private readonly ready: Promise<void>
  private readonly pending = new Map<string, Promise<{ version: string; rows: Rows }>>()
  private readonly controller = new AbortController()
  constructor(
    private ns: string,
    private store: IdbUnitStore,
    private fetch: (b: BoundingBox, z: number, signal: AbortSignal) => Promise<MapClustersResponse>
  ) {
    this.ready = store.currentMapVersion(ns).then((v) => {
      this.version = v
    })
  }
  get legacy() {
    return this.version === 'legacy'
  }
  close() {
    this.controller.abort()
  }
  async check(get: () => Promise<string>) {
    await this.ready
    const expected = this.version
    const next = await get()
    return this.adopt(expected, next)
  }
  private async adopt(expected: string | undefined, next: string) {
    this.controller.signal.throwIfAborted()
    if (this.version !== expected || next === this.version) return false
    const adopted = await this.store.deleteMapTilesExcept(this.ns, next, expected)
    this.controller.signal.throwIfAborted()
    this.version = adopted
    return adopted !== expected
  }
  private async fetchBox(box: Tile[], zoom: number, expected: string | undefined) {
    const response = await this.fetch(boxBounds(box), zoom, this.controller.signal)
    const version = response.mapVersion ?? 'legacy'
    this.controller.signal.throwIfAborted()
    const changed = await this.adopt(expected, version)
    if (this.version !== version) return { version, rows: new Map<string, Cluster[]>() }
    const rows = splitBox(box, response.clusters)
    await Promise.all(
      [...rows].map(([id, c]) => this.store.putMapTile(this.ns, version, id, c, Date.now()))
    )
    if (changed && expected !== undefined) this.onVersionChange?.()
    return { version, rows }
  }
  async load(
    bounds: BoundingBox,
    zoom: number,
    show: (data: MapClustersResponse | undefined, pending: boolean) => void
  ): Promise<void> {
    await this.ready
    const previous = this.version
    const persisted = await this.store.currentMapVersion(this.ns)
    if (persisted && this.version === previous) this.version = persisted
    const expected = this.version
    const visible = viewportTiles(bounds, zoom)
    const rows: Rows = new Map()
    if (expected)
      await Promise.all(
        visible.map(async (t) => {
          const id = tileId(t)
          const hit = await this.store.readMapTile(this.ns, expected, id)
          if (hit && (expected !== 'legacy' || Date.now() - hit.fetchedAt < LEGACY_TILE_MS))
            rows.set(id, hit.clusters)
        })
      )
    this.controller.signal.throwIfAborted()
    const publish = (pending: boolean) => {
      const unique = new Map<string, Cluster>()
      for (const clusters of rows.values())
        for (const c of clusters) if (inside(bounds, c)) unique.set(c.id, c)
      const clusters = [...unique.values()]
      show(
        rows.size || !pending
          ? { clusters, totalCount: clusters.reduce((n, c) => n + c.count, 0) }
          : undefined,
        pending
      )
    }
    const gaps = visible.filter((t) => !rows.has(tileId(t)))
    publish(!!gaps.length && navigator.onLine)
    if (!gaps.length || !navigator.onLine) return
    const key = tileId
    const boxes = gapBoxes(gaps.filter((t) => !this.pending.has(key(t))))
    for (const box of boxes) {
      const task = this.fetchBox(box, zoom, expected).finally(() => {
        for (const t of box) this.pending.delete(key(t))
      })
      for (const t of box) this.pending.set(key(t), task)
    }
    const tasks = new Set(gaps.map((t) => this.pending.get(key(t))!))
    let assemblyVersion = expected
    let remaining = tasks.size
    await Promise.all(
      [...tasks].map(async (task) => {
        const result = await task
        this.controller.signal.throwIfAborted()
        remaining--
        if (result.version !== this.version) return
        if (assemblyVersion !== result.version) {
          assemblyVersion = result.version
          rows.clear()
        }
        for (const tile of gaps) {
          const id = tileId(tile),
            clusters = result.rows.get(id)
          if (clusters) rows.set(id, clusters)
        }
        if (remaining && rows.size) publish(true)
      })
    )
    if (assemblyVersion !== this.version || rows.size !== visible.length) {
      return this.load(bounds, zoom, show)
    }
    publish(false)
  }
}
