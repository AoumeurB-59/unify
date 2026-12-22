import userEvent from '@testing-library/user-event';
import { render, screen } from '@testing-library/react';
import { useState } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { ConfirmDialog } from './ConfirmDialog';

interface HarnessProps {
  submitting?: boolean;
  onConfirm?: () => void;
  onCancel?: () => void;
}

function Harness({
  submitting = false,
  onConfirm = vi.fn<() => void>(),
  onCancel = vi.fn<() => void>(),
}: HarnessProps) {
  const [open, setOpen] = useState(false);
  return (
    <div>
      <button
        type="button"
        onClick={() => {
          setOpen(true);
        }}
      >
        Ouvrir
      </button>
      {open && (
        <ConfirmDialog
          title="Confirmer la suppression"
          message="Action irréversible ?"
          confirmLabel="Confirmer"
          cancelLabel="Annuler"
          submittingLabel="Traitement…"
          submitting={submitting}
          onConfirm={onConfirm}
          onCancel={() => {
            onCancel();
            setOpen(false);
          }}
        />
      )}
    </div>
  );
}

describe('ConfirmDialog', () => {
  it('expose un dialogue modal accessible et piège le focus', async () => {
    const user = userEvent.setup();
    render(<Harness />);

    await user.click(screen.getByRole('button', { name: 'Ouvrir' }));
    const dialog = screen.getByRole('dialog', { name: 'Confirmer la suppression' });
    expect(dialog).toHaveAttribute('aria-modal', 'true');
    expect(dialog).toHaveAccessibleDescription('Action irréversible ?');

    const confirm = screen.getByRole('button', { name: 'Confirmer' });
    const cancel = screen.getByRole('button', { name: 'Annuler' });
    expect(confirm).toHaveFocus();

    await user.tab();
    expect(cancel).toHaveFocus();
    await user.tab();
    expect(confirm).toHaveFocus();
    await user.tab({ shift: true });
    expect(cancel).toHaveFocus();
    await user.tab({ shift: true });
    expect(confirm).toHaveFocus();
  });

  it('confirme et annule, restaure le focus et se ferme sur Échap', async () => {
    const user = userEvent.setup();
    const onConfirm = vi.fn<() => void>();
    const onCancel = vi.fn<() => void>();
    render(<Harness onConfirm={onConfirm} onCancel={onCancel} />);
    const trigger = screen.getByRole('button', { name: 'Ouvrir' });

    await user.click(trigger);
    await user.click(screen.getByRole('button', { name: 'Confirmer' }));
    expect(onConfirm).toHaveBeenCalledOnce();

    await user.click(trigger);
    await user.click(screen.getByRole('button', { name: 'Annuler' }));
    expect(onCancel).toHaveBeenCalledOnce();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(trigger).toHaveFocus();

    await user.click(trigger);
    await user.keyboard('{Escape}');
    expect(onCancel).toHaveBeenCalledTimes(2);
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(trigger).toHaveFocus();
  });

  it('désactive les actions et ignore Échap pendant le traitement', async () => {
    const user = userEvent.setup();
    const onCancel = vi.fn<() => void>();
    const { rerender } = render(<Harness submitting={false} onCancel={onCancel} />);

    await user.click(screen.getByRole('button', { name: 'Ouvrir' }));
    rerender(<Harness submitting onCancel={onCancel} />);

    expect(screen.getByRole('button', { name: 'Traitement…' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Annuler' })).toBeDisabled();
    await user.keyboard('{Escape}');
    expect(onCancel).not.toHaveBeenCalled();
    expect(screen.getByRole('dialog')).toBeInTheDocument();
  });
});
