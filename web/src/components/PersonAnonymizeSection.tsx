import { useState } from 'react';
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
    <section className="page-section" aria-labelledby={TITLE_ID}>
      <h3 id={TITLE_ID}>{t('accounts.rgpdTitle')}</h3>
      <p className="muted">{t('accounts.rgpdHint')}</p>
      {success && (
        <p role="status" className="notice">
          {t('accounts.success.personAnonymized')}
        </p>
      )}
      {error !== null && (
        <p role="alert" className="alert">
          {t(error)}
        </p>
      )}
      {!success && (
        <button type="button" className="button" onClick={openDialog}>
          {t('accounts.anonymizeButton')}
        </button>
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
