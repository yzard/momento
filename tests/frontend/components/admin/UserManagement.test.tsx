import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const mocks = vi.hoisted(() => ({
  listUsers: vi.fn(),
  createUser: vi.fn(),
  setGenerationConcurrency: vi.fn(),
  updateUser: vi.fn(),
  deleteUser: vi.fn(),
}))

vi.mock('../../../../src/frontend/api/admin', () => ({ adminApi: mocks }))
vi.mock('../../../../src/frontend/hooks/useAuth', () => ({
  useAuth: () => ({ user: { id: 1, username: 'manager', role: 'admin' } }),
}))

import UserManagement from '../../../../src/frontend/components/admin/UserManagement'

function renderUserManagement() {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })
  return render(
    <QueryClientProvider client={queryClient}>
      <UserManagement />
    </QueryClientProvider>
  )
}

describe('UserManagement', () => {
  beforeEach(() => {
    for (const mock of Object.values(mocks)) mock.mockReset()
    mocks.listUsers.mockResolvedValue({
      generationConcurrencyDefault: 2,
      generationConcurrencyMaximum: 8,
      users: [],
    })
  })

  afterEach(cleanup)

  it('opens an accessible user dialog with labelled form controls', async () => {
    renderUserManagement()
    await userEvent.click(await screen.findByRole('button', { name: 'Add User' }))

    expect(screen.getByRole('dialog', { name: 'Add User' })).toBeTruthy()
    expect(screen.getByLabelText('Username')).toBeTruthy()
    expect(screen.getByLabelText('Email')).toBeTruthy()
    expect(screen.getByLabelText('Password')).toBeTruthy()
    expect(screen.getByLabelText('Role')).toBeTruthy()
  })

  it('closes the dialog with Escape', async () => {
    renderUserManagement()
    await userEvent.click(await screen.findByRole('button', { name: 'Add User' }))
    await userEvent.keyboard('{Escape}')

    expect(screen.queryByRole('dialog')).toBeNull()
  })

  it('sends the user ID in the update request body', async () => {
    mocks.listUsers.mockResolvedValue({
      generationConcurrencyDefault: 2,
      generationConcurrencyMaximum: 8,
      users: [
        {
          id: 7,
          username: 'member',
          email: 'member@example.com',
          role: 'user',
          isReserved: false,
          mustChangePassword: false,
          isActive: true,
          createdAt: '2024-01-01T00:00:00Z',
        },
      ],
    })
    mocks.updateUser.mockResolvedValue(undefined)
    renderUserManagement()

    await userEvent.click(await screen.findByRole('button', { name: 'Deactivate' }))

    expect(mocks.updateUser).toHaveBeenCalledWith({
      userId: 7,
      isActive: false,
    })
  })

  it('shows the default, saves a limit, displays a server rejection and clears the override', async () => {
    mocks.listUsers.mockResolvedValue({
      generationConcurrencyDefault: 2,
      generationConcurrencyMaximum: 8,
      users: [
        {
          id: 7,
          username: 'member',
          role: 'user',
          isActive: true,
          email: 'member@example.com',
          createdAt: '2024-01-01',
        },
      ],
    })
    renderUserManagement()
    const edit = () =>
      screen
        .findByRole('button', { name: 'Generation concurrency for member' })
        .then((b) => userEvent.click(b))
    await edit()
    const input = screen.getByPlaceholderText('Default (2)')
    await userEvent.type(input, '4')
    const { AxiosError } = await import('axios')
    const rejection = new AxiosError('Bad request')
    Object.assign(rejection, { response: { status: 400, data: { detail: 'Limit above maximum' } } })
    mocks.setGenerationConcurrency.mockRejectedValueOnce(rejection)
    await userEvent.click(screen.getByRole('button', { name: 'Save' }))
    expect((await screen.findByRole('alert')).textContent).toBe('Limit above maximum')
    await userEvent.click(screen.getByRole('button', { name: 'Save' }))
    expect(mocks.setGenerationConcurrency).toHaveBeenCalledWith(7, 4)
    await edit()
    await userEvent.click(screen.getByRole('button', { name: 'Use default' }))
    expect(mocks.setGenerationConcurrency).toHaveBeenCalledWith(7, null)
  })

  it('requires explicit confirmation before deleting a user', async () => {
    mocks.listUsers.mockResolvedValue({
      generationConcurrencyDefault: 2,
      generationConcurrencyMaximum: 8,
      users: [
        {
          id: 7,
          username: 'member',
          email: 'member@example.com',
          role: 'user',
          isReserved: false,
          mustChangePassword: false,
          isActive: true,
          createdAt: '2024-01-01T00:00:00Z',
        },
      ],
    })
    mocks.deleteUser.mockResolvedValue(undefined)
    renderUserManagement()

    await userEvent.click(await screen.findByRole('button', { name: 'Delete' }))
    expect(mocks.deleteUser).not.toHaveBeenCalled()
    await userEvent.click(screen.getByRole('button', { name: 'Delete user' }))

    expect(mocks.deleteUser).toHaveBeenCalledWith(7)
  })

  it('renders one table row per user and protects the reserved admin actions', async () => {
    mocks.listUsers.mockResolvedValue({
      generationConcurrencyDefault: 2,
      generationConcurrencyMaximum: 8,
      users: [
        {
          id: 2,
          username: 'admin',
          email: 'admin@example.com',
          role: 'admin',
          isReserved: true,
          mustChangePassword: false,
          isActive: true,
          createdAt: '2024-01-01T00:00:00Z',
        },
        {
          id: 7,
          username: 'member',
          email: 'member@example.com',
          role: 'user',
          isReserved: false,
          mustChangePassword: false,
          isActive: true,
          createdAt: '2024-01-01T00:00:00Z',
        },
      ],
    })
    renderUserManagement()

    const table = await screen.findByRole('table', { name: 'Managed users' })
    expect(within(table).getAllByRole('row')).toHaveLength(3)
    expect(
      within(table)
        .getAllByRole('columnheader')
        .map((header) => header.textContent)
    ).toEqual(['Username', 'Email', 'Role', 'Status', 'Actions'])
    const adminRow = within(table).getByRole('row', { name: /admin@example\.com/ })
    const cells = within(adminRow).getAllByRole('cell')
    expect(cells).toHaveLength(5)
    expect(within(cells[0]).getByText('admin')).toBeTruthy()
    expect(within(cells[0]).getByText('Reserved')).toBeTruthy()
    const actions = within(cells[4])
    expect(actions.getByRole('button', { name: 'Generation concurrency for admin' })).toBeTruthy()
    expect(actions.getByRole('button', { name: 'Deactivate' }).hasAttribute('disabled')).toBe(true)
    expect(actions.getByRole('button', { name: 'Delete' }).hasAttribute('disabled')).toBe(true)

    const member = within(within(table).getByRole('row', { name: /member@example\.com/ }))
    expect(member.getByRole('button', { name: 'Deactivate' }).hasAttribute('disabled')).toBe(false)
    expect(member.getByRole('button', { name: 'Delete' }).hasAttribute('disabled')).toBe(false)
  })

  it('updates an existing user role from the same table', async () => {
    mocks.listUsers.mockResolvedValue({
      generationConcurrencyDefault: 2,
      generationConcurrencyMaximum: 8,
      users: [
        {
          id: 7,
          username: 'member',
          email: 'member@example.com',
          role: 'user',
          isReserved: false,
          mustChangePassword: false,
          isActive: true,
          createdAt: '2024-01-01T00:00:00Z',
        },
      ],
    })
    mocks.updateUser.mockResolvedValue(undefined)
    renderUserManagement()

    await userEvent.selectOptions(await screen.findByLabelText('Role for member'), 'admin')
    expect(mocks.updateUser).toHaveBeenCalledWith({ userId: 7, role: 'admin' })
  })
})
