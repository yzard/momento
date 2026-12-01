import { useEffect, useRef, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { importApi, type ImportStatus } from '../../api/import'
import { usePollingStatus } from '../../hooks/usePollingStatus'
import { queryKeys } from '../../lib/queryKeys'
import Button from '../ui/Button'
import { AdminFailureLog, AdminStatusMetrics } from './AdminComponents'

function importButtonLabel(isRunning: boolean, isTriggering: boolean): string {
  if (isRunning) return 'Importing...'
  if (isTriggering) return 'Starting...'
  return 'Start import'
}

function ImportProgress({ status }: { status: ImportStatus }) {
  const isRunning = status.status === 'running'
  const hasFiles = status.totalFiles > 0
  const progress = hasFiles ? Math.round((status.processedFiles / status.totalFiles) * 100) : 0

  if (!isRunning || !hasFiles) return null

  return (
    <div className="mt-5" aria-live="polite">
      <div className="mb-3 flex justify-end text-sm">
        <span className="font-mono text-muted-foreground">
          {status.processedFiles} / {status.totalFiles} files
        </span>
      </div>
      <div className="h-2 w-full overflow-hidden rounded-full bg-muted/50">
        <div
          role="progressbar"
          aria-label="Import progress"
          aria-valuemin={0}
          aria-valuemax={100}
          aria-valuenow={progress}
          className="h-2 rounded-full bg-primary transition-[width] duration-300 motion-reduce:transition-none"
          style={{ width: `${progress}%` }}
        />
      </div>
    </div>
  )
}

export default function ImportPanel() {
  const [isTriggering, setIsTriggering] = useState(false)
  const { status, errorMessage, setErrorMessage, refresh } = usePollingStatus<ImportStatus>(
    queryKeys.admin.importStatus,
    importApi.getStatus,
    'Could not load import status.',
    2000
  )

  const handleTriggerImport = async () => {
    setIsTriggering(true)
    try {
      await importApi.triggerLocal()
      await refresh()
    } catch {
      setErrorMessage('Could not start import. An import may already be running.')
    } finally {
      setIsTriggering(false)
    }
  }

  const isRunning = status?.status === 'running'
  const queryClient = useQueryClient()
  const previousImports = useRef(status?.successfulImports)
  useEffect(() => {
    if (
      status &&
      previousImports.current !== undefined &&
      status.successfulImports !== previousImports.current
    ) {
      void queryClient.invalidateQueries({ queryKey: queryKeys.mapVersion })
    }
    previousImports.current = status?.successfulImports
  }, [status, queryClient])
  const metrics = [
    { label: 'Status', value: status?.status ?? null },
    { label: 'Imported', value: status?.successfulImports ?? null },
    {
      label: 'Failed',
      value: status?.failedImports ?? null,
      emphasis: Boolean(status?.failedImports),
    },
    { label: 'Total Media', value: status?.totalMedia ?? null },
  ]

  return (
    <div>
      <AdminStatusMetrics metrics={metrics} />
      {status && <ImportProgress status={status} />}
      <Button
        variant="filled"
        onClick={handleTriggerImport}
        disabled={isTriggering || isRunning}
        loading={isTriggering || isRunning}
        className="mt-6 w-full sm:w-auto"
      >
        {importButtonLabel(isRunning, isTriggering)}
      </Button>

      {errorMessage && (
        <p role="alert" className="mt-4 text-callout text-destructive">
          {errorMessage}
        </p>
      )}
      <AdminFailureLog title="Import failure log" entries={status?.errors ?? []} />
    </div>
  )
}
