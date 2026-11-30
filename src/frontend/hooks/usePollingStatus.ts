import { useCallback, useState } from 'react'
import { useQuery, useQueryClient, type QueryKey } from '@tanstack/react-query'

export function usePollingStatus<T>(
  queryKey: QueryKey,
  load: () => Promise<T>,
  loadErrorMessage: string,
  intervalMilliseconds: number
) {
  const queryClient = useQueryClient()
  const [actionError, setActionError] = useState<string | null>(null)
  const query = useQuery({
    queryKey,
    queryFn: load,
    refetchInterval: intervalMilliseconds,
  })

  const refresh = useCallback(async () => {
    setActionError(null)
    await queryClient.cancelQueries({ queryKey })
    await query.refetch()
  }, [query, queryClient, queryKey])

  const errorMessage = actionError ?? (query.isError ? loadErrorMessage : null)

  return {
    status: query.data ?? null,
    errorMessage,
    setErrorMessage: setActionError,
    refresh,
  }
}
