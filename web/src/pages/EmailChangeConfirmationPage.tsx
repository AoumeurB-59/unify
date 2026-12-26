import { Alert, AlertDescription } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Card } from '@/components/ui/card';
import { PageHeader } from '@/components/patterns/page-header';
import { LoadingSkeleton } from '@/components/patterns/loading-skeleton';
import { useEffect, useRef, useState } from 'react';
import type { ProfileApi } from '../api/profile';
import { AppHeader } from '../components/AppHeader';
import { confirmEmailChangeErrorKey } from '../emailChanges/errors';
import { useI18n } from '../i18n/I18nProvider';
import type { TranslationKey } from '../i18n/translations';

export type EmailConfirmationState =
  { status: 'loading' } | { status: 'success' } | { status: 'error'; messageKey: TranslationKey };

interface EmailChangeConfirmationPageProps {
  profileApi: ProfileApi;
  onLogin?: () => void;
}

export function readConfirmationToken(search: string = window.location.search): string | null {
  const token = new URLSearchParams(search).get('token');
  if (token === null || token.trim() === '') {
    return null;
  }
  return token;
}

export function EmailChangeConfirmationPage({
  profileApi,
  onLogin,
}: EmailChangeConfirmationPageProps) {
  const { t } = useI18n();
  const [token] = useState<string | null>(() => readConfirmationToken());
  const [state, setState] = useState<EmailConfirmationState>(() =>
    token === null
      ? { status: 'error', messageKey: 'emailConfirmation.error.missingToken' }
      : { status: 'loading' },
  );
  const requestRef = useRef<{
    api: ProfileApi;
    token: string;
    promise: Promise<void>;
  } | null>(null);

  useEffect(() => {
    if (token === null) {
      return;
    }
    let cancelled = false;
    if (requestRef.current?.api !== profileApi || requestRef.current.token !== token) {
      requestRef.current = {
        api: profileApi,
        token,
        promise: Promise.resolve().then(() => profileApi.confirmEmailChange(token)),
      };
    }
    requestRef.current.promise.then(
      () => {
        if (!cancelled) {
          setState({ status: 'success' });
        }
      },
      (error: unknown) => {
        if (!cancelled) {
          setState({ status: 'error', messageKey: confirmEmailChangeErrorKey(error) });
        }
      },
    );
    return () => {
      cancelled = true;
    };
  }, [profileApi, token]);

  return (
    <>
      <a
        className="sr-only focus:not-sr-only focus:absolute focus:start-3 focus:top-3 focus:z-50 focus:inline-flex focus:min-h-11 focus:items-center focus:rounded-md focus:bg-primary focus:px-4 focus:font-semibold focus:text-primary-foreground"
        href="#contenu"
      >
        {t('a11y.skipToContent')}
      </a>
      <AppHeader />
      <main
        id="contenu"
        className="mx-auto w-full max-w-5xl px-4 py-8 outline-none md:px-6"
        tabIndex={-1}
      >
        <PageHeader title={t('emailConfirmation.title')} />
        <Card className="mx-auto mt-6 w-full max-w-xl gap-4 p-6 sm:p-8">
          {state.status === 'loading' && (
            <LoadingSkeleton
              label={t('emailConfirmation.loading')}
              variant="list"
              rows={2}
              className="mx-auto"
            />
          )}
          {state.status === 'success' && (
            <Alert variant="success" role="status" className="items-start">
              <div className="space-y-3">
                <h3 className="m-0 text-base font-semibold">
                  {t('emailConfirmation.success.title')}
                </h3>
                <AlertDescription>{t('emailConfirmation.success.message')}</AlertDescription>
                {onLogin !== undefined && (
                  <Button type="button" onClick={onLogin}>
                    {t('emailConfirmation.success.loginButton')}
                  </Button>
                )}
              </div>
            </Alert>
          )}
          {state.status === 'error' && (
            <Alert variant="danger" role="alert" className="items-start">
              <div className="space-y-2">
                <h3 className="m-0 text-base font-semibold">
                  {t('emailConfirmation.error.title')}
                </h3>
                <AlertDescription>{t(state.messageKey)}</AlertDescription>
              </div>
            </Alert>
          )}
        </Card>
      </main>
    </>
  );
}
