import { useState } from 'react'
import { RefreshCw } from 'lucide-react'

import { metadataApi, type MetadataStatus } from '../../api/metadata'
import { usePollingStatus } from '../../hooks/usePollingStatus'
import { queryKeys } from '../../lib/queryKeys'
import ConfirmationDialog from '../common/ConfirmationDialog'
import Button from '../ui/Button'
import { AdminFailureLog, AdminStatusMetrics } from './AdminComponents'

type MetadataAction = 'generate' | 'cancel' | 'clean'

function isMetadataGenerationActive(status: MetadataStatus | null): boolean {
  return status?.status === 'queued' || status?.status === 'processing'
}

export default function MetadataPanel() {
  const [busyAction, setBusyAction] = useState<MetadataAction | null>(null)
  const [pendingClean, setPendingClean] = useState(false)
  const { status, errorMessage, setErrorMessage, refresh } = usePollingStatus<MetadataStatus>(
    queryKeys.admin.metadataStatus,
    metadataApi.getStatus,
    'Could not load metadata status.',
    2000
  )

  const runAction = async (actionName: MetadataAction, action: () => Promise<unknown>) => {
    setBusyAction(actionName)
    try {
      await action()
      await refresh()
    } catch {
      setErrorMessage('Could not complete the metadata action.')
    } finally {
      setBusyAction(null)
    }
  }

  const generationIsActive = isMetadataGenerationActive(status)
  const cancellationIsSettling = status?.status === 'cancelling'
  const cleaningIsActive = status?.status === 'cleaning'
  const primaryAction: MetadataAction = generationIsActive ? 'cancel' : 'generate'
  const primaryLabel = cancellationIsSettling
    ? 'Cancelling…'
    : generationIsActive
      ? 'Cancel'
      : 'Generate'

  return (
    <div>
      <AdminStatusMetrics
        metrics={[
          { label: 'Queued', value: status?.queuedJobs ?? null },
          {
            label: 'Waiting for Journal rollback (queued)',
            value: status?.waitingForRollbackJobs ?? null,
          },
          { label: 'Processing', value: status?.processingJobs ?? null },
          { label: 'Completed', value: status?.completedJobs ?? null },
          {
            label: 'Failed',
            value: status?.failedJobs ?? null,
            emphasis: Boolean(status?.failedJobs),
          },
        ]}
      />
      <div className="mt-6 flex flex-col gap-3 sm:flex-row">
        <Button
          variant={generationIsActive ? 'destructive' : 'filled'}
          icon={<RefreshCw className="h-4 w-4" />}
          loading={busyAction === primaryAction}
          onClick={() =>
            void runAction(
              primaryAction,
              generationIsActive ? metadataApi.cancel : metadataApi.generate
            )
          }
          disabled={busyAction !== null || cancellationIsSettling || cleaningIsActive}
          className="w-full sm:w-auto"
        >
          {primaryLabel}
        </Button>
        <Button
          variant="destructive"
          onClick={() => setPendingClean(true)}
          disabled={
            busyAction !== null || generationIsActive || cancellationIsSettling || cleaningIsActive
          }
          className="w-full sm:w-auto"
        >
          Clean Data
        </Button>
      </div>
      {errorMessage && (
        <p role="alert" className="mt-4 text-callout text-destructive">
          {errorMessage}
        </p>
      )}
      <AdminFailureLog title="Metadata failure log" entries={status?.errors ?? []} />
      {pendingClean && (
        <ConfirmationDialog
          title="Clean metadata and AI data?"
          description="This removes generated metadata, thumbnails, and related AI data without deleting original media. Use Generate afterwards to rebuild metadata."
          confirmLabel="Clean Data"
          isProcessing={busyAction === 'clean'}
          destructive
          onConfirm={() => {
            setPendingClean(false)
            void runAction('clean', metadataApi.clean)
          }}
          onCancel={() => setPendingClean(false)}
        />
      )}
    </div>
  )
}
