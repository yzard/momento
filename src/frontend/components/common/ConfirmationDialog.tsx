import Button from '../ui/Button'
import Dialog from '../ui/Dialog'

interface ConfirmationDialogProps {
  title: string
  description: string
  confirmLabel: string
  isProcessing: boolean
  destructive: boolean
  onConfirm: () => void
  onCancel: () => void
}

export default function ConfirmationDialog({
  title,
  description,
  confirmLabel,
  isProcessing,
  destructive,
  onConfirm,
  onCancel,
}: ConfirmationDialogProps) {
  return (
    <Dialog
      role="alertdialog"
      title={title}
      description={description}
      closeDisabled={isProcessing}
      onClose={onCancel}
      footer={
        <>
          <Button variant="plain" onClick={onCancel} disabled={isProcessing} autoFocus>
            Cancel
          </Button>
          <Button
            variant={destructive ? 'destructive-filled' : 'filled'}
            onClick={onConfirm}
            loading={isProcessing}
          >
            {isProcessing ? 'Working…' : confirmLabel}
          </Button>
        </>
      }
    />
  )
}
