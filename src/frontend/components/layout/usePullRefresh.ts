import { useEffect, useRef, useState, type TouchEvent, type WheelEvent } from 'react'
import { useLocation } from 'react-router-dom'
import { useAuth } from '../../hooks/useAuth'
import { queryClient } from '../../lib/queryClient'

function atTop(target: EventTarget, root: HTMLElement) {
  if (!(target instanceof Element) || !root.contains(target)) return false
  if (
    target.closest(
      'input, textarea, select, [role="slider"], [role="dialog"]:not([data-refreshable-collection]), [role="scrollbar"], [data-media-viewer], .leaflet-container, .maplibregl-map, canvas, video'
    )
  )
    return false
  for (let element: Element | null = target; element; element = element.parentElement) {
    if (element.scrollTop > 0 || element.hasAttribute('data-timeline-paging')) return false
    if (element === root) return true
  }
  return false
}

export function usePullRefresh() {
  const start = useRef<{ x: number; y: number } | null>(null)
  const busy = useRef(false)
  const [ready, setReady] = useState(false)
  const { pathname } = useLocation()
  const { refreshUser } = useAuth()
  const [status, setStatus] = useState<string | null>(null)
  const feedback = useRef<number | undefined>(undefined)
  const wheel = useRef({ last: 0, distance: 0, blocked: false })
  const generation = useRef(0)

  useEffect(() => {
    generation.current++
    setStatus(null)
    setReady(false)
    start.current = null
    wheel.current = { last: 0, distance: 0, blocked: false }
    return () => {
      busy.current = false
      window.clearTimeout(feedback.current)
    }
  }, [pathname])

  async function refresh() {
    if (busy.current) return
    const page = generation.current
    busy.current = true
    window.clearTimeout(feedback.current)
    setStatus('Refreshing…')
    try {
      if (pathname.replace(/\/$/, '') === '/settings') await refreshUser()
      else
        await queryClient.refetchQueries(
          { type: 'active' },
          { throwOnError: true, cancelRefetch: false }
        )
      if (page === generation.current) setStatus('Refreshed')
    } catch {
      if (page === generation.current) setStatus('Refresh failed')
    } finally {
      if (page === generation.current) {
        busy.current = false
        feedback.current = window.setTimeout(() => setStatus(null), 2000)
      }
    }
  }

  function onWheel(event: WheelEvent<HTMLElement>) {
    const gesture = wheel.current
    const now = Date.now()
    // Keep momentum from a scroll that reached the top from starting a refresh.
    if (now - gesture.last > 240) {
      gesture.distance = 0
      gesture.blocked = false
    }
    gesture.last = now
    if (gesture.blocked) return
    const mode = event.deltaMode
    if (
      busy.current ||
      start.current ||
      event.ctrlKey ||
      event.metaKey ||
      event.shiftKey ||
      event.deltaY >= 0 ||
      Math.abs(event.deltaX) >= -event.deltaY ||
      !atTop(event.target, event.currentTarget)
    ) {
      gesture.blocked = true
      return
    }
    gesture.distance -=
      event.deltaY * (mode === 1 ? 16 : mode === 2 ? event.currentTarget.clientHeight : 1)
    if (gesture.distance >= 100) {
      gesture.blocked = true
      void refresh()
    }
  }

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

  function onTouchEnd() {
    const shouldRefresh = start.current && ready
    reset()
    if (shouldRefresh) void refresh()
  }

  return {
    handlers: { onWheel, onTouchStart, onTouchMove, onTouchEnd, onTouchCancel: reset },
    status: ready ? 'Release to refresh' : status,
  }
}
