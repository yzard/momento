export interface Asset {
  url: string
  size: number
  release(): void
}

export class ObjectUrlCache {
  private entries = new Map<string, { url: string; size: number; refs: number; retired: boolean }>()
  private bytes = 0
  constructor(private readonly budget: number) {}
  peek(key: string): string | undefined {
    return this.entries.get(key)?.url
  }
  acquire(key: string): Asset | null {
    const entry = this.entries.get(key)
    if (!entry) return null
    this.entries.delete(key)
    this.entries.set(key, entry)
    entry.refs++
    let held = true
    return {
      url: entry.url,
      size: entry.size,
      release: () => {
        if (!held) return
        held = false
        entry.refs--
        if (entry.retired && !entry.refs) URL.revokeObjectURL(entry.url)
        else this.evict()
      },
    }
  }
  publish(key: string, blob: Blob): Asset {
    const existing = this.acquire(key)
    if (existing) return existing
    this.entries.set(key, {
      url: URL.createObjectURL(blob),
      size: blob.size,
      refs: 0,
      retired: false,
    })
    this.bytes += blob.size
    const asset = this.acquire(key)!
    this.evict()
    return asset
  }
  clear() {
    for (const e of this.entries.values()) {
      e.retired = true
      if (!e.refs) URL.revokeObjectURL(e.url)
    }
    this.entries.clear()
    this.bytes = 0
  }
  private evict() {
    for (const [key, e] of this.entries) {
      if (this.bytes <= this.budget) break
      if (e.refs) continue
      this.entries.delete(key)
      this.bytes -= e.size
      URL.revokeObjectURL(e.url)
    }
  }
}
