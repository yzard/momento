import { usePullRefresh } from './usePullRefresh'
import { Outlet } from 'react-router-dom'
import { useState } from 'react'
import Header from './Header'
import Sidebar from './Sidebar'

const sidebarPreference = 'momento.sidebarCollapsed'

function storedSidebarCollapsed() {
  try {
    return localStorage.getItem(sidebarPreference) !== 'false'
  } catch {
    return true
  }
}

export default function Layout() {
  const pull = usePullRefresh()
  const [isSidebarCollapsed, setIsSidebarCollapsed] = useState(storedSidebarCollapsed)
  const [isMobileSidebarOpen, setIsMobileSidebarOpen] = useState(false)

  function toggleSidebar() {
    const collapsed = !isSidebarCollapsed
    setIsSidebarCollapsed(collapsed)
    try {
      localStorage.setItem(sidebarPreference, String(collapsed))
    } catch {
      // The sidebar still works when the browser blocks storage.
    }
  }

  return (
    <div className="flex h-screen bg-background text-foreground overflow-hidden font-sans selection:bg-primary/20 selection:text-foreground">
      {isMobileSidebarOpen && (
        <button
          type="button"
          aria-label="Close navigation"
          className="fixed inset-0 z-nav-scrim bg-[hsl(0_0%_0%/var(--scrim-modal-alpha))] md:hidden"
          onClick={() => setIsMobileSidebarOpen(false)}
        />
      )}
      <Sidebar
        isCollapsed={isMobileSidebarOpen ? false : isSidebarCollapsed}
        isMobileOpen={isMobileSidebarOpen}
        toggleCollapse={toggleSidebar}
        onNavigate={() => setIsMobileSidebarOpen(false)}
      />
      <div className="flex flex-col flex-1 min-w-0 relative bg-background">
        <Header onMenuClick={() => setIsMobileSidebarOpen(true)} />
        <main
          {...pull.handlers}
          id="app-main"
          className="relative z-content flex flex-1 flex-col overflow-hidden"
        >
          {pull.status && (
            <div
              role="status"
              className="pointer-events-none absolute top-16 left-1/2 z-viewer-chrome -translate-x-1/2 rounded-full bg-background px-4 py-2 shadow"
            >
              {pull.status}
            </div>
          )}
          <Outlet />
        </main>
      </div>
    </div>
  )
}
