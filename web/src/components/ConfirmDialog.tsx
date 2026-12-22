import { useEffect, useId, useRef, type KeyboardEvent } from 'react';

function cycleDialogFocus(
  dialog: HTMLElement | null,
  event: KeyboardEvent<HTMLElement>,
  shiftKey: boolean,
): void {
  if (dialog === null) {
    return;
  }
  const focusable = Array.from(
    dialog.querySelectorAll<HTMLButtonElement>('button:not([disabled])'),
  );
  const first = focusable[0];
  const last = focusable[focusable.length - 1];
  if (first === undefined || last === undefined) {
    return;
  }
  if (!shiftKey && document.activeElement === last) {
    event.preventDefault();
    first.focus();
  } else if (shiftKey && document.activeElement === first) {
    event.preventDefault();
    last.focus();
  }
}

export interface ConfirmDialogProps {
  title: string;
  message: string;
  confirmLabel: string;
  cancelLabel: string;
  submittingLabel: string;
  submitting: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}

export function ConfirmDialog({
  title,
  message,
  confirmLabel,
  cancelLabel,
  submittingLabel,
  submitting,
  onConfirm,
  onCancel,
}: ConfirmDialogProps) {
  const confirmRef = useRef<HTMLButtonElement>(null);
  const dialogRef = useRef<HTMLElement>(null);
  const titleId = useId();
  const descriptionId = useId();

  useEffect(() => {
    const trigger = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    confirmRef.current?.focus();
    return () => {
      if (trigger?.isConnected) {
        trigger.focus();
      }
    };
  }, []);

  function handleKeyDown(event: KeyboardEvent<HTMLElement>) {
    if (event.key === 'Escape' && !submitting) {
      event.stopPropagation();
      onCancel();
    } else if (event.key === 'Tab') {
      cycleDialogFocus(dialogRef.current, event, event.shiftKey);
    }
  }

  return (
    <div className="dialog-overlay">
      <section
        ref={dialogRef}
        className="dialog"
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        aria-describedby={descriptionId}
        onKeyDown={handleKeyDown}
      >
        <h3 id={titleId}>{title}</h3>
        <p id={descriptionId}>{message}</p>
        <div className="form-actions">
          <button
            ref={confirmRef}
            type="button"
            className="button"
            onClick={onConfirm}
            disabled={submitting}
          >
            {submitting ? submittingLabel : confirmLabel}
          </button>
          <button
            type="button"
            className="button button-secondary"
            onClick={onCancel}
            disabled={submitting}
          >
            {cancelLabel}
          </button>
        </div>
      </section>
    </div>
  );
}
