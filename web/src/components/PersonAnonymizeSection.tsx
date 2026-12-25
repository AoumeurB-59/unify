import { useState } from 'react';
import { Alert, AlertDescription } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import type { Person, PersonApi } from '../api/persons';
import { mapAnonymizeError } from '../accounts/errors';
import { useI18n } from '../i18n/I18nProvider';
import type { TranslationKey } from '../i18n/translations';
import { ConfirmDialog } from './ConfirmDialog';

const TITLE_ID = 'person-anonymize-title';

interface PersonAnonymizeSectionProps {
  personApi: PersonApi;
  accessToken: string;
  personId: string;
  onAnonymized: (person: Person) => void;
}

export function PersonAnonymizeSection({
  personApi,
  accessToken,
  personId,
  onAnonymized,
}: PersonAnonymizeSectionProps) {
  const { t } = useI18n();
  const [confirming, setConfirming] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [success, setSuccess] = useState(false);
  const [error, setError] = useState<TranslationKey | null>(null);

  function openDialog() {
    setError(null);
    setConfirming(true);
  }

  function closeDialog() {
    if (!submitting) {
      setConfirming(false);
    }
  }

  async function handleConfirm() {
    if (submitting) {
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      const updated = await personApi.anonymizePerson(accessToken, personId);
      setConfirming(false);
      setSuccess(true);
      onAnonymized(updated);
    } catch (caught) {
      setConfirming(false);
      setError(mapAnonymizeError(caught));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <section
      className="space-y-4 rounded-xl border border-border bg-card p-5 text-card-foreground shadow-sm sm:p-6"
      aria-labelledby={TITLE_ID}
    >
      <div className="space-y-1">
        <h3 id={TITLE_ID}>{t('accounts.rgpdTitle')}</h3>
        <p className="m-0 text-sm text-muted-foreground">{t('accounts.rgpdHint')}</p>
      </div>
      {success && (
        <Alert variant="success" role="status">
          <AlertDescription>{t('accounts.success.personAnonymized')}</AlertDescription>
        </Alert>
      )}
      {error !== null && (
        <Alert variant="danger">
          <AlertDescription>{t(error)}</AlertDescription>
        </Alert>
      )}
      {!success && (
        <div>
          <Button type="button" variant="destructive" onClick={openDialog}>
            {t('accounts.anonymizeButton')}
          </Button>
        </div>
      )}
      {confirming && (
        <ConfirmDialog
          title={t('accounts.dialog.anonymizeTitle')}
          message={t('accounts.dialog.anonymizeMessage')}
          confirmLabel={t('accounts.dialog.confirm')}
          cancelLabel={t('accounts.dialog.cancel')}
          submittingLabel={t('accounts.dialog.submitting')}
          submitting={submitting}
          onConfirm={() => {
            void handleConfirm();
          }}
          onCancel={closeDialog}
        />
      )}
    </section>
  );
}
