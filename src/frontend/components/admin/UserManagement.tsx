import { useCallback, useEffect, useRef, useState, type RefObject } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { AxiosError } from 'axios'
import { AlertCircle } from 'lucide-react'

import { adminApi } from '../../api/admin'
import type { User } from '../../api/auth'
import { useAuth } from '../../hooks/useAuth'
import Button from '../ui/Button'
import Dialog from '../ui/Dialog'
import { queryKeys } from '../../lib/queryKeys'
import ConfirmationDialog from '../common/ConfirmationDialog'

interface NewUser {
  username: string
  email: string
  password: string
  role: 'admin' | 'user'
}

const EMPTY_USER: NewUser = { username: '', email: '', password: '', role: 'user' }

function validateNewUser(user: NewUser): Record<string, string> {
  const errors: Record<string, string> = {}
  if (!user.username) errors.username = 'Username is required'
  if (!user.email) errors.email = 'Email is required'
  if (!user.password) errors.password = 'Password is required'
  else if (user.password.length < 8) errors.password = 'Password must be at least 8 characters'
  return errors
}

function useManagedUsers(currentUserId: number | undefined) {
  const queryClient = useQueryClient()
  const [busyUserIds, setBusyUserIds] = useState<Set<number>>(new Set())
  const [mutationError, setMutationError] = useState<string | null>(null)
  const usersQuery = useQuery({
    queryKey: queryKeys.admin.users,
    queryFn: adminApi.listUsers,
  })
  const loadUsers = useCallback(async () => {
    setMutationError(null)
    await queryClient.invalidateQueries({ queryKey: queryKeys.admin.users })
  }, [queryClient])

  const updateUser = async (user: User, update: { role?: User['role']; isActive?: boolean }) => {
    if (busyUserIds.has(user.id)) return
    setBusyUserIds((current) => new Set(current).add(user.id))
    try {
      await adminApi.updateUser({ userId: user.id, ...update })
      await loadUsers()
    } catch {
      setMutationError('Could not update the user.')
    } finally {
      setBusyUserIds((current) => {
        const next = new Set(current)
        next.delete(user.id)
        return next
      })
    }
  }

  const toggleActive = async (user: User) => {
    if (user.isReserved || user.id === currentUserId) return
    await updateUser(user, { isActive: !user.isActive })
  }

  const changeRole = async (user: User, role: User['role']) => {
    if (user.id === currentUserId && role === 'user') return
    await updateUser(user, { role })
  }

  const deleteUser = async (user: User) => {
    if (user.isReserved || user.id === currentUserId || busyUserIds.has(user.id)) return
    setBusyUserIds((current) => new Set(current).add(user.id))
    try {
      await adminApi.deleteUser(user.id)
      await loadUsers()
    } catch {
      setMutationError('Could not delete the user.')
    } finally {
      setBusyUserIds((current) => {
        const next = new Set(current)
        next.delete(user.id)
        return next
      })
    }
  }
  return {
    users: usersQuery.data?.users ?? [],
    limits: usersQuery.data,
    isLoading: usersQuery.isLoading,
    busyUserIds,
    actionError: mutationError ?? (usersQuery.isError ? 'Could not load users.' : null),
    loadUsers,
    toggleActive,
    changeRole,
    deleteUser,
  }
}

function UsersTable({
  users,
  currentUserId,
  busyUserIds,
  onToggleActive,
  onChangeRole,
  onDelete,
  onEditLimit,
}: {
  users: User[]
  currentUserId: number | undefined
  busyUserIds: ReadonlySet<number>
  onToggleActive: (user: User) => void
  onChangeRole: (user: User, role: User['role']) => void
  onEditLimit: (user: User) => void
  onDelete: (user: User) => void
}) {
  return (
    <div className="hairline overflow-x-auto rounded-md bg-card">
      <table aria-label="Managed users" className="w-full whitespace-nowrap text-callout">
        <thead className="hairline-b bg-muted/40">
          <tr>
            {['Username', 'Email', 'Role', 'Status', 'Actions'].map((label) => (
              <th
                key={label}
                scope="col"
                className="px-2 py-3 xl:px-4 text-left text-footnote font-semibold text-muted-foreground"
              >
                {label}
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y divide-[hsl(var(--separator)/var(--separator-alpha))]">
          {users.map((user) => {
            const protectedUser = user.isReserved || user.id === currentUserId
            const busy = busyUserIds.has(user.id)
            const concurrencyLabel = `Generation concurrency for ${user.username}`
            const protectedTitle = user.isReserved
              ? 'The reserved admin account cannot be deactivated or deleted'
              : 'The current account cannot be deactivated or deleted'

            return (
              <tr
                key={user.id}
                className="transition-colors duration-quick hover:bg-[hsl(var(--foreground)/var(--glass-pressed-alpha))]"
              >
                <td className="px-2 py-3 xl:px-4 font-medium text-foreground">
                  <span>{user.username}</span>
                  {user.isReserved && (
                    <span className="ml-2 rounded-full bg-secondary px-2 py-0.5 text-caption font-semibold text-secondary-foreground">
                      Reserved
                    </span>
                  )}
                </td>
                <td className="px-2 py-3 xl:px-4 text-muted-foreground">{user.email}</td>
                <td className="px-2 py-3 xl:px-4">
                  <label htmlFor={`role-${user.id}`} className="sr-only">
                    Role for {user.username}
                  </label>
                  <select
                    id={`role-${user.id}`}
                    aria-label={`Role for ${user.username}`}
                    value={user.role}
                    onChange={(event) => onChangeRole(user, event.target.value as User['role'])}
                    disabled={busy || user.id === currentUserId}
                    className="h-9 cursor-pointer rounded-sm bg-secondary px-3 text-callout font-semibold text-secondary-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring disabled:cursor-not-allowed disabled:opacity-40"
                  >
                    <option value="user">User</option>
                    <option value="admin">Admin</option>
                  </select>
                </td>
                <td className="px-2 py-3 xl:px-4">
                  <span
                    className={`rounded-full px-2.5 py-0.5 text-caption font-semibold ${user.isActive ? 'bg-secondary text-foreground' : 'bg-destructive/10 text-destructive'}`}
                  >
                    {user.isActive ? 'Active' : 'Inactive'}
                  </span>
                </td>
                <td className="px-2 py-3 xl:px-4">
                  <div className="flex flex-wrap items-center gap-1">
                    <Button
                      size="sm"
                      variant="plain"
                      aria-label={concurrencyLabel}
                      title={concurrencyLabel}
                      onClick={() => onEditLimit(user)}
                    >
                      Concurrency
                    </Button>
                    <Button
                      size="sm"
                      variant="plain"
                      onClick={() => onToggleActive(user)}
                      disabled={protectedUser || busy}
                      title={protectedUser ? protectedTitle : undefined}
                    >
                      {user.isActive ? 'Deactivate' : 'Activate'}
                    </Button>
                    <Button
                      size="sm"
                      variant="destructive"
                      onClick={() => onDelete(user)}
                      disabled={protectedUser || busy}
                      title={protectedUser ? protectedTitle : undefined}
                    >
                      Delete
                    </Button>
                  </div>
                </td>
              </tr>
            )
          })}
        </tbody>
      </table>
    </div>
  )
}

interface UserFieldProps {
  id: keyof Pick<NewUser, 'username' | 'email' | 'password'>
  type: 'text' | 'email' | 'password'
  label: string
  value: string
  error: string | undefined
  touched: boolean
  inputRef: RefObject<HTMLInputElement> | null
  onChange: (value: string) => void
  onBlur: () => void
}

function UserField({
  id,
  type,
  label,
  value,
  error,
  touched,
  inputRef,
  onChange,
  onBlur,
}: UserFieldProps) {
  const inputId = `new-user-${id}`
  const errorId = `${inputId}-error`
  const invalid = touched && Boolean(error)
  return (
    <div className="space-y-1">
      <label htmlFor={inputId} className="text-sm font-medium text-foreground">
        {label}
      </label>
      <input
        ref={inputRef}
        id={inputId}
        type={type}
        value={value}
        onChange={(event) => onChange(event.target.value)}
        onBlur={onBlur}
        aria-invalid={invalid}
        aria-describedby={invalid ? errorId : undefined}
        autoComplete={type === 'password' ? 'new-password' : undefined}
        className={`w-full rounded-lg border bg-muted/20 px-4 py-2 outline-none transition-all ${invalid ? 'border-destructive focus:border-destructive' : 'border-input focus:border-primary focus:bg-background'}`}
      />
      {invalid && (
        <p id={errorId} className="ml-1 text-xs font-medium text-destructive">
          {error}
        </p>
      )}
    </div>
  )
}

function UserRoleField({
  role,
  onChange,
}: {
  role: NewUser['role']
  onChange: (role: NewUser['role']) => void
}) {
  return (
    <div className="space-y-1">
      <label htmlFor="new-user-role" className="text-sm font-medium text-foreground">
        Role
      </label>
      <select
        id="new-user-role"
        value={role}
        onChange={(event) => onChange(event.target.value as NewUser['role'])}
        className="w-full rounded-lg border border-input bg-muted/20 px-4 py-2 outline-none transition-all focus:border-primary focus:bg-background"
      >
        <option value="user">User</option>
        <option value="admin">Admin</option>
      </select>
    </div>
  )
}

function CreateUserActions({
  isValid,
  onCancel,
  onCreate,
}: {
  isValid: boolean
  onCancel: () => void
  onCreate: () => void
}) {
  return (
    <div className="mt-6 flex justify-end gap-2">
      <Button variant="plain" onClick={onCancel}>
        Cancel
      </Button>
      <Button variant="filled" onClick={onCreate} disabled={!isValid}>
        Create User
      </Button>
    </div>
  )
}

function CreateUserModal({
  onClose,
  onCreated,
}: {
  onClose: () => void
  onCreated: () => Promise<void>
}) {
  const [user, setUser] = useState<NewUser>(EMPTY_USER)
  const [touched, setTouched] = useState<Record<string, boolean>>({})
  const [serverError, setServerError] = useState<string | null>(null)
  const usernameInputRef = useRef<HTMLInputElement>(null)
  const errors = validateNewUser(user)
  const isValid = Object.keys(errors).length === 0

  useEffect(() => {
    usernameInputRef.current?.focus()
  }, [])

  const createUser = async () => {
    setTouched({ username: true, email: true, password: true })
    if (!isValid) return
    try {
      await adminApi.createUser(user)
      await onCreated()
      onClose()
    } catch (error) {
      const detail = error instanceof AxiosError ? error.response?.data?.detail : null
      setServerError(detail || (error instanceof Error ? error.message : 'Failed to create user'))
    }
  }

  return (
    <Dialog title="Add User" onClose={onClose}>
      {serverError && (
        <div
          role="alert"
          className="mb-4 flex items-center gap-2 rounded-md border border-destructive/20 bg-destructive/10 p-3 text-callout text-destructive"
        >
          <AlertCircle className="h-4 w-4 shrink-0" />
          {serverError}
        </div>
      )}
      <div className="space-y-4">
        <UserField
          id="username"
          type="text"
          label="Username"
          value={user.username}
          error={errors.username}
          touched={Boolean(touched.username)}
          inputRef={usernameInputRef}
          onChange={(username) => setUser({ ...user, username })}
          onBlur={() => setTouched({ ...touched, username: true })}
        />
        <UserField
          id="email"
          type="email"
          label="Email"
          value={user.email}
          error={errors.email}
          touched={Boolean(touched.email)}
          inputRef={null}
          onChange={(email) => setUser({ ...user, email })}
          onBlur={() => setTouched({ ...touched, email: true })}
        />
        <UserField
          id="password"
          type="password"
          label="Password"
          value={user.password}
          error={errors.password}
          touched={Boolean(touched.password)}
          inputRef={null}
          onChange={(password) => setUser({ ...user, password })}
          onBlur={() => setTouched({ ...touched, password: true })}
        />
        <UserRoleField role={user.role} onChange={(role) => setUser({ ...user, role })} />
      </div>
      <CreateUserActions isValid={isValid} onCancel={onClose} onCreate={() => void createUser()} />
    </Dialog>
  )
}

function ConcurrencyDialog({
  user,
  maximum,
  defaultValue,
  close,
  saved,
}: {
  user: User
  maximum: number
  defaultValue: number
  close: () => void
  saved: () => Promise<void>
}) {
  const [value, setValue] = useState(user.generationConcurrency?.toString() ?? '')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const save = async (n: number | null) => {
    setBusy(true)
    try {
      await adminApi.setGenerationConcurrency(user.id, n)
      await saved()
      close()
    } catch (e) {
      setError(
        e instanceof AxiosError
          ? (e.response?.data?.detail ?? e.message)
          : 'Could not save generation concurrency.'
      )
    } finally {
      setBusy(false)
    }
  }
  return (
    <Dialog
      title={`Generation concurrency for ${user.username}`}
      onClose={close}
      closeDisabled={busy}
    >
      <form
        onSubmit={(event) => {
          event.preventDefault()
          void save(value === '' ? null : Number(value))
        }}
      >
        <label>
          Generation concurrency
          <input
            type="number"
            min={1}
            max={maximum}
            step={1}
            value={value}
            placeholder={`Default (${defaultValue})`}
            onChange={(event) => setValue(event.target.value)}
          />
        </label>
        {error && <p role="alert">{error}</p>}
        <button type="button" disabled={busy} onClick={() => void save(null)}>
          Use default
        </button>
        <button disabled={busy}>Save</button>
      </form>
    </Dialog>
  )
}

export default function UserManagement() {
  const { user: currentUser } = useAuth()
  const managedUsers = useManagedUsers(currentUser?.id)
  const [showCreateModal, setShowCreateModal] = useState(false)
  const [editLimit, setEditLimit] = useState<User | null>(null)
  const [pendingDeleteUser, setPendingDeleteUser] = useState<User | null>(null)
  if (managedUsers.isLoading) return <div className="text-muted-foreground">Loading users...</div>
  return (
    <div>
      <div className="mb-6 flex items-center justify-between">
        <h3 className="text-headline text-foreground">Users</h3>
        <Button variant="filled" onClick={() => setShowCreateModal(true)}>
          Add User
        </Button>
      </div>
      {managedUsers.actionError && (
        <p role="alert" className="mb-4 text-sm text-destructive">
          {managedUsers.actionError}
        </p>
      )}
      <UsersTable
        users={managedUsers.users}
        currentUserId={currentUser?.id}
        busyUserIds={managedUsers.busyUserIds}
        onToggleActive={(user) => void managedUsers.toggleActive(user)}
        onChangeRole={(user, role) => void managedUsers.changeRole(user, role)}
        onEditLimit={setEditLimit}
        onDelete={setPendingDeleteUser}
      />
      {editLimit && managedUsers.limits && (
        <ConcurrencyDialog
          user={editLimit}
          maximum={managedUsers.limits.generationConcurrencyMaximum}
          defaultValue={managedUsers.limits.generationConcurrencyDefault}
          close={() => setEditLimit(null)}
          saved={managedUsers.loadUsers}
        />
      )}
      {showCreateModal && (
        <CreateUserModal
          onClose={() => setShowCreateModal(false)}
          onCreated={managedUsers.loadUsers}
        />
      )}
      {pendingDeleteUser && (
        <ConfirmationDialog
          title={`Delete ${pendingDeleteUser.username}?`}
          description="This permanently removes the user account and cannot be undone."
          confirmLabel="Delete user"
          isProcessing={managedUsers.busyUserIds.has(pendingDeleteUser.id)}
          destructive
          onConfirm={() => {
            void managedUsers
              .deleteUser(pendingDeleteUser)
              .finally(() => setPendingDeleteUser(null))
          }}
          onCancel={() => setPendingDeleteUser(null)}
        />
      )}
    </div>
  )
}
