import { useCallback, useEffect, useRef, useState } from 'react'
type LocationStatus = 'pending' | 'ready' | 'denied' | 'timeout' | 'unavailable'
export function useCurrentLocation() {
  const [fix, setFix] = useState<GeolocationCoordinates | null>(null)
  const [denied, setDenied] = useState(false)
  const [status, setStatus] = useState<LocationStatus>('pending')
  const serial = useRef(0)
  const locate = useCallback(() => {
    const request = ++serial.current
    setFix(null)
    setDenied(false)
    if (!window.isSecureContext || !navigator.geolocation) {
      setStatus('unavailable')
      return
    }
    setStatus('pending')
    navigator.geolocation.getCurrentPosition(
      (p) => {
        if (request !== serial.current) return
        setFix(p.coords)
        setStatus('ready')
      },
      (e) => {
        if (request !== serial.current) return
        setStatus(e.code === 1 ? 'denied' : e.code === 3 ? 'timeout' : 'unavailable')
        if (e.code === 1 && !sessionStorage.getItem('location-denied')) {
          sessionStorage.setItem('location-denied', '1')
          setDenied(true)
        }
      },
      { enableHighAccuracy: false, timeout: 10000, maximumAge: 120000 }
    )
  }, [])
  const invalidate = useCallback(() => {
    serial.current++
  }, [])
  useEffect(() => {
    locate()
    return invalidate
  }, [locate, invalidate])
  return { fix, status, denied, locate }
}
