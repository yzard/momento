import { Outlet } from 'react-router-dom'
import { useState } from 'react'
import Header from './Header'
import Sidebar from './Sidebar'

export default function Layout() {
  const [isSidebarCollapsed, setIsSidebarCollapsed] = useState(true)
  const [isMobileSidebarOpen, setIsMobileSidebarOpen] = useState(false)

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
        toggleCollapse={() => setIsSidebarCollapsed(!isSidebarCollapsed)}
        onNavigate={() => setIsMobileSidebarOpen(false)}
      />
      <div className="flex flex-col flex-1 min-w-0 relative bg-background">
        <Header onMenuClick={() => setIsMobileSidebarOpen(true)} />
        <main id="app-main" className="relative z-content flex flex-1 flex-col overflow-hidden">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
