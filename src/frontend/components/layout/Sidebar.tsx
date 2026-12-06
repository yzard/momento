import BrandMark from '../common/BrandMark'
import { NavLink, useLocation } from 'react-router-dom'
import { useState } from 'react'
import {
  Camera,
  Bot,
  ChevronLeft,
  ChevronRight,
  Database,
  FileText,
  Folder,
  LogOut,
  UsersRound,
  Image as ImageIcon,
  Map as MapIcon,
  MapPinned,
  ScanText,
  ScanSearch,
  Trash2,
  UserCog,
  Video,
  Wrench,
  type LucideIcon,
} from 'lucide-react'
import { cn } from '../../lib/utils'
import { MOMENTO_VERSION } from '../../lib/version'
import { useAuth } from '../../hooks/useAuth'
import GlassSurface from '../ui/GlassSurface'
import AndroidAppDownloadLink from './AndroidAppDownloadLink'

interface NavItem {
  to: string
  label: string
  icon: LucideIcon
  children?: NavItem[]
}

const navItems: NavItem[] = [
  {
    to: '/timeline',
    label: 'Timeline',
    icon: Camera,
    children: [
      { to: '/timeline/photos', label: 'Photos', icon: ImageIcon },
      { to: '/timeline/videos', label: 'Videos', icon: Video },
      { to: '/timeline/screenshots', label: 'Screenshot', icon: ScanSearch },
      { to: '/timeline/documents', label: 'Document', icon: ScanText },
    ],
  },
  { to: '/albums', label: 'Albums', icon: Folder },
  { to: '/map', label: 'Map', icon: MapIcon },
  { to: '/places', label: 'Places', icon: MapPinned },
  { to: '/faces', label: 'Faces', icon: UsersRound },
  {
    to: '/utility',
    label: 'Utility',
    icon: Wrench,
    children: [{ to: '/utility/deduplicate', label: 'Deduplicate', icon: ScanSearch }],
  },
  { to: '/trash', label: 'Trash', icon: Trash2 },
]

const adminNavItem: NavItem = {
  to: '/admin',
  label: 'Admin',
  icon: UserCog,
  children: [
    { to: '/admin/import', label: 'Import', icon: Database },
    { to: '/admin/metadata', label: 'Metadata', icon: FileText },
    { to: '/admin/ai', label: 'AI', icon: Bot },
    { to: '/admin/users', label: 'User Management', icon: UsersRound },
  ],
}

interface SidebarProps {
  isCollapsed: boolean
  isMobileOpen: boolean
  toggleCollapse: () => void
  onNavigate: () => void
}

interface NavSectionProps {
  item: NavItem
  isCollapsed: boolean
  childPlacement: 'before' | 'after'
  onNavigate: () => void
}

function NavArrow({ direction }: { direction: 'right' | 'down' }) {
  return (
    <ChevronRight
      aria-hidden="true"
      data-nav-arrow={direction}
      className={cn(
        'h-4 w-4 transition-transform duration-200 motion-reduce:transition-none',
        direction === 'down' && 'rotate-90'
      )}
    />
  )
}

function PrimaryNavLink({
  item,
  isCollapsed,
  search,
  showLeafArrow,
  onNavigate,
}: Omit<NavSectionProps, 'childPlacement'> & { search: string; showLeafArrow: boolean }) {
  return (
    <NavLink
      to={`${item.to}${search}`}
      onClick={onNavigate}
      aria-label={isCollapsed ? item.label : undefined}
      title={isCollapsed ? item.label : undefined}
      className={({ isActive }) =>
        cn(
          'press group flex flex-1 rounded-sm font-medium transition-colors duration-quick',
          isCollapsed
            ? 'items-center justify-center px-1 py-3'
            : 'flex-row items-center gap-3.5 px-3.5 py-2.5 text-callout font-medium',
          isActive
            ? 'bg-[hsl(var(--foreground)/var(--glass-pressed-alpha))] text-foreground'
            : 'text-muted-foreground hover:bg-[hsl(var(--foreground)/var(--glass-pressed-alpha))] hover:text-foreground'
        )
      }
    >
      {({ isActive }) => (
        <>
          <item.icon
            aria-hidden="true"
            className={cn(
              'transition-colors duration-quick',
              isCollapsed ? 'h-5 w-5' : 'h-5 w-5',
              isActive ? 'text-foreground' : 'text-muted-foreground group-hover:text-foreground'
            )}
            strokeWidth={1.75}
          />
          {!isCollapsed && <span className="whitespace-nowrap">{item.label}</span>}
          {showLeafArrow && (
            <span
              aria-hidden="true"
              className="ml-auto flex h-5 w-6 shrink-0 items-center justify-center"
            >
              <NavArrow direction="right" />
            </span>
          )}
        </>
      )}
    </NavLink>
  )
}

function ChildNavLinks({
  children,
  expanded,
  isCollapsed,
  placement,
  search,
  onNavigate,
}: {
  children: NavItem[] | undefined
  expanded: boolean
  isCollapsed: boolean
  placement: 'before' | 'after'
  search: string
  onNavigate: () => void
}) {
  if (!children || !expanded) return null

  return (
    <div
      className={cn(
        'space-y-0.5',
        placement === 'before' ? 'mb-1' : 'mt-1',
        !isCollapsed && 'ml-4'
      )}
    >
      {children.map((child) => (
        <NavLink
          key={child.to}
          to={`${child.to}${search}`}
          onClick={onNavigate}
          title={child.label}
          className={({ isActive }) =>
            cn(
              'press group flex items-center rounded-sm transition-colors duration-quick',
              isCollapsed ? 'justify-center p-2' : 'gap-3 px-3.5 py-2 text-callout font-medium',
              isActive
                ? 'bg-[hsl(var(--foreground)/var(--glass-pressed-alpha))] text-foreground'
                : 'text-muted-foreground hover:bg-[hsl(var(--foreground)/var(--glass-pressed-alpha))] hover:text-foreground'
            )
          }
        >
          {({ isActive }) => (
            <>
              <child.icon
                className={cn(
                  'h-4 w-4',
                  isActive ? 'text-foreground' : 'text-muted-foreground group-hover:text-foreground'
                )}
              />
              {!isCollapsed && <span>{child.label}</span>}
            </>
          )}
        </NavLink>
      ))}
    </div>
  )
}

function NavSection({ item, isCollapsed, childPlacement, onNavigate }: NavSectionProps) {
  const location = useLocation()
  const [expandedOverride, setExpandedOverride] = useState<boolean | null>(null)
  const isFocused = location.pathname === item.to || location.pathname.startsWith(`${item.to}/`)
  const hasChildren = Boolean(item.children?.length)
  const isExpanded = hasChildren && (expandedOverride ?? isFocused)
  const search = item.to.startsWith('/timeline') ? location.search : ''
  const childLinks = (
    <ChildNavLinks
      children={item.children}
      expanded={isExpanded}
      isCollapsed={isCollapsed}
      placement={childPlacement}
      search={search}
      onNavigate={onNavigate}
    />
  )

  return (
    <div>
      {childPlacement === 'before' && childLinks}
      <div className="flex items-center">
        <PrimaryNavLink
          item={item}
          showLeafArrow={!hasChildren && !isCollapsed}
          isCollapsed={isCollapsed}
          search={search}
          onNavigate={onNavigate}
        />
        {hasChildren && (
          <button
            type="button"
            aria-label={`${isExpanded ? 'Collapse' : 'Expand'} ${item.label}`}
            aria-expanded={isExpanded}
            onClick={() => setExpandedOverride(!isExpanded)}
            className={cn(
              'inline-flex shrink-0 items-center justify-center rounded-md text-muted-foreground transition-colors duration-200 hover:bg-muted/50 hover:text-foreground',
              isCollapsed ? 'h-11 w-8' : 'mr-1 h-11 w-11'
            )}
          >
            <NavArrow direction={isExpanded ? 'down' : 'right'} />
          </button>
        )}
      </div>
      {childPlacement === 'after' && childLinks}
    </div>
  )
}

function SidebarCollapseButton({
  isCollapsed,
  onClick,
}: {
  isCollapsed: boolean
  onClick: () => void
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      className="rounded-lg p-2 text-muted-foreground transition-colors hover:bg-muted/50 hover:text-foreground"
      aria-label={isCollapsed ? 'Expand Sidebar' : 'Collapse Sidebar'}
    >
      {isCollapsed ? <ChevronRight className="h-5 w-5" /> : <ChevronLeft className="h-5 w-5" />}
    </button>
  )
}

function SidebarAccountControls({
  isCollapsed,
  onNavigate,
}: Pick<SidebarProps, 'isCollapsed' | 'onNavigate'>) {
  const { user, logout } = useAuth()

  return (
    <div className={cn('flex items-center', isCollapsed ? 'justify-center' : 'gap-2')}>
      <NavLink
        to="/settings"
        onClick={onNavigate}
        aria-label="Open account settings"
        title={user?.username ?? 'Account'}
        className={cn(
          'flex items-center rounded-lg text-foreground transition-colors duration-200 hover:bg-muted/50',
          isCollapsed ? 'justify-center p-1' : 'min-w-0 flex-1 gap-3 p-1.5'
        )}
      >
        <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-primary text-sm font-bold text-primary-foreground">
          {user?.username?.[0]?.toUpperCase()}
        </span>
        {!isCollapsed && <span className="truncate text-sm font-medium">{user?.username}</span>}
      </NavLink>
      {!isCollapsed && (
        <button
          type="button"
          onClick={logout}
          aria-label="Logout"
          title="Logout"
          className="cursor-pointer rounded-lg p-2 text-muted-foreground transition-colors duration-200 hover:bg-destructive/10 hover:text-destructive"
        >
          <LogOut className="h-5 w-5" strokeWidth={2} />
        </button>
      )}
    </div>
  )
}

function SidebarFooter({
  isCollapsed,
  toggleCollapse,
  onNavigate,
}: Pick<SidebarProps, 'isCollapsed' | 'toggleCollapse' | 'onNavigate'>) {
  return (
    <div
      className={cn(
        'hairline-t max-h-[60vh] overflow-y-auto border-t',
        isCollapsed ? 'flex flex-col items-center gap-3 p-3' : 'space-y-3 p-5'
      )}
    >
      <AndroidAppDownloadLink compact={isCollapsed} />
      <SidebarAccountControls isCollapsed={isCollapsed} onNavigate={onNavigate} />
      <div
        className={cn(
          'items-center',
          isCollapsed ? 'flex justify-center' : 'flex items-center justify-between px-1'
        )}
      >
        {!isCollapsed && (
          <p className="text-caption tabular-nums text-muted-foreground">v{MOMENTO_VERSION}</p>
        )}
        <SidebarCollapseButton isCollapsed={isCollapsed} onClick={toggleCollapse} />
      </div>
    </div>
  )
}

export default function Sidebar({
  isCollapsed,
  isMobileOpen,
  toggleCollapse,
  onNavigate,
}: SidebarProps) {
  const { user } = useAuth()

  const sidebarContent = (
    <>
      <div
        className={cn(
          'flex items-center gap-3',
          isCollapsed ? 'justify-center p-4 py-6' : 'p-6 pb-8'
        )}
      >
        <BrandMark className="h-9 w-9 shrink-0" alt={isCollapsed ? 'Momento' : ''} />
        {!isCollapsed && <h2 className="animate-fade-in text-title3 text-foreground">Momento</h2>}
      </div>

      <nav
        className={cn('flex flex-1 flex-col overflow-y-auto pb-2', isCollapsed ? 'px-2' : 'px-4')}
      >
        <div className="space-y-1">
          {navItems.map((item) => (
            <NavSection
              key={item.to}
              item={item}
              isCollapsed={isCollapsed}
              childPlacement="after"
              onNavigate={onNavigate}
            />
          ))}
        </div>
        {user?.role === 'admin' && (
          <div className="mt-auto pt-4" data-navigation-anchor="bottom">
            <NavSection
              item={adminNavItem}
              isCollapsed={isCollapsed}
              childPlacement="before"
              onNavigate={onNavigate}
            />
          </div>
        )}
      </nav>

      <SidebarFooter
        isCollapsed={isCollapsed}
        toggleCollapse={toggleCollapse}
        onNavigate={onNavigate}
      />
    </>
  )

  const sharedClasses = cn(
    'fixed inset-y-0 left-0 z-nav flex h-full w-72 flex-col transition-transform duration-sheet ease-sheet motion-reduce:transition-none md:relative md:z-nav md:translate-x-0',
    isMobileOpen ? 'translate-x-0' : '-translate-x-full',
    isCollapsed ? 'md:w-20' : 'md:w-72'
  )

  if (isMobileOpen) {
    return (
      <GlassSurface
        as="aside"
        material="thick"
        className={cn(sharedClasses, 'shadow-float md:bg-sidebar md:shadow-none')}
      >
        {sidebarContent}
      </GlassSurface>
    )
  }

  return <aside className={cn(sharedClasses, 'hairline-r bg-sidebar')}>{sidebarContent}</aside>
}
