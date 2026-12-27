import { useRef, useState, type TouchEvent } from 'react'
import { queryClient } from '../../lib/queryClient'

function atTop(target: EventTarget, root: HTMLElement) {
  if (!(target instanceof Element) || !root.contains(target)) return false
  if (
    target.closest(
      'input, textarea, select, [role="slider"], [role="dialog"], .leaflet-container, .maplibregl-map, canvas, video'
    )
  )
    return false
  for (let element: Element | null = target; element; element = element.parentElement) {
    if (element.scrollTop > 0) return false
    if (element === root) return true
  }
  return false
}

export function usePullRefresh() {
  const start = useRef<{ x: number; y: number } | null>(null)
  const busy = useRef(false)
  const [ready, setReady] = useState(false)
  const [refreshing, setRefreshing] = useState(false)

  function reset() {
    start.current = null
    setReady(false)
  }

  function onTouchStart(event: TouchEvent<HTMLElement>) {
    reset()
    if (busy.current || event.touches.length !== 1 || !atTop(event.target, event.currentTarget))
      return
    const touch = event.touches[0]
    if (!touch) return reset()
    start.current = { x: touch.clientX, y: touch.clientY }
  }

  function onTouchMove(event: TouchEvent<HTMLElement>) {
    if (!start.current) return
    if (event.touches.length !== 1 || !atTop(event.target, event.currentTarget)) return reset()
    const touch = event.touches[0]
    if (!touch) return reset()
    const dy = touch.clientY - start.current.y
    const dx = Math.abs(touch.clientX - start.current.x)
    if (dy < -8 || (dx > 10 && dx > dy)) return reset()
    setReady(dy >= 80)
  }

  async function onTouchEnd() {
    const refresh = start.current && ready && !busy.current
    reset()
    if (!refresh) return
    busy.current = true
    setRefreshing(true)
    try {
      await queryClient.refetchQueries({ type: 'active' })
    } finally {
      busy.current = false
      setRefreshing(false)
    }
  }

  return {
    handlers: { onTouchStart, onTouchMove, onTouchEnd, onTouchCancel: reset },
    status: refreshing ? 'Refreshing…' : ready ? 'Release to refresh' : null,
  }
}
