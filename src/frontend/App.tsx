import { apiClient } from './api/client'
import * as loadSession from './lib/mediaLoading/loadSession'
import { scheduler } from './lib/mediaLoading/loadScheduler'
import { useEffect, useLayoutEffect, lazy, Suspense } from 'react'
import { Routes, Route, Navigate, useLocation } from 'react-router-dom'
import { AuthProvider } from './context/AuthContext'
import { ThemeProvider } from './context/ThemeContext'
import { useAuth } from './hooks/useAuth'
import Layout from './components/layout/Layout'
import PageErrorBoundary from './components/common/PageErrorBoundary'

const Login = lazy(() => import('./pages/Login'))
const Timeline = lazy(() => import('./pages/Timeline'))
const Albums = lazy(() => import('./pages/Albums'))
const Map = lazy(() => import('./pages/Map'))
const Settings = lazy(() => import('./pages/Settings'))
const Trash = lazy(() => import('./pages/Trash'))
const Deduplicate = lazy(() => import('./pages/Deduplicate'))
const Faces = lazy(() => import('./pages/Faces'))
const Places = lazy(() => import('./pages/Places'))
const AdminLayout = lazy(() => import('./pages/admin/AdminLayout'))
const AdminImportPage = lazy(() =>
  import('./pages/admin/AdminLayout').then((module) => ({ default: module.AdminImportPage }))
)
const AdminMetadataPage = lazy(() =>
  import('./pages/admin/AdminLayout').then((module) => ({ default: module.AdminMetadataPage }))
)
const AdminAIPage = lazy(() =>
  import('./pages/admin/AdminLayout').then((module) => ({ default: module.AdminAIPage }))
)
const AdminUsersPage = lazy(() =>
  import('./pages/admin/AdminLayout').then((module) => ({ default: module.AdminUsersPage }))
)

function LoadingScreen() {
  return <div className="flex items-center justify-center h-screen">Loading...</div>
}

function ProtectedRoute({ children }: { children: React.ReactNode }) {
  const { isAuthenticated, isLoading } = useAuth()

  if (isLoading) {
    return <LoadingScreen />
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" replace />
  }

  return <>{children}</>
}

function AdminRoute({ children }: { children: React.ReactNode }) {
  const { user } = useAuth()
  if (user?.role !== 'admin') return <Navigate to="/settings" replace />
  return <>{children}</>
}

function AppRoutes() {
  const { user } = useAuth()
  const userId = user?.id
  const location = useLocation()
  useLayoutEffect(() => {
    if (userId) scheduler.beginGeneration()
  }, [location.pathname, location.search, userId])
  useEffect(() => {
    if (!userId) return
    const controller = new AbortController()
    void apiClient
      .get('/client/capabilities', { signal: controller.signal })
      .then(({ data }) => {
        if (!controller.signal.aborted) {
          loadSession.configure(
            data.features?.mediaLoadSessions === true,
            data.thumbnailsMaxSize ?? 400
          )
          loadSession.begin()
        }
      })
      .catch(() => undefined)
    const hide = () => scheduler.end()
    const show = (event: PageTransitionEvent) => {
      if (event.persisted) scheduler.beginGeneration()
    }
    window.addEventListener('pageshow', show)
    window.addEventListener('pagehide', hide)
    return () => {
      controller.abort()
      window.removeEventListener('pagehide', hide)
      window.removeEventListener('pageshow', show)
    }
  }, [userId])
  return (
    <Routes>
      <Route path="/login" element={<Login />} />
      <Route
        path="/"
        element={
          <ProtectedRoute>
            <Layout />
          </ProtectedRoute>
        }
      >
        <Route index element={<Navigate to="/timeline" replace />} />
        <Route path="timeline" element={<Timeline mediaType={null} classification={null} />} />
        <Route
          path="timeline/photos"
          element={<Timeline mediaType="image" classification={null} />}
        />
        <Route
          path="timeline/videos"
          element={<Timeline mediaType="video" classification={null} />}
        />
        <Route
          path="timeline/screenshots"
          element={<Timeline mediaType="image" classification="screenshot" />}
        />
        <Route
          path="timeline/documents"
          element={<Timeline mediaType="image" classification="document" />}
        />
        <Route path="albums" element={<Albums />} />
        <Route path="map" element={<Map />} />
        <Route path="places/:placeId?" element={<Places />} />
        <Route path="faces/:faceGroupId?" element={<Faces />} />
        <Route path="utility" element={<Navigate to="/utility/deduplicate" replace />} />
        <Route path="utility/deduplicate" element={<Deduplicate />} />
        <Route path="settings" element={<Settings />} />
        <Route
          path="admin"
          element={
            <AdminRoute>
              <AdminLayout />
            </AdminRoute>
          }
        >
          <Route index element={<Navigate to="/admin/import" replace />} />
          <Route path="import" element={<AdminImportPage />} />
          <Route path="metadata" element={<AdminMetadataPage />} />
          <Route path="ai" element={<AdminAIPage />} />
          <Route path="users" element={<AdminUsersPage />} />
        </Route>
        <Route path="trash" element={<Trash />} />
      </Route>
    </Routes>
  )
}

export default function App() {
  return (
    <ThemeProvider>
      <AuthProvider>
        <PageErrorBoundary onReload={() => window.location.reload()}>
          <Suspense fallback={<LoadingScreen />}>
            <AppRoutes />
          </Suspense>
        </PageErrorBoundary>
      </AuthProvider>
    </ThemeProvider>
  )
}
